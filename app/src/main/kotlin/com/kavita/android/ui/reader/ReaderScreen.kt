package com.kavita.android.ui.reader

import android.annotation.SuppressLint
import android.app.Activity
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.kavita.android.VolumeKeyDispatcher
import com.kavita.android.data.KavitaAppContainer
import com.kavita.android.data.local.SessionState
import com.kavita.android.data.model.BookChapterItemDto
import com.kavita.android.data.model.BookmarkDto
import com.kavita.android.data.model.ChapterInfoDto
import com.kavita.android.data.model.EpubTheme
import com.kavita.android.data.model.ImageScaleMode
import com.kavita.android.data.model.ProgressDto
import com.kavita.android.data.model.ReaderMode
import com.kavita.android.ui.components.rememberSizedImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
private fun ReaderWindowEffects(
    hideBars: Boolean,
    keepScreenOn: Boolean,
    brightnessOverride: Float // -1f = system default, 0.05f..1f = custom
) {
    val view = LocalView.current
    val activity = view.context as? Activity ?: return
    val window = activity.window

    LaunchedEffect(hideBars) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideBars) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(keepScreenOn) {
        if (keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(brightnessOverride) {
        val lp = window.attributes
        lp.screenBrightness = brightnessOverride
        window.attributes = lp
    }

    DisposableEffect(Unit) {
        onDispose {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val lp = window.attributes
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
        }
    }
}

@Composable
private fun RegisterVolumeKeys(
    enabled: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    DisposableEffect(enabled, onPrev, onNext) {
        if (enabled) {
            VolumeKeyDispatcher.onVolumeUp = {
                onPrev()
                true
            }
            VolumeKeyDispatcher.onVolumeDown = {
                onNext()
                true
            }
        } else {
            VolumeKeyDispatcher.onVolumeUp = null
            VolumeKeyDispatcher.onVolumeDown = null
        }
        onDispose {
            VolumeKeyDispatcher.onVolumeUp = null
            VolumeKeyDispatcher.onVolumeDown = null
        }
    }
}

@Composable
private fun BrightnessDialog(
    current: Float,
    nightFilterAlpha: Float,
    onChange: (Float) -> Unit,
    onNightFilterChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sliderVal = if (current < 0f) 0.5f else current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Luminosité & Filtre nuit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (current < 0f) "Luminosité : Automatique (système)"
                    else "Luminosité : ${(current * 100).toInt()}%"
                )
                Slider(
                    value = sliderVal,
                    onValueChange = { onChange(it.coerceIn(0.05f, 1f)) },
                    valueRange = 0.05f..1f
                )
                Text("Filtre nuit / lumière bleue : ${(nightFilterAlpha * 100).toInt()}%")
                Slider(
                    value = nightFilterAlpha,
                    onValueChange = { onNightFilterChange(it.coerceIn(0f, 0.55f)) },
                    valueRange = 0f..0.55f
                )
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onChange(-1f)
                onNightFilterChange(0f)
            }) { Text("Réinitialiser") }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    )
}

