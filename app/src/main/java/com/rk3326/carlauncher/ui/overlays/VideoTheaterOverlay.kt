package com.rk3326.carlauncher.ui.overlays

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.rk3326.carlauncher.core.system.PermissionHelper
import com.rk3326.carlauncher.core.video.VideoBookmark
import com.rk3326.carlauncher.core.video.VideoBookmarks
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream

/**
 * Fullscreen «Видео» theater mode for watching videos while parked.
 * Shows clean bookmark tiles (Rutube, VK Видео, custom links) plus an inline URL input,
 * and opens any site in a borderless WebView with basic popup/ad-host blocking, HTML5
 * fullscreen video support, and an auto-hiding floating corner control pill (`←`, `×`, Chrome).
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun VideoTheaterOverlay(
    bookmarks: List<VideoBookmark>,
    onAddBookmark: (title: String, url: String) -> Boolean,
    onRemoveBookmark: (id: String) -> Unit,
    onOpenPhoneSetup: () -> Unit,
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val trackColors = LocalTrackColors.current

    var activeUrl by remember { mutableStateOf<String?>(null) }
    var currentPageUrl by remember { mutableStateOf<String?>(null) }
    var urlInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf("") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }

    var controlsVisible by remember { mutableStateOf(true) }
    var controlsTouchTick by remember { mutableIntStateOf(0) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    fun hideCustomView() {
        val cb = customViewCallback
        customView = null
        customViewCallback = null
        cb?.onCustomViewHidden()
    }

    fun handleBackAction() {
        when {
            customView != null -> hideCustomView()
            activeUrl != null && webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            activeUrl != null -> {
                hideCustomView()
                activeUrl = null
                currentPageUrl = null
            }
            else -> onDismiss()
        }
    }

    fun openRawUrl(raw: String) {
        val normalized = VideoBookmarks.normalizeUrl(raw)
        if (normalized == null) {
            onShowToast("Введите корректную ссылку (например: rutube.ru или https://...)")
            return
        }
        currentPageUrl = normalized
        activeUrl = normalized
        controlsVisible = true
        controlsTouchTick += 1
    }

    fun saveAndMaybeOpen() {
        val normalized = VideoBookmarks.normalizeUrl(urlInput)
        if (normalized == null) {
            onShowToast("Введите корректную ссылку (например: https://example.com)")
            return
        }
        val title = titleInput.trim().ifBlank { VideoBookmarks.titleFromUrl(normalized) }
        val ok = onAddBookmark(title, normalized)
        if (ok) {
            urlInput = ""
            titleInput = ""
        }
    }

    BackHandler(enabled = true) { handleBackAction() }

    // Auto-hide the floating corner pill after 4 s while viewing a page
    LaunchedEffect(activeUrl, controlsTouchTick, controlsVisible) {
        if (activeUrl != null && controlsVisible) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            hideCustomView()
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06080C)),
    ) {
        val urlToShow = activeUrl
        if (urlToShow == null) {
            // ---------- Tile Picker & Custom URL Home ----------
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CarColors.SurfaceCardAlt)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Назад в лаунчер",
                            tint = CarColors.TextPrimary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Видео",
                            color = CarColors.TextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Смотрите на парковке без лишнего интерфейса • музыка на паузе",
                            color = CarColors.TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenPhoneSetup,
                        modifier = Modifier.height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Добавить с телефона", maxLines = 1)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(46.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть",
                            tint = CarColors.TextSecondary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 210.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(bookmarks, key = { it.id }) { item ->
                        VideoTile(
                            bookmark = item,
                            onClick = { openRawUrl(item.url) },
                            onDelete = if (!item.isBuiltIn) {
                                { onRemoveBookmark(item.id) }
                            } else {
                                null
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Inline URL paste & save bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(CarColors.SurfaceCard)
                        .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        placeholder = { Text("Вставьте ссылку (например, https://...)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go,
                        ),
                        keyboardActions = KeyboardActions(onGo = { openRawUrl(urlInput) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = trackColors.accent,
                            unfocusedBorderColor = CarColors.SurfaceBorder,
                            focusedTextColor = CarColors.TextPrimary,
                            unfocusedTextColor = CarColors.TextPrimary,
                        ),
                        modifier = Modifier.weight(2f),
                    )
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        placeholder = { Text("Название (необяз.)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = trackColors.accent,
                            unfocusedBorderColor = CarColors.SurfaceBorder,
                            focusedTextColor = CarColors.TextPrimary,
                            unfocusedTextColor = CarColors.TextPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { openRawUrl(urlInput) },
                        enabled = urlInput.isNotBlank(),
                        modifier = Modifier.height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Открыть", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { saveAndMaybeOpen() },
                        enabled = urlInput.isNotBlank(),
                        modifier = Modifier.height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Сохранить", maxLines = 1)
                    }
                }
            }
        } else {
            // ---------- Fullscreen Borderless WebView Player ----------
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        setBackgroundColor(android.graphics.Color.BLACK)
                        setLayerType(View.LAYER_TYPE_HARDWARE, null)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = false
                            displayZoomControls = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            setSupportMultipleWindows(true)
                            javaScriptCanOpenWindowsAutomatically = false
                        }

                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        setOnTouchListener { _, event ->
                            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                                controlsVisible = true
                                controlsTouchTick += 1
                            }
                            false
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val target = request?.url?.toString()
                                if (!VideoBookmarks.isAllowedNavigationUrl(target)) return true
                                if (VideoBookmarks.isBlockedAdUrl(target)) return true
                                return false
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString()
                                if (VideoBookmarks.isBlockedAdUrl(reqUrl)) {
                                    return WebResourceResponse(
                                        "text/plain",
                                        "utf-8",
                                        ByteArrayInputStream(ByteArray(0)),
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoading = true
                                if (!url.isNullOrBlank()) currentPageUrl = url
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                if (!url.isNullOrBlank()) currentPageUrl = url
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                                isLoading = newProgress in 1..99
                            }

                            // Block popup / popunder ad windows
                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: android.os.Message?,
                            ): Boolean = false

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (view == null) return
                                if (customView != null) {
                                    callback?.onCustomViewHidden()
                                    return
                                }
                                customView = view
                                customViewCallback = callback
                            }

                            override fun onHideCustomView() {
                                customView = null
                                customViewCallback = null
                            }
                        }

                        loadUrl(urlToShow)
                        webViewRef = this
                    }
                },
                update = { view ->
                    if (view.url == null && urlToShow.isNotBlank()) {
                        view.loadUrl(urlToShow)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // HTML5 fullscreen video container
            val fsView = customView
            if (fsView != null) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            (fsView.parent as? ViewGroup)?.removeView(fsView)
                            addView(
                                fsView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Thin top loading bar
            if (isLoading && fsView == null) {
                LinearProgressIndicator(
                    progress = { (loadProgress / 100f).coerceIn(0f, 1f) },
                    color = trackColors.accent,
                    trackColor = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.TopCenter),
                )
            }

            // Auto-hiding floating corner pill (`←`, tiles, Chrome, `×`)
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xB8090D14))
                        .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(24.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = { handleBackAction() },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Назад",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            hideCustomView()
                            activeUrl = null
                            currentPageUrl = null
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridView,
                            contentDescription = "Список сайтов",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            val target = currentPageUrl ?: activeUrl
                            if (!target.isNullOrBlank()) {
                                PermissionHelper.openExternalUrl(context, target)
                            }
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Открыть в Chrome",
                            tint = trackColors.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Выйти в лаунчер",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoTile(
    bookmark: VideoBookmark,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val gradientColors = when (bookmark.id) {
        "rutube" -> listOf(Color(0xFF3E1620), Color(0xFF1A1116))
        "vkvideo" -> listOf(Color(0xFF122C52), Color(0xFF101824))
        else -> listOf(Color(0xFF1E293B), Color(0xFF111827))
    }
    val accent = when (bookmark.id) {
        "rutube" -> Color(0xFFFF3355)
        "vkvideo" -> Color(0xFF4C9AFF)
        else -> LocalTrackColors.current.accent
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(gradientColors))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(18.dp),
    ) {
        Column(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (bookmark.isBuiltIn) Icons.Rounded.PlayArrow else Icons.Rounded.Language,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = bookmark.title,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = bookmark.url.removePrefix("https://").removePrefix("http://"),
                color = CarColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (onDelete != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0x55000000))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Удалить ссылку",
                    tint = Color(0xCCFFFFFF),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
