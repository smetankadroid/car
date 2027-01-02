package com.rk3326.carlauncher.core.cache

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import com.rk3326.carlauncher.core.yandex.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.TreeSet

data class TrackCacheStats(
    val tracksCount: Int = 0,
    val usedBytes: Long = 0L,
    val limitBytes: Long = 0L,
)

/** LRU evictor whose size limit can be changed at runtime. */
@OptIn(UnstableApi::class)
internal class AdjustableLruEvictor(@Volatile var maxBytes: Long) : CacheEvictor {
    private val spans = TreeSet<CacheSpan> { a, b ->
        val d = a.lastTouchTimestamp - b.lastTouchTimestamp
        if (d == 0L) a.compareTo(b) else if (d < 0) -1 else 1
    }
    private var currentSize = 0L

    override fun requiresCacheSpanTouches(): Boolean = true
    override fun onCacheInitialized() = Unit

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != C.LENGTH_UNSET.toLong()) trim(cache, length)
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        spans.add(span)
        currentSize += span.length
        trim(cache, 0)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        spans.remove(span)
        currentSize -= span.length
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    fun trim(cache: Cache, required: Long) {
        while (currentSize + required > maxBytes && spans.isNotEmpty()) {
            runCatching { cache.removeSpan(spans.first()) }.onFailure { spans.remove(spans.first()) }
        }
    }
}

/**
 * Disk cache of audio files (Media3 [SimpleCache]) keyed by Yandex track id (stream URLs are signed
 * and short-lived). Anything played is cached automatically; upcoming tracks are pre-cached and
 * liked tracks can be downloaded on demand. Fully cached tracks play with no network at all.
 */
@OptIn(UnstableApi::class)
class TrackCache(context: Context, initialLimitMb: Int) {
    private val appContext = context.applicationContext
    private val indexFile = File(appContext.filesDir, "cached_tracks.json")
    private val index = CachedTrackIndex()
    private val evictor = AdjustableLruEvictor(initialLimitMb.toLong() * MB)

    private val cache: SimpleCache = SimpleCache(
        File(appContext.filesDir, "track_cache"),
        evictor,
        StandaloneDatabaseProvider(appContext),
    )

    private val _stats = MutableStateFlow(TrackCacheStats(limitBytes = evictor.maxBytes))
    val stats: StateFlow<TrackCacheStats> = _stats.asStateFlow()

    private val _offlineTracks = MutableStateFlow<List<Track>>(emptyList())
    val offlineTracks: StateFlow<List<Track>> = _offlineTracks.asStateFlow()

    init {
        runCatching { if (indexFile.exists()) index.loadJson(indexFile.readText()) }
        refresh()
    }

    fun dataSourceFactory(): DataSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("CarLauncher")
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(http)
            .setCacheKeyFactory { spec -> spec.key ?: spec.uri.toString() }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun isFullyCached(trackId: String): Boolean {
        val len = ContentMetadata.getContentLength(cache.getContentMetadata(trackId))
        return len > 0 && cache.isCached(trackId, 0, len)
    }

    /** Remember metadata so the track shows up in «Офлайн песни» once its bytes are stored. */
    fun remember(track: Track) {
        if (track.isDemo) return
        index.put(CachedTrackMeta.from(track, System.currentTimeMillis()))
        persist()
    }

    /** Blocking-free suspend download of the whole track into the cache (cancellable). */
    suspend fun download(track: Track, url: String): Boolean = withContext(Dispatchers.IO) {
        if (track.isDemo) return@withContext false
        remember(track)
        if (isFullyCached(track.id)) return@withContext true
        val ctx = currentCoroutineContext()
        val source = dataSourceFactory().createDataSource()
        val spec = DataSpec.Builder().setUri(Uri.parse(url)).setKey(track.id).build()
        var writer: CacheWriter? = null
        writer = CacheWriter(source as CacheDataSource, spec, null) { _, _, _ ->
            if (!ctx.isActive) writer?.cancel()
        }
        val ok = runCatching { writer.cache() }.isSuccess
        refresh()
        ok && isFullyCached(track.id)
    }

    fun refresh() {
        val cachedMetas = index.all().filter { isFullyCached(it.id) }
        _offlineTracks.value = cachedMetas.map { it.toTrack() }
        _stats.value = TrackCacheStats(
            tracksCount = cachedMetas.size,
            usedBytes = cache.cacheSpace,
            limitBytes = evictor.maxBytes,
        )
    }

    fun setLimitMb(limitMb: Int) {
        evictor.maxBytes = limitMb.toLong() * MB
        evictor.trim(cache, 0)
        refresh()
    }

    fun clear() {
        cache.keys.toList().forEach { key -> runCatching { cache.removeResource(key) } }
        index.clear()
        persist()
        refresh()
    }

    fun release() {
        runCatching { cache.release() }
    }

    private fun persist() {
        runCatching { indexFile.writeText(index.toJson()) }
    }

    companion object {
        const val MB = 1024L * 1024L

        /** Placeholder URI used to play a fully cached track without resolving a network URL. */
        fun offlineUri(trackId: String): Uri = Uri.parse("https://offline.cache.invalid/track/$trackId")
    }
}
