package app.fluffy.ui.viewers

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import app.fluffy.R
import app.fluffy.cache.CacheManager
import app.fluffy.data.repository.AppSettings
import app.fluffy.data.repository.SettingsRepository
import app.fluffy.helper.AppUtilsHelper
import app.fluffy.ui.theme.AppTheme
import app.fluffy.ui.theme.appIsDarkTheme
import app.fluffy.ui.util.PdfColorMatrix
import app.fluffy.ui.util.PdfColorMode
import app.fluffy.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File
import java.io.FileOutputStream

class PdfViewerActivity : ComponentActivity(), KoinComponent {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ContextCompat.getContextForLanguage(newBase))
    }

    private val settings: SettingsRepository by inject()
    companion object {
        const val EXTRA_URI = "uri"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val inputUri = (intent.getStringExtra(EXTRA_URI)?.let(Uri::parse)) ?: intent.data
        if (inputUri == null) {
            finish(); return
        }
        // Grant read (if caller didn’t set)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        setContent {
            val s = settings.settingsFlow.collectAsState(initial = AppSettings()).value
            val coroutineScope = rememberCoroutineScope()
            AppTheme(settings = s) {
                FullscreenPdfViewer(
                    uri = inputUri,
                    appSettings = s,
                    onColorModeChange = { mode ->
                        coroutineScope.launch { settings.updateSettings { it.copy(pdfColorMode = mode) } }
                    },
                    onClose = { finish() }
                )
            }
        }
    }
}

private class PdfDoc(
    private val pfd: ParcelFileDescriptor,
    private val tmpFile: File? = null
) : AutoCloseable {
    private val renderer: PdfRenderer = PdfRenderer(pfd)
    val pageCount: Int get() = renderer.pageCount

    // in‑memory cache (~16 MB)
    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
//            if (evicted) oldValue.recycle()
        }
    }

    suspend fun render(pageIndex: Int, viewportW: Int, viewportH: Int, scaleHint: Float): Bitmap =
        withContext(Dispatchers.IO) {
            val page = renderer.openPage(pageIndex)
            try {
                val baseW = page.width
                val baseH = page.height
                val bucket = bucket(scaleHint)

                val fitScale = minOf(
                    viewportW.toFloat() / baseW.toFloat(),
                    viewportH.toFloat() / baseH.toFloat()
                ).coerceAtLeast(0.5f)

                val rawW = baseW * fitScale * bucket
                val rawH = baseH * fitScale * bucket
                val shrink = minOf(1f, 2048f / maxOf(rawW, rawH))
                val targetW = (rawW * shrink).toInt().coerceIn(64, 2048)
                val targetH = (rawH * shrink).toInt().coerceIn(64, 2048)
                val key = "$pageIndex@$bucket@${targetW}x${targetH}"

                cache.get(key)?.let { return@withContext it }

                val bmp = createBitmap(targetW, targetH)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val existing = cache.get(key)
                if (existing != null) {
                    bmp.recycle()
                    return@withContext existing
                }
                cache.put(key, bmp)
                bmp
            } finally {
                page.close()
            }
        }

    override fun close() {
        // Best-effort close: intentionally silent.
        try { renderer.close() } catch (_: Exception) {}
        try { pfd.close() } catch (_: Exception) {}
        runCatching { tmpFile?.delete() }
        cache.evictAll()
    }

    companion object {
        private fun hasPdfHeader(context: Context, uri: Uri): Boolean {
            return try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val header = ByteArray(5)
                    var read = 0
                    while (read < 5) {
                        val r = input.read(header, read, 5 - read)
                        if (r <= 0) break
                        read += r
                    }
                    if (read < 5) return false
                    header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() &&
                        header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte() && header[4] == '-'.code.toByte()
                } ?: false
            } catch (e: Exception) {
                AppLog.d("PdfViewer", "hasPdfHeader failed: $uri", e)
                false
            }
        }

        suspend fun open(context: Context, uri: Uri): PdfDoc? =
            withContext(Dispatchers.IO) {
                withTimeoutOrNull(3000) {
                    val hasHeader = hasPdfHeader(context, uri)

                    var pfd: ParcelFileDescriptor? = null
                    var tmpFile: File? = null
                    try {
                        pfd = runCatching {
                            context.contentResolver.openFileDescriptor(uri, "r")
                        }.getOrNull()

                        if (pfd == null) {
                            tmpFile = AppUtilsHelper.cache.tempFile(
                                CacheManager.Area.Previews, "doc_", ".pdf"
                            )
                            runCatching {
                                context.contentResolver.openInputStream(uri)?.use { src ->
                                    FileOutputStream(tmpFile).use { dst -> src.copyTo(dst) }
                                }
                            }
                            if (!hasHeader && tmpFile.length() == 0L) {
                                runCatching { tmpFile.delete() }
                                return@withTimeoutOrNull null
                            }
                            pfd = ParcelFileDescriptor.open(tmpFile, ParcelFileDescriptor.MODE_READ_ONLY)
                        }

                        if (pfd != null) {
                            if (pfd.statSize == 0L) {
                                try { pfd.close() } catch (_: Exception) {}
                                runCatching { tmpFile?.delete() }
                                return@withTimeoutOrNull null
                            }
                            runCatching { PdfDoc(pfd, tmpFile) }.getOrNull() ?: run {
                                try { pfd.close() } catch (_: Exception) {}
                                runCatching { tmpFile?.delete() }
                                null
                            }
                        } else null
                    } catch (e: Exception) {
                        AppLog.w("PdfViewer", "open failed: $uri", e)
                        try { pfd?.close() } catch (_: Exception) {}
                        null
                    }
                }
            }
    }
}