@Composable
fun ReaderScreen(
    container: KavitaAppContainer,
    chapterId: Int,
    seriesId: Int,
    volumeId: Int,
    format: Int,
    onBack: () -> Unit
) {
    val session by container.sessionStore.sessionFlow.collectAsState(initial = SessionState())
    var activeChapterId by remember(chapterId) { mutableIntStateOf(chapterId) }
    var chapterInfo by remember { mutableStateOf<ChapterInfoDto?>(null) }
    var initialPage by remember { mutableIntStateOf(0) }
    var prevChapterId by remember { mutableStateOf<Int?>(null) }
    var nextChapterId by remember { mutableStateOf<Int?>(null) }
    var initialOfflinePages by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var isOfflineMode by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(activeChapterId) {
        isLoading = true
        errorMessage = null
        prevChapterId = null
        nextChapterId = null
        isOfflineMode = false

        container.downloadManager.awaitInitialized()
        val offlineMeta = container.downloadManager.getDownloadedMeta(activeChapterId)
        initialOfflinePages = if (offlineMeta != null) {
            container.downloadManager.getOfflineImagePages(activeChapterId)
        } else {
            emptySet()
        }
        val onlineAttempt = runCatching {
            coroutineScope {
                val infoDeferred = async { container.apiClient.getChapterInfo(activeChapterId) }
                val progressDeferred = async { container.apiClient.getProgress(activeChapterId) }
                val info = infoDeferred.await()
                val progress = progressDeferred.await()
                Pair(info, progress)
            }
        }

        if (onlineAttempt.isSuccess) {
            val (info, progress) = onlineAttempt.getOrThrow()
            chapterInfo = info
            val maxPage = (info.pages - 1).coerceAtLeast(0)
            initialPage = progress.pageNum.coerceIn(0, maxPage)
            coroutineScope {
                val prevDeferred = async { container.apiClient.getPrevChapter(info.seriesId, info.volumeId, activeChapterId) }
                val nextDeferred = async { container.apiClient.getNextChapter(info.seriesId, info.volumeId, activeChapterId) }
                prevChapterId = prevDeferred.await()
                nextChapterId = nextDeferred.await()
            }
        } else if (offlineMeta != null) {
            isOfflineMode = true
            chapterInfo = ChapterInfoDto(
                chapterNumber = "",
                volumeId = offlineMeta.volumeId,
                seriesName = offlineMeta.seriesName,
                seriesFormat = offlineMeta.format,
                seriesId = offlineMeta.seriesId,
                libraryId = offlineMeta.libraryId,
                chapterTitle = offlineMeta.chapterTitle,
                pages = offlineMeta.totalPages
            )
            initialPage = offlineMeta.lastPageRead.coerceIn(0, (offlineMeta.totalPages - 1).coerceAtLeast(0))
        } else {
            errorMessage = onlineAttempt.exceptionOrNull()?.message ?: "Impossible de charger le chapitre."
        }
        isLoading = false
    }

    val effectiveFormat = chapterInfo?.seriesFormat ?: format

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val currentError = errorMessage
        val currentInfo = chapterInfo
        when {
            isLoading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }

            currentError != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(currentError, color = Color.White)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = onBack) { Text("Retour") }
                }
            }

            currentInfo != null -> {
                val info = currentInfo
                key(activeChapterId) {
                    when (effectiveFormat) {
                        3 -> EpubReaderView(
                            container = container,
                            session = session,
                            chapterId = activeChapterId,
                            info = info,
                            initialPage = initialPage,
                            isOfflineMode = isOfflineMode,
                            onBack = onBack
                        )

                        4 -> PdfReaderView(
                            container = container,
                            session = session,
                            chapterId = activeChapterId,
                            info = info,
                            initialPage = initialPage,
                            prevChapterId = prevChapterId,
                            nextChapterId = nextChapterId,
                            onSelectChapter = { activeChapterId = it },
                            onBack = onBack
                        )

                        else -> ImageComicReaderView(
                            container = container,
                            session = session,
                            chapterId = activeChapterId,
                            info = info,
                            initialPage = initialPage,
                            initialOfflinePages = initialOfflinePages,
                            prevChapterId = prevChapterId,
                            nextChapterId = nextChapterId,
                            onSelectChapter = { activeChapterId = it },
                            onBack = onBack
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageComicReaderView(
    container: KavitaAppContainer,
    session: SessionState,
    chapterId: Int,
    info: ChapterInfoDto,
    initialPage: Int,
    initialOfflinePages: Set<Int>,
    prevChapterId: Int?,
    nextChapterId: Int?,
    onSelectChapter: (Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val scope = rememberCoroutineScope()
    val totalPages = info.pages.coerceAtLeast(1)
    var readerMode by remember(session.readerMode) { mutableStateOf(session.readerMode) }
    var scaleMode by remember(session.imageScaleMode) { mutableStateOf(session.imageScaleMode) }
    var showHud by remember { mutableStateOf(true) }
    var showModeMenu by remember { mutableStateOf(false) }
    var showScaleMenu by remember { mutableStateOf(false) }
    var showBrightness by remember { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(-1f) }
    var nightFilterAlpha by remember(session.nightFilterAlpha) { mutableFloatStateOf(session.nightFilterAlpha) }
    var bookmarkedPages by remember(chapterId) { mutableStateOf<Set<Int>>(emptySet()) }
    var pageAspectRatios by remember(chapterId) { mutableStateOf<Map<Int, Float>>(emptyMap()) }
    var autoScrollEnabled by remember { mutableStateOf(false) }
    var autoScrollSpeed by remember { mutableIntStateOf(1) } // 1, 2, 3
    var currentPage by remember { mutableIntStateOf(initialPage.coerceIn(0, totalPages - 1)) }
    val offlinePages = initialOfflinePages

    LaunchedEffect(chapterId) {
        coroutineScope {
            val bookmarksDeferred = async { container.apiClient.getChapterBookmarks(chapterId) }
            val dimsDeferred = async { container.apiClient.getFileDimensions(chapterId) }

            bookmarkedPages = bookmarksDeferred.await().map { it.page }.toSet()
            pageAspectRatios = dimsDeferred.await()
                .filter { it.width > 0 && it.height > 0 }
                .associate { it.pageNumber to (it.width.toFloat() / it.height.toFloat()).coerceIn(0.3f, 3.0f) }
        }
    }

    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isDualPage = isLandscape && session.dualPageLandscape && readerMode != ReaderMode.WEBTOON
    val spreadCount = if (isDualPage) ((totalPages + 1) / 2).coerceAtLeast(1) else totalPages

    ReaderWindowEffects(
        hideBars = !showHud,
        keepScreenOn = session.keepScreenOn,
        brightnessOverride = brightness
    )

    fun pageModel(page: Int): Any {
        return if (page in offlinePages) {
            container.downloadManager.offlineImageFileHandle(chapterId, page)
        } else {
            container.apiClient.readerImageUrl(
                session.serverUrl,
                session.apiKey,
                chapterId,
                page
            )
        }
    }

    var lastFlushedPage by remember(chapterId) { mutableIntStateOf(initialPage.coerceIn(0, totalPages - 1)) }
    val latestPageState by rememberUpdatedState(currentPage)

    fun savePage(page: Int) {
        currentPage = page
        lastFlushedPage = page
        scope.launch {
            val synced = container.apiClient.saveProgress(
                ProgressDto(
                    volumeId = info.volumeId,
                    chapterId = chapterId,
                    pageNum = page,
                    seriesId = info.seriesId,
                    libraryId = info.libraryId
                )
            )
            if (synced) {
                container.invalidateDashboardCache()
                container.invalidateSeriesDetailCache(info.seriesId)
            }
            container.downloadManager.updateLocalProgress(chapterId, page, markDirty = !synced)
        }
    }

    DisposableEffect(chapterId) {
        onDispose {
            if (latestPageState != lastFlushedPage) {
                container.flushProgressAsync(
                    ProgressDto(
                        volumeId = info.volumeId,
                        chapterId = chapterId,
                        pageNum = latestPageState,
                        seriesId = info.seriesId,
                        libraryId = info.libraryId
                    )
                )
            }
        }
    }

    // Prefetch next 2 pages when online using mode-aligned RGB_565 size
    LaunchedEffect(currentPage, readerMode, session.serverUrl, session.apiKey, offlinePages) {
        if (session.serverUrl.isNotBlank()) {
            val (prefetchW, prefetchH) = if (readerMode == ReaderMode.WEBTOON) 1080 to 1800 else 1600 to 2400
            for (ahead in 1..2) {
                val nextPage = currentPage + ahead
                if (nextPage < totalPages && nextPage !in offlinePages) {
                    val url = container.apiClient.readerImageUrl(
                        session.serverUrl,
                        session.apiKey,
                        chapterId,
                        nextPage
                    )
                    container.imageLoader.enqueue(
                        ImageRequest.Builder(context)
                            .data(url)
                            .size(prefetchW, prefetchH)
                            .precision(Precision.INEXACT)
                            .allowRgb565(true)
                            .crossfade(false)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build()
                    )
                }
            }
        }
    }

    val initialSpread = if (isDualPage) (currentPage / 2).coerceIn(0, spreadCount - 1) else currentPage
    val pagerState = rememberPagerState(initialPage = initialSpread, pageCount = { spreadCount })
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage)

    LaunchedEffect(pagerState, readerMode, isDualPage) {
        if (readerMode != ReaderMode.WEBTOON) {
            val targetSpread = if (isDualPage) (currentPage / 2).coerceIn(0, spreadCount - 1) else currentPage.coerceIn(0, spreadCount - 1)
            if (pagerState.currentPage != targetSpread) {
                pagerState.scrollToPage(targetSpread)
            }
            snapshotFlow { pagerState.currentPage }
                .distinctUntilChanged()
                .collectLatest { spreadIdx ->
                    val realPage = if (isDualPage) (spreadIdx * 2).coerceAtMost(totalPages - 1) else spreadIdx
                    currentPage = realPage
                    delay(450L)
                    savePage(realPage)
                }
        }
    }

    LaunchedEffect(listState, readerMode) {
        if (readerMode == ReaderMode.WEBTOON) {
            val targetPage = currentPage.coerceIn(0, totalPages - 1)
            if (listState.firstVisibleItemIndex != targetPage) {
                listState.scrollToItem(targetPage)
            }
            snapshotFlow { listState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .collectLatest { page ->
                    currentPage = page
                    delay(450L)
                    savePage(page)
                }
        }
    }

    LaunchedEffect(autoScrollEnabled, autoScrollSpeed, readerMode) {
        if (autoScrollEnabled && readerMode == ReaderMode.WEBTOON) {
            var lastNanos = 0L
            while (autoScrollEnabled && readerMode == ReaderMode.WEBTOON) {
                val frameNanos = withFrameNanos { it }
                if (lastNanos != 0L) {
                    val dtSeconds = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val pxPerSecond = when (autoScrollSpeed) {
                        1 -> 220f
                        2 -> 420f
                        else -> 700f
                    }
                    val scrolled = listState.scrollBy(pxPerSecond * dtSeconds)
                    if (scrolled == 0f) {
                        autoScrollEnabled = false
                        break
                    }
                }
                lastNanos = frameNanos
            }
        }
    }

    fun navigateRelative(delta: Int) {
        if (readerMode == ReaderMode.WEBTOON) {
            val target = (currentPage + delta).coerceIn(0, totalPages - 1)
            scope.launch { listState.animateScrollToItem(target) }
        } else {
            val targetSpread = (pagerState.currentPage + delta).coerceIn(0, spreadCount - 1)
            if (targetSpread != pagerState.currentPage) {
                scope.launch { pagerState.animateScrollToPage(targetSpread) }
            }
        }
    }

    RegisterVolumeKeys(
        enabled = session.volumeKeyNav,
        onPrev = { navigateRelative(-1) },
        onNext = { navigateRelative(+1) }
    )

    Box(modifier = Modifier.fillMaxSize()) {
        if (readerMode == ReaderMode.WEBTOON) {
            var webtoonScale by remember { mutableFloatStateOf(1f) }
            var webtoonOffsetX by remember { mutableFloatStateOf(0f) }
            var webtoonOffsetY by remember { mutableFloatStateOf(0f) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { showHud = !showHud },
                            onDoubleTap = { tapOffset ->
                                if (webtoonScale > 1.2f) {
                                    webtoonScale = 1f
                                    webtoonOffsetX = 0f
                                    webtoonOffsetY = 0f
                                } else {
                                    val target = 2.5f
                                    val maxX = (size.width * (target - 1f)) / 2f
                                    val maxY = (size.height * (target - 1f)) / 2f
                                    val focalX = tapOffset.x - size.width / 2f
                                    val focalY = tapOffset.y - size.height / 2f
                                    webtoonScale = target
                                    webtoonOffsetX = (-focalX * target).coerceIn(-maxX, maxX)
                                    webtoonOffsetY = (-focalY * target).coerceIn(-maxY, maxY)
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) {
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    val oldScale = webtoonScale
                                    val newScale = (oldScale * zoomChange).coerceIn(1f, 5f)
                                    val ratio = newScale / oldScale
                                    val maxX = (size.width * (newScale - 1f)) / 2f
                                    val maxY = (size.height * (newScale - 1f)) / 2f
                                    webtoonScale = newScale
                                    if (newScale > 1.02f) {
                                        val focalX = if (centroid != Offset.Unspecified) centroid.x - size.width / 2f else 0f
                                        val focalY = if (centroid != Offset.Unspecified) centroid.y - size.height / 2f else 0f
                                        webtoonOffsetX = ((webtoonOffsetX - focalX) * ratio + focalX + panChange.x).coerceIn(-maxX, maxX)
                                        webtoonOffsetY = ((webtoonOffsetY - focalY) * ratio + focalY + panChange.y).coerceIn(-maxY, maxY)
                                    } else {
                                        webtoonOffsetX = 0f
                                        webtoonOffsetY = 0f
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (webtoonScale > 1.02f) {
                                    val panChange = event.calculatePan()
                                    if (panChange != Offset.Zero) {
                                        val maxX = (size.width * (webtoonScale - 1f)) / 2f
                                        val maxY = (size.height * (webtoonScale - 1f)) / 2f
                                        webtoonOffsetX = (webtoonOffsetX + panChange.x).coerceIn(-maxX, maxX)
                                        val desiredY = webtoonOffsetY + panChange.y
                                        val clampedY = desiredY.coerceIn(-maxY, maxY)
                                        val overflowY = desiredY - clampedY
                                        webtoonOffsetY = clampedY
                                        if (overflowY != 0f) {
                                            listState.dispatchRawDelta(-overflowY / webtoonScale)
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = webtoonScale
                            scaleY = webtoonScale
                            translationX = webtoonOffsetX
                            translationY = webtoonOffsetY
                        }
                ) {
                    items(totalPages, key = { it }, contentType = { "webtoon_page" }) { page ->
                        val model = pageModel(page)
                        val req = remember(model) {
                            ImageRequest.Builder(context)
                                .data(model)
                                .size(1080, 1800)
                                .precision(Precision.INEXACT)
                                .allowRgb565(true)
                                .crossfade(false)
                                .build()
                        }
                        val ratio = pageAspectRatios[page]
                        val sizeModifier = if (ratio != null) {
                            Modifier.fillMaxWidth().aspectRatio(ratio)
                        } else {
                            Modifier.fillMaxWidth().defaultMinSize(minHeight = 520.dp)
                        }
                        AsyncImage(
                            model = req,
                            imageLoader = container.imageLoader,
                            contentDescription = "Page ${page + 1}",
                            contentScale = ContentScale.FillWidth,
                            modifier = sizeModifier
                        )
                    }
                }

                if (webtoonScale > 1.05f && !showHud) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(12.dp)
                            .clickable {
                                webtoonScale = 1f
                                webtoonOffsetX = 0f
                                webtoonOffsetY = 0f
                            }
                    ) {
                        Text(
                            text = String.format("%.1fx ✕", webtoonScale),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        } else {
            val isRtl = readerMode == ReaderMode.PAGED_RTL
            val currentIsRtl by rememberUpdatedState(isRtl)
            HorizontalPager(
                state = pagerState,
                reverseLayout = isRtl,
                modifier = Modifier.fillMaxSize()
            ) { spreadIdx ->
                if (isDualPage) {
                    val firstPage = spreadIdx * 2
                    val secondPage = firstPage + 1
                    val leftPage = if (isRtl) secondPage else firstPage
                    val rightPage = if (isRtl) firstPage else secondPage

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(readerMode, isDualPage) {
                                detectTapGestures(
                                    onTap = { tapOffset ->
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        when {
                                            tapOffset.x < w * 0.28f -> navigateRelative(if (currentIsRtl) +1 else -1)
                                            tapOffset.x > w * 0.72f -> navigateRelative(if (currentIsRtl) -1 else +1)
                                            else -> showHud = !showHud
                                        }
                                    }
                                )
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (leftPage < totalPages) {
                            AsyncImage(
                                model = rememberSizedImageRequest(pageModel(leftPage), widthPx = 1080, heightPx = 1600),
                                imageLoader = container.imageLoader,
                                contentDescription = "Page ${leftPage + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                        if (rightPage < totalPages) {
                            AsyncImage(
                                model = rememberSizedImageRequest(pageModel(rightPage), widthPx = 1080, heightPx = 1600),
                                imageLoader = container.imageLoader,
                                contentDescription = "Page ${rightPage + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                } else {
                    ZoomableImagePage(
                        imageModel = pageModel(spreadIdx),
                        imageLoader = container.imageLoader,
                        scaleMode = scaleMode,
                        contentDescription = "Page ${spreadIdx + 1}",
                        onTapZone = { zone ->
                            when (zone) {
                                TapZone.CENTER -> showHud = !showHud
                                TapZone.LEFT -> navigateRelative(if (isRtl) +1 else -1)
                                TapZone.RIGHT -> navigateRelative(if (isRtl) -1 else +1)
                            }
                        }
                    )
                }
            }
        }

        // Top HUD
        ReaderTopHud(
            visible = showHud,
            title = info.seriesName,
            subtitle = info.chapterTitle.ifBlank { "Chapitre ${info.chapterNumber}" },
            onBack = onBack
        ) {
                    if (readerMode == ReaderMode.WEBTOON) {
                        IconButton(onClick = {
                            if (!autoScrollEnabled) {
                                autoScrollEnabled = true
                            } else if (autoScrollSpeed < 3) {
                                autoScrollSpeed += 1
                            } else {
                                autoScrollEnabled = false
                                autoScrollSpeed = 1
                            }
                        }) {
                            Icon(
                                imageVector = if (autoScrollEnabled) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Défilement auto Webtoon",
                                tint = if (autoScrollEnabled) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                    }
                    val isBookmarked = currentPage in bookmarkedPages
                    IconButton(onClick = {
                        val pageSnapshot = currentPage
                        val dto = BookmarkDto(
                            page = pageSnapshot,
                            volumeId = info.volumeId,
                            seriesId = info.seriesId,
                            chapterId = chapterId
                        )
                        scope.launch {
                            if (isBookmarked) {
                                if (container.apiClient.unbookmarkPage(dto)) {
                                    bookmarkedPages = bookmarkedPages - pageSnapshot
                                }
                            } else {
                                if (container.apiClient.bookmarkPage(dto)) {
                                    bookmarkedPages = bookmarkedPages + pageSnapshot
                                }
                            }
                        }
                    }) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "Marque-page",
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }
                    IconButton(onClick = { showBrightness = true }) {
                        Icon(Icons.Filled.Brightness6, contentDescription = "Luminosité & Nuit", tint = Color.White)
                    }
                    Box {
                        IconButton(onClick = { showScaleMenu = true }) {
                            Icon(Icons.Filled.FitScreen, contentDescription = "Ajustement d'image", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = showScaleMenu,
                            onDismissRequest = { showScaleMenu = false }
                        ) {
                            ImageScaleMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (mode == scaleMode) "✓ ${mode.label}" else mode.label,
                                            fontWeight = if (mode == scaleMode) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        scaleMode = mode
                                        showScaleMenu = false
                                        scope.launch { container.sessionStore.setImageScaleMode(mode) }
                                    }
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { showModeMenu = true }) {
                            Icon(Icons.Filled.Tune, contentDescription = "Mode de lecture", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = showModeMenu,
                            onDismissRequest = { showModeMenu = false }
                        ) {
                            ReaderMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (mode == readerMode) "✓ ${mode.label}" else mode.label,
                                            fontWeight = if (mode == readerMode) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        readerMode = mode
                                        showModeMenu = false
                                        scope.launch { container.sessionStore.setReaderMode(mode) }
                                    }
                                )
                            }
                        }
                    }
        }

        // Bottom HUD
        ReaderBottomHud(
            visible = showHud,
            currentPage = currentPage,
            totalPages = totalPages,
            modeLabel = if (isDualPage) "Double-page" else readerMode.label,
            prevChapterId = prevChapterId,
            nextChapterId = nextChapterId,
            onSelectChapter = onSelectChapter,
            onPageChange = { idx ->
                currentPage = idx
                scope.launch {
                    if (readerMode == ReaderMode.WEBTOON) {
                        listState.scrollToItem(idx)
                    } else {
                        val spread = if (isDualPage) (idx / 2).coerceIn(0, spreadCount - 1) else idx
                        pagerState.scrollToPage(spread)
                    }
                }
            }
        )
        ReaderNightFilterOverlay(nightFilterAlpha)
    }

    if (showBrightness) {
        BrightnessDialog(
            current = brightness,
            nightFilterAlpha = nightFilterAlpha,
            onChange = { brightness = it },
            onNightFilterChange = { alpha ->
                nightFilterAlpha = alpha
                scope.launch { container.sessionStore.setNightFilterAlpha(alpha) }
            },
            onDismiss = { showBrightness = false }
        )
    }
}

@Composable
private fun ReaderNightFilterOverlay(alpha: Float) {
    if (alpha > 0.01f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFFF8C00).copy(alpha = alpha))
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ReaderTopHud(
    visible: Boolean,
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter)
    ) {
        Surface(color = Color.Black.copy(alpha = 0.80f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                actions()
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ReaderBottomHud(
    visible: Boolean,
    currentPage: Int,
    totalPages: Int,
    modeLabel: String?,
    prevChapterId: Int?,
    nextChapterId: Int?,
    onSelectChapter: (Int) -> Unit,
    onPageChange: (Int) -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        Surface(color = Color.Black.copy(alpha = 0.80f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { prevChapterId?.let(onSelectChapter) },
                    enabled = prevChapterId != null
                ) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Chapitre précédent",
                        tint = if (prevChapterId != null) Color.White else Color.White.copy(alpha = 0.3f)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Page ${currentPage + 1} / $totalPages",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                        if (modeLabel != null) {
                            Text(
                                text = modeLabel,
                                color = Color.White.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    if (totalPages > 1) {
                        Slider(
                            value = currentPage.toFloat(),
                            onValueChange = { target ->
                                onPageChange(target.toInt().coerceIn(0, totalPages - 1))
                            },
                            valueRange = 0f..(totalPages - 1).toFloat()
                        )
                    }
                }
                IconButton(
                    onClick = { nextChapterId?.let(onSelectChapter) },
                    enabled = nextChapterId != null
                ) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Chapitre suivant",
                        tint = if (nextChapterId != null) Color.White else Color.White.copy(alpha = 0.3f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomablePageContainer(
    resetKey: Any,
    onTapZone: (TapZone) -> Unit,
    allowVerticalScrollWhenUnzoomed: Boolean = false,
    content: @Composable (isZoomed: Boolean, transformModifier: Modifier) -> Unit
) {
    var scale by remember(resetKey) { mutableFloatStateOf(1f) }
    var offset by remember(resetKey) { mutableStateOf(Offset.Zero) }
    val currentOnTapZone by rememberUpdatedState(onTapZone)
    val isZoomed = scale > 1.02f
    val scrollModifier = if (allowVerticalScrollWhenUnzoomed && !isZoomed) {
        Modifier.verticalScroll(rememberScrollState())
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(resetKey) {
                detectTapGestures(
                    onTap = { tapOffset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val zone = when {
                            tapOffset.x < width * 0.28f -> TapZone.LEFT
                            tapOffset.x > width * 0.72f -> TapZone.RIGHT
                            else -> TapZone.CENTER
                        }
                        currentOnTapZone(zone)
                    },
                    onDoubleTap = { tapOffset ->
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val targetScale = 2.5f
                            val maxX = (size.width * (targetScale - 1f)) / 2f
                            val maxY = (size.height * (targetScale - 1f)) / 2f
                            val focalX = tapOffset.x - size.width / 2f
                            val focalY = tapOffset.y - size.height / 2f
                            scale = targetScale
                            offset = Offset(
                                x = (-focalX * targetScale).coerceIn(-maxX, maxX),
                                y = (-focalY * targetScale).coerceIn(-maxY, maxY)
                            )
                        }
                    }
                )
            }
            .pointerInput(resetKey) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2 || scale > 1.02f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = false)
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val oldScale = scale
                                val newScale = (oldScale * zoomChange).coerceIn(1f, 5f)
                                val ratio = newScale / oldScale
                                val maxX = (size.width * (newScale - 1f)) / 2f
                                val maxY = (size.height * (newScale - 1f)) / 2f
                                scale = newScale
                                offset = if (newScale > 1.02f) {
                                    val focalX = if (pressedCount >= 2 && centroid != Offset.Unspecified) centroid.x - size.width / 2f else 0f
                                    val focalY = if (pressedCount >= 2 && centroid != Offset.Unspecified) centroid.y - size.height / 2f else 0f
                                    Offset(
                                        x = ((offset.x - focalX) * ratio + focalX + panChange.x).coerceIn(-maxX, maxX),
                                        y = ((offset.y - focalY) * ratio + focalY + panChange.y).coerceIn(-maxY, maxY)
                                    )
                                } else {
                                    Offset.Zero
                                }
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .then(scrollModifier),
        contentAlignment = if (allowVerticalScrollWhenUnzoomed && !isZoomed) Alignment.TopCenter else Alignment.Center
    ) {
        val transformModifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationX = offset.x
            translationY = offset.y
        }
        content(isZoomed, transformModifier)
    }
}

private enum class TapZone { LEFT, CENTER, RIGHT }

@Composable
private fun ZoomableImagePage(
    imageModel: Any,
    imageLoader: coil.ImageLoader,
    scaleMode: ImageScaleMode,
    contentDescription: String,
    onTapZone: (TapZone) -> Unit
) {
    val context = LocalContext.current
    val request = remember(imageModel) {
        ImageRequest.Builder(context)
            .data(imageModel)
            .size(1600, 2400)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .build()
    }
    val contentScale = when (scaleMode) {
        ImageScaleMode.FIT -> ContentScale.Fit
        ImageScaleMode.FILL_WIDTH -> ContentScale.FillWidth
        ImageScaleMode.FILL_HEIGHT -> ContentScale.FillHeight
    }

    ZoomablePageContainer(
        resetKey = Pair(imageModel, scaleMode),
        onTapZone = onTapZone,
        allowVerticalScrollWhenUnzoomed = scaleMode == ImageScaleMode.FILL_WIDTH
    ) { isZoomed, transformModifier ->
        AsyncImage(
            model = request,
            imageLoader = imageLoader,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = (if (scaleMode == ImageScaleMode.FILL_WIDTH && !isZoomed) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
                .then(transformModifier)
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EpubReaderView(
    container: KavitaAppContainer,
    session: SessionState,
    chapterId: Int,
    info: ChapterInfoDto,
    initialPage: Int,
    isOfflineMode: Boolean,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val totalPages = info.pages.coerceAtLeast(1)
    var currentPage by remember { mutableIntStateOf(initialPage.coerceIn(0, totalPages - 1)) }
    var htmlContent by remember { mutableStateOf<String?>(null) }
    var isLoadingPage by remember { mutableStateOf(true) }
    var toc by remember { mutableStateOf<List<BookChapterItemDto>>(emptyList()) }
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showBrightness by remember { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(-1f) }
    var nightFilterAlpha by remember(session.nightFilterAlpha) { mutableFloatStateOf(session.nightFilterAlpha) }
    var epubTheme by remember(session.epubTheme) { mutableStateOf(session.epubTheme) }
    var fontSize by remember(session.epubFontSize) { mutableIntStateOf(session.epubFontSize) }

    ReaderWindowEffects(
        hideBars = false,
        keepScreenOn = session.keepScreenOn,
        brightnessOverride = brightness
    )

    RegisterVolumeKeys(
        enabled = session.volumeKeyNav,
        onPrev = { if (currentPage > 0) currentPage -= 1 },
        onNext = { if (currentPage < totalPages - 1) currentPage += 1 }
    )

    LaunchedEffect(chapterId) {
        val offlineToc = container.downloadManager.getOfflineEpubToc(chapterId)
        toc = if (offlineToc.isNotEmpty() || isOfflineMode) offlineToc else container.apiClient.getBookChapters(chapterId)
    }

    var lastFlushedEpubPage by remember(chapterId) { mutableIntStateOf(initialPage.coerceIn(0, totalPages - 1)) }
    val latestEpubPage by rememberUpdatedState(currentPage)

    DisposableEffect(chapterId) {
        onDispose {
            if (latestEpubPage != lastFlushedEpubPage) {
                container.flushProgressAsync(
                    ProgressDto(
                        volumeId = info.volumeId,
                        chapterId = chapterId,
                        pageNum = latestEpubPage,
                        seriesId = info.seriesId,
                        libraryId = info.libraryId
                    )
                )
            }
        }
    }

    LaunchedEffect(chapterId, currentPage) {
        isLoadingPage = true
        val offlineHtml = container.downloadManager.getOfflineEpubHtml(chapterId, currentPage)
        htmlContent = offlineHtml ?: runCatching {
            container.apiClient.getBookPageHtml(chapterId, currentPage)
        }.getOrElse { "<p>Erreur de chargement de la page EPUB : ${it.message}</p>" }
        isLoadingPage = false
        delay(450L)
        lastFlushedEpubPage = currentPage
        val synced = container.apiClient.saveProgress(
            ProgressDto(
                volumeId = info.volumeId,
                chapterId = chapterId,
                pageNum = currentPage,
                seriesId = info.seriesId,
                libraryId = info.libraryId
            )
        )
        if (synced) {
            container.invalidateDashboardCache()
            container.invalidateSeriesDetailCache(info.seriesId)
        }
        container.downloadManager.updateLocalProgress(chapterId, currentPage, markDirty = !synced)
    }

    val styledHtml = remember(htmlContent, epubTheme, fontSize) {
        val raw = htmlContent.orEmpty()
        """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=2.0" />
            <style>
                body {
                    background-color: ${epubTheme.bgHex} !important;
                    color: ${epubTheme.textHex} !important;
                    font-size: ${fontSize}px !important;
                    line-height: 1.65 !important;
                    font-family: Georgia, serif !important;
                    padding: 16px 18px 48px 18px !important;
                    margin: 0 !important;
                    word-wrap: break-word !important;
                }
                img { max-width: 100% !important; height: auto !important; }
                a { color: #4AC694 !important; }
            </style>
        </head>
        <body>$raw</body>
        </html>
        """.trimIndent()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(AndroidColor.parseColor(epubTheme.bgHex)))
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = info.seriesName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Page ${currentPage + 1} / $totalPages (EPUB)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { showBrightness = true }) {
                    Icon(Icons.Filled.Brightness6, contentDescription = "Luminosité")
                }
                if (toc.isNotEmpty()) {
                    IconButton(onClick = { showToc = true }) {
                        Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Sommaire")
                    }
                }
                IconButton(onClick = { showSettings = true }) {
                    Icon(Icons.Filled.Tune, contentDescription = "Affichage EPUB")
                }
            }
        }

        val allowedBaseUri = remember(session.serverUrl) {
            Uri.parse("${container.apiClient.effectiveBaseUrl(session.serverUrl)}/")
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = true

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUri = request?.url ?: return null
                                val scheme = reqUri.scheme?.lowercase().orEmpty()
                                if (scheme == "data" || scheme == "about") return null
                                val sameOrigin = reqUri.scheme.equals(allowedBaseUri.scheme, ignoreCase = true) &&
                                    reqUri.host.equals(allowedBaseUri.host, ignoreCase = true) &&
                                    reqUri.port == allowedBaseUri.port
                                return if (sameOrigin) {
                                    null
                                } else {
                                    WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                                }
                            }
                        }
                        setBackgroundColor(AndroidColor.parseColor(epubTheme.bgHex))
                    }
                },
                update = { webView ->
                    if (htmlContent != null && webView.tag != styledHtml) {
                        webView.tag = styledHtml
                        webView.setBackgroundColor(AndroidColor.parseColor(epubTheme.bgHex))
                        webView.loadDataWithBaseURL(
                            "${container.apiClient.effectiveBaseUrl(session.serverUrl)}/",
                            styledHtml,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            if (isLoadingPage) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }

        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(
                    onClick = { if (currentPage > 0) currentPage -= 1 },
                    enabled = currentPage > 0
                ) {
                    Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = null)
                    Text("Précédent")
                }
                Text(
                    text = "${currentPage + 1} / $totalPages",
                    style = MaterialTheme.typography.labelLarge
                )
                OutlinedButton(
                    onClick = { if (currentPage < totalPages - 1) currentPage += 1 },
                    enabled = currentPage < totalPages - 1
                ) {
                    Text("Suivant")
                    Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null)
                }
            }
        }
    }

    if (showToc) {
        AlertDialog(
            onDismissRequest = { showToc = false },
            title = { Text("Sommaire") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(toc) { item ->
                        Text(
                            text = item.title.ifBlank { "Section ${item.page + 1}" },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    currentPage = item.page.coerceIn(0, totalPages - 1)
                                    showToc = false
                                }
                                .padding(vertical = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showToc = false }) { Text("Fermer") }
            }
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Affichage EPUB") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EpubTheme.entries.forEach { t ->
                            FilterChip(
                                selected = epubTheme == t,
                                onClick = {
                                    epubTheme = t
                                    scope.launch { container.sessionStore.setEpubTheme(t) }
                                },
                                label = { Text(t.label) }
                            )
                        }
                    }
                    Text("Taille de police : ${fontSize}px")
                    Slider(
                        value = fontSize.toFloat(),
                        onValueChange = {
                            fontSize = it.toInt()
                            scope.launch { container.sessionStore.setEpubFontSize(fontSize) }
                        },
                        valueRange = 12f..30f
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) { Text("OK") }
            }
        )
    }

    ReaderNightFilterOverlay(nightFilterAlpha)

    if (showBrightness) {
        BrightnessDialog(
            current = brightness,
            nightFilterAlpha = nightFilterAlpha,
            onChange = { brightness = it },
            onNightFilterChange = { alpha ->
                nightFilterAlpha = alpha
                scope.launch { container.sessionStore.setNightFilterAlpha(alpha) }
            },
            onDismiss = { showBrightness = false }
        )
    }
}

@Composable
private fun PdfReaderView(
    container: KavitaAppContainer,
    session: SessionState,
    chapterId: Int,
    info: ChapterInfoDto,
    initialPage: Int,
    prevChapterId: Int?,
    nextChapterId: Int?,
    onSelectChapter: (Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pdfFile by remember { mutableStateOf<File?>(null) }
    var isDownloading by remember { mutableStateOf(true) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var showHud by remember { mutableStateOf(true) }
    var showBrightness by remember { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(-1f) }
    var nightFilterAlpha by remember(session.nightFilterAlpha) { mutableFloatStateOf(session.nightFilterAlpha) }

    ReaderWindowEffects(
        hideBars = !showHud,
        keepScreenOn = session.keepScreenOn,
        brightnessOverride = brightness
    )

    LaunchedEffect(chapterId) {
        isDownloading = true
        downloadError = null
        val offlinePdf = container.downloadManager.getOfflinePdfFile(chapterId)
        if (offlinePdf != null) {
            pdfFile = offlinePdf
            isDownloading = false
            return@LaunchedEffect
        }
        val target = File(context.cacheDir, "kavita_pdf_$chapterId.pdf")
        runCatching {
            if (!target.exists() || target.length() == 0L) {
                container.apiClient.downloadPdfToFile(chapterId, target)
            } else {
                target
            }
        }.onSuccess {
            pdfFile = it
        }.onFailure { err ->
            downloadError = err.message ?: "Impossible de charger le fichier PDF."
        }
        isDownloading = false
    }

    if (isDownloading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Téléchargement du PDF...", color = Color.White)
            }
        }
        return
    }

    if (downloadError != null || pdfFile == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(downloadError ?: "PDF introuvable", color = Color.White)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onBack) { Text("Retour") }
            }
        }
        return
    }

    val rendererResult = remember(pdfFile) {
        runCatching {
            val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            Pair(pfd, PdfRenderer(pfd))
        }
    }
    val rendererHolder = rendererResult.getOrNull()
    if (rendererHolder == null) {
        LaunchedEffect(pdfFile) {
            val file = pdfFile
            if (file != null && file.parentFile == context.cacheDir) {
                file.delete()
            }
        }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text(
                    "Fichier PDF illisible ou corrompu (${rendererResult.exceptionOrNull()?.message ?: "erreur"}).",
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onBack) { Text("Retour") }
            }
        }
        return
    }
    val pdfBitmapCache = remember(pdfFile) {
        object : LruCache<Int, Bitmap>(24 * 1024) { // 24 MiB cap
            override fun sizeOf(key: Int, value: Bitmap): Int =
                (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }
    DisposableEffect(rendererHolder, pdfBitmapCache) {
        onDispose {
            pdfBitmapCache.evictAll()
            runCatching { rendererHolder.second.close() }
            runCatching { rendererHolder.first.close() }
        }
    }

    val pdfRenderer = rendererHolder.second
    val totalPages = pdfRenderer.pageCount.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, totalPages - 1),
        pageCount = { totalPages }
    )

    RegisterVolumeKeys(
        enabled = session.volumeKeyNav,
        onPrev = {
            if (pagerState.currentPage > 0) {
                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
            }
        },
        onNext = {
            if (pagerState.currentPage < totalPages - 1) {
                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            }
        }
    )

    var lastFlushedPage by remember(chapterId) { mutableIntStateOf(initialPage.coerceIn(0, totalPages - 1)) }
    val latestPdfPage by rememberUpdatedState(pagerState.currentPage)

    DisposableEffect(chapterId) {
        onDispose {
            if (latestPdfPage != lastFlushedPage) {
                container.flushProgressAsync(
                    ProgressDto(
                        volumeId = info.volumeId,
                        chapterId = chapterId,
                        pageNum = latestPdfPage,
                        seriesId = info.seriesId,
                        libraryId = info.libraryId
                    )
                )
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collectLatest { page ->
                delay(450L)
                lastFlushedPage = page
                val synced = container.apiClient.saveProgress(
                    ProgressDto(
                        volumeId = info.volumeId,
                        chapterId = chapterId,
                        pageNum = page,
                        seriesId = info.seriesId,
                        libraryId = info.libraryId
                    )
                )
                if (synced) {
                    container.invalidateDashboardCache()
                    container.invalidateSeriesDetailCache(info.seriesId)
                }
                container.downloadManager.updateLocalProgress(chapterId, page, markDirty = !synced)
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { pageIndex ->
            PdfPageBitmapView(
                pdfRenderer = pdfRenderer,
                bitmapCache = pdfBitmapCache,
                pageIndex = pageIndex,
                onTapZone = { zone ->
                    when (zone) {
                        TapZone.CENTER -> showHud = !showHud
                        TapZone.LEFT -> if (pagerState.currentPage > 0) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        }
                        TapZone.RIGHT -> if (pagerState.currentPage < totalPages - 1) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    }
                }
            )
        }

        ReaderTopHud(
            visible = showHud,
            title = info.seriesName,
            subtitle = "PDF • Page ${pagerState.currentPage + 1} / $totalPages",
            onBack = onBack
        ) {
            IconButton(onClick = { showBrightness = true }) {
                Icon(Icons.Filled.Brightness6, contentDescription = "Luminosité & Nuit", tint = Color.White)
            }
        }

        ReaderBottomHud(
            visible = showHud,
            currentPage = pagerState.currentPage,
            totalPages = totalPages,
            modeLabel = null,
            prevChapterId = prevChapterId,
            nextChapterId = nextChapterId,
            onSelectChapter = onSelectChapter,
            onPageChange = { idx ->
                scope.launch { pagerState.scrollToPage(idx) }
            }
        )
        ReaderNightFilterOverlay(nightFilterAlpha)
    }

    if (showBrightness) {
        BrightnessDialog(
            current = brightness,
            nightFilterAlpha = nightFilterAlpha,
            onChange = { brightness = it },
            onNightFilterChange = { alpha ->
                nightFilterAlpha = alpha
                scope.launch { container.sessionStore.setNightFilterAlpha(alpha) }
            },
            onDismiss = { showBrightness = false }
        )
    }
}

@Composable
private fun PdfPageBitmapView(
    pdfRenderer: PdfRenderer,
    bitmapCache: LruCache<Int, Bitmap>,
    pageIndex: Int,
    onTapZone: (TapZone) -> Unit
) {
    var bitmap by remember(pageIndex, bitmapCache) { mutableStateOf(bitmapCache.get(pageIndex)) }

    LaunchedEffect(pageIndex, bitmapCache) {
        bitmapCache.get(pageIndex)?.let { cached ->
            bitmap = cached
            return@LaunchedEffect
        }
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                synchronized(pdfRenderer) {
                    if (pageIndex < 0 || pageIndex >= pdfRenderer.pageCount) return@synchronized null
                    pdfRenderer.openPage(pageIndex).use { page ->
                        val rawW = (page.width * 1.5f).coerceAtLeast(1f)
                        val rawH = (page.height * 1.5f).coerceAtLeast(1f)
                        val clampScale = minOf(1f, 2048f / maxOf(rawW, rawH))
                        val targetW = (rawW * clampScale).toInt().coerceAtLeast(1)
                        val targetH = (rawH * clampScale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
                        bmp.eraseColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmapCache.put(pageIndex, bmp)
                        bmp
                    }
                }
            }.getOrNull()
        }
    }

    ZoomablePageContainer(
        resetKey = pageIndex,
        onTapZone = onTapZone
    ) { _, transformModifier ->
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Page PDF ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .then(transformModifier)
            )
        } else {
            CircularProgressIndicator()
        }
    }
}
