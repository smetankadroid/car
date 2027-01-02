package com.rk3326.carlauncher.core.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.LruCache
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * OkHttp interceptor hooked into MapLibre's HTTP stack.
 * Intercepts virtual requests to `https://traffic-proxy.local/yandex/{theme}/{layers}/{z}/{x}/{y}.png`,
 * fetches the 1–2 overlapping Yandex EPSG:3395 HiDPI (`scale=2`) traffic tiles, vertically slices
 * & composites them onto a crisp 512×512 (@2x Retina) transparent PNG rendered onto MapLibre's
 * 256dp `RasterSource` for sharp lines on both RK3326 and Pixel 9 displays.
 */
class YandexTrafficTileInterceptor : Interceptor {

    private val upstreamClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    // Cache raw encoded PNG bytes (not Bitmaps) to avoid recycled-bitmap races across OkHttp threads
    private val tileCache = object : LruCache<String, ByteArray>(32) {}

    private val emptyTilePng: ByteArray by lazy {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        out.toByteArray()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.url.host.equals(PROXY_HOST, ignoreCase = true)) {
            return chain.proceed(request)
        }

        val segments = request.url.pathSegments
        if (segments.size < 6 || segments[0] != "yandex") {
            return pngResponse(request, 400, ByteArray(0), maxAgeSec = 0)
        }

        val theme = if (segments[1] == "dark") "dark" else "light"
        val layers = when (segments[2]) {
            "trf,trfe", "trf", "trfe" -> segments[2]
            else -> "trf,trfe"
        }
        val z = segments[3].toIntOrNull() ?: return pngResponse(request, 400, ByteArray(0), maxAgeSec = 0)
        val x = segments[4].toIntOrNull() ?: return pngResponse(request, 400, ByteArray(0), maxAgeSec = 0)
        val y = segments[5].removeSuffix(".png").toIntOrNull()
            ?: return pngResponse(request, 400, ByteArray(0), maxAgeSec = 0)

        if (z !in 0..20) {
            return pngResponse(request, 200, emptyTilePng, maxAgeSec = 180)
        }

        val slice = YandexTrafficTileMath.computeSlice(z = z, x = x, y = y)
        val tmBucket = (System.currentTimeMillis() / 180_000L) * 180L
        val fetched = ArrayList<Pair<Int, ByteArray>>(slice.tyBot - slice.tyTop + 1)
        var successCount = 0

        for (ty in slice.tyTop..slice.tyBot) {
            val result = fetchUpstreamPng(theme, layers, z, x, ty, tmBucket)
            if (result != null) {
                successCount++
                if (result.isNotEmpty()) {
                    fetched.add(ty to result)
                }
            }
        }

        if (successCount == 0) {
            return pngResponse(request, 503, ByteArray(0), maxAgeSec = 0)
        }
        if (fetched.isEmpty()) {
            return pngResponse(request, 200, emptyTilePng, maxAgeSec = 180)
        }

        val span = slice.pyBot - slice.pyTop
        if (span <= 1e-6) {
            return pngResponse(request, 200, emptyTilePng, maxAgeSec = 180)
        }

        val outBitmap = Bitmap.createBitmap(OUT_TILE_PX, OUT_TILE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBitmap)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        var drewAny = false

        for ((ty, bytes) in fetched) {
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
            try {
                val tileWorldTop = ty * YandexTrafficTileMath.TILE_SIZE
                val tileWorldBot = (ty + 1) * YandexTrafficTileMath.TILE_SIZE
                val segTop = maxOf(slice.pyTop, tileWorldTop)
                val segBot = minOf(slice.pyBot, tileWorldBot)
                if (segBot <= segTop) continue

                val scaleY = bmp.height / YandexTrafficTileMath.TILE_SIZE
                val srcTop = ((segTop - tileWorldTop) * scaleY).roundToInt().coerceIn(0, bmp.height)
                val srcBot = ((segBot - tileWorldTop) * scaleY).roundToInt().coerceIn(srcTop, bmp.height)
                if (srcBot <= srcTop) continue

                val dstTop = ((segTop - slice.pyTop) / span * OUT_TILE_PX.toDouble()).toFloat()
                val dstBot = ((segBot - slice.pyTop) / span * OUT_TILE_PX.toDouble()).toFloat()
                val srcRect = Rect(0, srcTop, bmp.width, srcBot)
                val dstRect = RectF(0f, dstTop, OUT_TILE_PX.toFloat(), dstBot)
                canvas.drawBitmap(bmp, srcRect, dstRect, paint)
                drewAny = true
            } finally {
                bmp.recycle()
            }
        }

        if (!drewAny) {
            outBitmap.recycle()
            return pngResponse(request, 200, emptyTilePng, maxAgeSec = 180)
        }

        val outStream = ByteArrayOutputStream(32 * 1024)
        outBitmap.compress(Bitmap.CompressFormat.PNG, 100, outStream)
        outBitmap.recycle()
        return pngResponse(request, 200, outStream.toByteArray(), maxAgeSec = 180)
    }

    private fun fetchUpstreamPng(
        theme: String,
        layers: String,
        z: Int,
        x: Int,
        ty: Int,
        tmBucket: Long,
    ): ByteArray? {
        val key = "$theme|$layers|$z|$x|$ty|$tmBucket"
        synchronized(tileCache) {
            tileCache.get(key)?.let { return it }
        }

        val themeParam = if (theme == "dark") "&theme=dark" else ""
        val url = "https://core-jams-rdr-cache.maps.yandex.net/1.1/tiles" +
            "?l=$layers&x=$x&y=$ty&z=$z&scale=2&tm=$tmBucket$themeParam"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0")
            .get()
            .build()

        return runCatching {
            upstreamClient.newCall(req).execute().use { resp ->
                when {
                    resp.code == 204 -> ByteArray(0)
                    resp.isSuccessful -> resp.body?.bytes() ?: ByteArray(0)
                    else -> null
                }
            }
        }.getOrNull()?.also { bytes ->
            synchronized(tileCache) {
                tileCache.put(key, bytes)
            }
        }
    }

    private fun pngResponse(
        request: Request,
        code: Int,
        bytes: ByteArray,
        maxAgeSec: Int,
    ): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .body(bytes.toResponseBody(PNG_MEDIA_TYPE))
            .header("Content-Type", "image/png")
        if (maxAgeSec > 0) {
            builder.header("Cache-Control", "public, max-age=$maxAgeSec")
        }
        return builder.build()
    }

    companion object {
        const val PROXY_HOST = "traffic-proxy.local"
        private const val OUT_TILE_PX = 512
        private val PNG_MEDIA_TYPE = "image/png".toMediaType()
    }
}