@Composable
private fun PdfPageImage(
    doc: PdfDoc,
    pageIndex: Int,
    viewportW: Int,
    viewportH: Int,
    scaleForQuality: Float,
    colorMode: PdfColorMode,
    darkModeActive: Boolean,
    modifier: Modifier = Modifier
) {
    var bmp by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(pageIndex, viewportW, viewportH, doc) {
        bmp = null
        snapshotFlow { bucket(scaleForQuality) }
            .distinctUntilChanged()
            .collectLatest { b ->
                val buckets = if (b == 1f) listOf(1f) else listOf(1f, b)
                for (bb in buckets) {
                    val newBmp = runCatching {
                        withContext(Dispatchers.IO) {
                            doc.render(pageIndex, viewportW, viewportH, bb)
                        }
                    }.getOrNull() ?: break
                    bmp = newBmp
                    if (bb == b) break
                }
            }
    }

    val colorFilter = remember(colorMode, darkModeActive) {
        if (darkModeActive) {
            PdfColorMatrix.forMode(colorMode)?.let { ColorFilter.colorMatrix(it) }
        } else {
            null
        }
    }

    bmp?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter
        )
    }
}

@SuppressLint("UnusedBoxWithConstraintsScope")
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun FullscreenPdfViewer(
    uri: Uri,
    appSettings: AppSettings,
    onColorModeChange: (PdfColorMode) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var doc by remember(uri) { mutableStateOf<PdfDoc?>(null) }
    var loading by remember(uri) { mutableStateOf(true) }
    var loadError by remember(uri) { mutableStateOf<String?>(null) }
    val pdfLoadError = stringResource(R.string.failed_to_open_pdf)

    LaunchedEffect(uri) {
        loading = true
        loadError = null
        doc = PdfDoc.open(context, uri)
        loading = false
        if (doc == null) loadError = pdfLoadError
    }

    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularWavyProgressIndicator()
        }
        BackHandler { onClose() }
        return
    }
    if (doc == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Text(loadError ?: pdfLoadError, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.padding(8.dp))
                Button(onClick = onClose) { Text(stringResource(R.string.close)) }
            }
        }
        BackHandler { onClose() }
        return
    }

    val pageCount = doc!!.pageCount
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pageCount })
    LaunchedEffect(uri, pageCount) {
        runCatching { pagerState.scrollToPage(0) }
    }
    BackHandler { onClose() }

    val cfg = LocalConfiguration.current
    val density = LocalDensity.current
    val fallbackW = with(density) { cfg.screenWidthDp.dp.roundToPx() }
    val fallbackH = with(density) { cfg.screenHeightDp.dp.roundToPx() }
    var viewportW by remember(uri) { mutableStateOf(fallbackW) }
    var viewportH by remember(uri) { mutableStateOf(fallbackH) }

    val viewerScope = rememberCoroutineScope()
    var currentPageScale by remember { mutableFloatStateOf(1f) }
    var isNavigating by remember { mutableStateOf(false) }

    var zoomIn: (() -> Unit)? by remember { mutableStateOf(null) }
    var zoomOut: (() -> Unit)? by remember { mutableStateOf(null) }
    var toggleZoom: (() -> Unit)? by remember { mutableStateOf(null) }
    var panLeft: (() -> Unit)? by remember { mutableStateOf(null) }
    var panRight: (() -> Unit)? by remember { mutableStateOf(null) }
    var panUp: (() -> Unit)? by remember { mutableStateOf(null) }
    var panDown: (() -> Unit)? by remember { mutableStateOf(null) }

    val contentFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { contentFocus.requestFocus() }

    val initialDarkMode = appIsDarkTheme(appSettings)
    var pdfDarkMode by remember { mutableStateOf(initialDarkMode) }
    var colorMenuOpen by remember { mutableStateOf(false) }
    val colorMode = appSettings.pdfColorMode

    AppTheme(settings = appSettings, darkTheme = pdfDarkMode) {
    Scaffold(
        topBar = {
            Box(modifier = Modifier.focusable(false)) {
                TopAppBar(
                    title = {
                        EditablePageIndicator(
                            currentPage = pagerState.currentPage,
                            pageCount = pageCount,
                            onNavigate = { viewerScope.launch { pagerState.scrollToPage(it) } },
                            onEditingFinished = { contentFocus.requestFocus() }
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                        IconButton(onClick = { pdfDarkMode = !pdfDarkMode }) {
                            Icon(
                                imageVector = if (pdfDarkMode) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                contentDescription = if (pdfDarkMode) stringResource(R.string.switch_to_light) else stringResource(R.string.switch_to_dark)
                            )
                        }
                        Box {
                            IconButton(onClick = { colorMenuOpen = true }) {
                                Icon(Icons.Outlined.Palette, contentDescription = stringResource(R.string.pdf_color_mode))
                            }
                            DropdownMenu(
                                expanded = colorMenuOpen,
                                onDismissRequest = { colorMenuOpen = false }
                            ) {
                                listOf(
                                    PdfColorMode.LIGHT to R.string.pdf_color_mode_light,
                                    PdfColorMode.SEPIA to R.string.pdf_color_mode_sepia,
                                    PdfColorMode.COLOR_PRESERVING to R.string.pdf_color_mode_color
                                ).forEach { (mode, label) ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(label)) },
                                        trailingIcon = {
                                            if (mode == colorMode) Icon(Icons.Filled.Check, contentDescription = null)
                                        },
                                        onClick = {
                                            colorMenuOpen = false
                                            onColorModeChange(mode)
                                        }
                                    )
                                }
                            }
                        }
                        ViewerActionBar(uri = uri, onDeleted = onClose)
                    }
                )
            }
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .focusRequester(contentFocus)
                .focusable()
                .focusProperties {
                    up = FocusRequester.Cancel
                    down = FocusRequester.Cancel
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                }
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.Back, Key.Escape -> {
                            onClose(); true
                        }

                        Key.Plus, Key.NumPadAdd, Key.Equals -> {
                            zoomIn?.invoke(); true
                        }

                        Key.Minus, Key.NumPadSubtract -> {
                            zoomOut?.invoke(); true
                        }

                        Key.Enter, Key.NumPadEnter -> {
                            toggleZoom?.invoke(); true
                        }

                        Key.DirectionLeft -> {
                            if (currentPageScale <= 1.01f) {
                                if (!isNavigating && pagerState.currentPage > 0) {
                                    isNavigating = true
                                    viewerScope.launch {
                                        try {
                                            pagerState.scrollToPage(pagerState.currentPage - 1)
                                        } finally {
                                            isNavigating = false
                                        }
                                    }
                                }
                            } else panLeft?.invoke()
                            true
                        }

                        Key.DirectionRight -> {
                            if (currentPageScale <= 1.01f) {
                                if (!isNavigating && pagerState.currentPage < pageCount - 1) {
                                    isNavigating = true
                                    viewerScope.launch {
                                        try {
                                            pagerState.scrollToPage(pagerState.currentPage + 1)
                                        } finally {
                                            isNavigating = false
                                        }
                                    }
                                }
                            } else panRight?.invoke()
                            true
                        }

                        Key.DirectionUp -> {
                            if (currentPageScale > 1.01f) panUp?.invoke(); true
                        }

                        Key.DirectionDown -> {
                            if (currentPageScale > 1.01f) panDown?.invoke(); true
                        }

                        else -> {
                            val isCenter = ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                            if (isCenter) {
                                toggleZoom?.invoke(); true
                            } else false
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val cw = with(density) { maxWidth.roundToPx() }
                    val ch = with(density) { maxHeight.roundToPx() }
                    LaunchedEffect(cw, ch) {
                        viewportW = cw.coerceAtLeast(64)
                        viewportH = ch.coerceAtLeast(64)
                    }
                    val vw = cw.coerceAtLeast(64)
                    val vh = ch.coerceAtLeast(64)
                    val scope = rememberCoroutineScope()
                    val minScale = 1f
                    val maxScale = 5f
                    val scaleAnim = remember(page) { Animatable(1f) }
                    val offsetAnim = remember(page) { Animatable(Offset.Zero, Offset.VectorConverter) }

                    LaunchedEffect(page, scaleAnim.value) {
                        if (page == pagerState.currentPage) currentPageScale = scaleAnim.value
                    }

                    fun clampOffset(o: Offset, s: Float): Offset {
                        val mx = ((s * vw - vw) / 2f).coerceAtLeast(0f)
                        val my = ((s * vh - vh) / 2f).coerceAtLeast(0f)
                        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
                    }

                    @Suppress("DEPRECATION")
                    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                        val newScale = (scaleAnim.value * zoomChange).coerceIn(minScale, maxScale)
                        scope.launch { scaleAnim.snapTo(newScale) }
                        val newOffset = clampOffset(offsetAnim.value + panChange, newScale)
                        scope.launch { offsetAnim.snapTo(newOffset) }
                    }

                    fun animateZoomTo(target: Float, tap: Offset? = null) {
                        val startScale = scaleAnim.value
                        val factor = (target / startScale).coerceIn(0.01f, 100f)
                        val startOffset = offsetAnim.value
                        val targetOffset = if (tap != null) (startOffset - tap) * factor + tap else startOffset
                        val spec = tween<Float>(durationMillis = 180)
                        scope.launch {
                            launch { scaleAnim.animateTo(target, spec) }
                            launch { offsetAnim.animateTo(clampOffset(targetOffset, target), tween(180)) }
                        }
                    }

                    LaunchedEffect(page) {
                        if (page == pagerState.currentPage) {
                            val panStepX = vw * 0.25f
                            val panStepY = vh * 0.25f
                            zoomIn = { animateZoomTo((scaleAnim.value + 0.25f).coerceIn(minScale, maxScale)) }
                            zoomOut = {
                                val t = (scaleAnim.value - 0.25f).coerceIn(minScale, maxScale)
                                animateZoomTo(if (t == minScale) 1f else t)
                            }
                            toggleZoom = { animateZoomTo(if (scaleAnim.value > 1f) 1f else 2f) }
                            panLeft  = { scope.launch { offsetAnim.animateTo(clampOffset(offsetAnim.value + Offset(panStepX, 0f), scaleAnim.value), tween(120)) } }
                            panRight = { scope.launch { offsetAnim.animateTo(clampOffset(offsetAnim.value + Offset(-panStepX, 0f), scaleAnim.value), tween(120)) } }
                            panUp    = { scope.launch { offsetAnim.animateTo(clampOffset(offsetAnim.value + Offset(0f, panStepY), scaleAnim.value), tween(120)) } }
                            panDown  = { scope.launch { offsetAnim.animateTo(clampOffset(offsetAnim.value + Offset(0f, -panStepY), scaleAnim.value), tween(120)) } }
                        }
                    }

                    Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(page) {
                                detectTapGestures(
                                    onDoubleTap = { pos ->
                                        val s = scaleAnim.value
                                        val next = when {
                                            s < 1.75f -> 2f
                                            s < 2.75f -> 3f
                                            else -> 1f
                                        }
                                        animateZoomTo(next, tap = pos)
                                    }
                                )
                            }
                            .transformable(
                                state = transformState,
                                enabled = scaleAnim.value > 1.01f
                            )
                            .graphicsLayer {
                                translationX = offsetAnim.value.x
                                translationY = offsetAnim.value.y
                                scaleX = scaleAnim.value
                                scaleY = scaleAnim.value
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        PdfPageImage(
                            doc = doc!!,
                            pageIndex = page,
                            viewportW = vw,
                            viewportH = vh,
                            scaleForQuality = scaleAnim.value,
                            colorMode = colorMode,
                            darkModeActive = pdfDarkMode,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
    }

    DisposableEffect(doc) {
        onDispose { doc?.close() }
    }
}

private fun bucket(scale: Float): Float = when {
    scale < 1.25f -> 1f
    scale < 1.75f -> 1.5f
    scale < 2.25f -> 2f
    scale < 2.75f -> 2.5f
    scale < 3.25f -> 3f
    scale < 3.75f -> 3.5f
    else -> 4f
}
