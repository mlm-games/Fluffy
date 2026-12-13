package app.fluffy.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.InstallDesktop
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Search

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.fluffy.R
import app.fluffy.archive.ArchiveEngine
import app.fluffy.cache.CacheManager
import app.fluffy.data.repository.AppSettings
import app.fluffy.data.repository.SettingsRepository
import app.fluffy.helper.openContent
import app.fluffy.io.FileSystemAccess
import app.fluffy.io.SafIo
import app.fluffy.ui.components.AppTopBar
import app.fluffy.ui.components.snackbar.SnackbarManager
import app.fluffy.ui.theme.ThemeDefaults
import app.fluffy.util.AppLog
import app.fluffy.util.ArchiveTypes
import app.fluffy.util.UiFormat.formatSize
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import org.tukaani.xz.CorruptedInputException
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun ArchiveViewerScreen(
    archiveUri: Uri,
    onBack: () -> Unit,
    onExtractTo: (Uri, String?) -> Unit,
    onExtractSelected: (Uri, List<String>, String?) -> Unit = { _, _, _ -> },
    onOpenAsFolder: (Uri) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val msgNoAppAvailable = stringResource(R.string.no_app_available)
    val msgSelectedIsFolder = stringResource(R.string.error_selected_is_folder)
    val msgUnknownError = stringResource(R.string.unknown_error)
    val msgFolderNotArchive = stringResource(R.string.error_folder_not_archive)
    val msgArchivePassword = stringResource(R.string.error_archive_password)
    val msgArchiveFormat = stringResource(R.string.error_archive_format)
    val fmtFailedArchive = stringResource(R.string.failed_to_open_archive)
    val msgFileProvider = stringResource(R.string.fileprovider_error)
    val msgCannotLaunch = stringResource(R.string.cannot_launch_installer)
    val msgNoInstaller = stringResource(R.string.no_installer_found)

    val io = koinInject<SafIo>()
    val archive = koinInject<ArchiveEngine>()
    val settingsRepo = koinInject<SettingsRepository>()
    val cacheManager = koinInject<CacheManager>()

    var listing by remember { mutableStateOf<List<ArchiveEngine.Entry>>(emptyList()) }
    var title by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var encrypted by remember { mutableStateOf(false) }
    var askPassword by remember { mutableStateOf(false) }
    var password by rememberSaveable(archiveUri) { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var canOpenAsFolder by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    val selected = remember { mutableStateMapOf<String, Boolean>() }
    var updating by remember { mutableStateOf(false) }
    var confirmDeletePaths by remember { mutableStateOf<List<String>?>(null) }
    var showCommentDialog by remember { mutableStateOf(false) }
    var testRunning by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<ArchiveEngine.VerifyResult?>(null) }
    var currentPath by rememberSaveable(archiveUri) { mutableStateOf("") }
    var searchActive by rememberSaveable(archiveUri) { mutableStateOf(false) }
    var searchQuery by rememberSaveable(archiveUri) { mutableStateOf("") }

    fun closeSearch() {
        searchActive = false
        searchQuery = ""
    }

    BackHandler(enabled = searchActive) {
        closeSearch()
    }

    BackHandler(enabled = !searchActive && currentPath.isNotBlank()) {
        val parent = currentPath.trimEnd('/').substringBeforeLast('/', "")
        currentPath = if (parent.isNotBlank()) "$parent/" else ""
    }

    val settings = settingsRepo.settingsFlow.collectAsState(initial = AppSettings()).value

    val snackBarManager: SnackbarManager = koinInject()


    val archiveFilter = searchQuery.trim()
    val isArchiveFiltering = archiveFilter.isNotEmpty()

    val isZipLike = remember(title) {
        ArchiveTypes.infer(title.lowercase())?.let { it == ArchiveTypes.Kind.ZIP } == true
    }

    // Visible (top-level directory within currentPath)
    val visible = remember(listing, currentPath, archiveFilter) {
        val dirs = mutableMapOf<String, Int>()   // name -> child count
        val files = mutableListOf<ArchiveEngine.Entry>()
        val lowerFilter = archiveFilter.lowercase()

        val prefix = currentPath
        listing.forEach { e ->
            val p = e.path.replace('\\', '/')
            if (!p.startsWith(prefix)) return@forEach
            val rest = p.removePrefix(prefix)
            val firstSeg = rest.substringBefore('/', missingDelimiterValue = rest)
            val isDirectChildDir = rest.contains('/')
            if (isDirectChildDir) {
                if (firstSeg.isNotBlank() &&
                    (lowerFilter.isEmpty() || firstSeg.lowercase().contains(lowerFilter))
                ) dirs[firstSeg] = (dirs[firstSeg] ?: 0) + 1
            } else if (rest.isNotBlank()) {
                if (lowerFilter.isEmpty() || firstSeg.lowercase().contains(lowerFilter)) {
                    files += e.copy(path = rest) // leaf name
                }
            }
        }

        val dirEntries = dirs.keys.sorted().map { name ->
            ArchiveEngine.Entry(path = ensureDirSuffix(name), isDir = true, size = 0, time = 0L)
        }
        dirEntries + files.sortedBy { it.path.lowercase() }
    }

    val levelTotal = remember(listing, currentPath) {
        val prefix = currentPath
        val children = HashSet<String>()
        listing.forEach { e ->
            val p = e.path.replace('\\', '/')
            if (!p.startsWith(prefix)) return@forEach
            val rest = p.removePrefix(prefix)
            if (rest.isNotBlank()) children.add(rest.substringBefore('/'))
        }
        children.size
    }

    fun openPreview(uri: Uri, name: String, ctx: Context, settings: AppSettings) {
        val finalUri = if (uri.scheme == "file") {
            try {
                FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", File(requireNotNull(uri.path)))
            } catch (e: Exception) {
                AppLog.w("ArchiveViewer", "FileProvider failed: $uri", e)
                null
            }
        } else uri
        if (finalUri == null) {
            snackBarManager.show(msgNoAppAvailable)
            return
        }
        runCatching {
            ctx.grantUriPermission(
                ctx.packageName, finalUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        scope.launch {
            ctx.openContent(
                src = finalUri,
                displayName = name,
                preferBuiltInViewers = settings.preferBuiltInViewers,
                preferMime = settings.preferContentResolverMime,
                forceChooser = false
            )
        }
    }


    suspend fun load() {
        loading = true
        error = null
        canOpenAsFolder = false
        val name = io.queryDisplayName(archiveUri)
        title = name

        // Inspect mime and extension
        val doc = io.docFileFromUri(archiveUri)
        val mimeType = doc?.type ?: ""
        val fileName = name.lowercase()
        val zipLikeNow = ArchiveTypes.infer(fileName)?.let { it == ArchiveTypes.Kind.ZIP } == true

        if (doc?.isDirectory == true && mimeType.startsWith("vnd.android.document") ) {
            loading = false
            error = msgSelectedIsFolder
            canOpenAsFolder = true
            listing = emptyList()
            return
        }

        // Fallback lister for ZIP/APK using Apache Commons Compress
        @Suppress("DEPRECATION")
        fun listWithCommonsZip(): List<ArchiveEngine.Entry> = runCatching {
            io.openIn(archiveUri).use { input ->
                ZipArchiveInputStream(input).use { zin ->
                    val out = mutableListOf<ArchiveEngine.Entry>()
                    var e = zin.nextZipEntry
                    while (e != null) {
                        val n = e.name ?: ""
                        if (n.isNotBlank()) {
                            out.add(
                                ArchiveEngine.Entry(
                                    path = n,
                                    isDir = e.isDirectory,
                                    size = if (e.size >= 0) e.size else 0L,
                                    time = e.time
                                )
                            )
                        }
                        e = zin.nextZipEntry
                    }
                    out
                }
            }
        }.getOrElse { emptyList() }

        val stagedSplit = runCatching { withContext(Dispatchers.IO) { io.stageSplitSet(archiveUri) } }
            .getOrNull()

        val result = runCatching {
            withContext(Dispatchers.IO) {
                archive.list(
                    name,
                    { io.openIn(archiveUri) },
                    password = password.ifBlank { null }?.toCharArray(),
                    stagedSplit = stagedSplit
                )
            }
        }

        result.onSuccess { res ->
            encrypted = res.encrypted
            listing = res.entries
            loading = false
            if (res.authFailed) {
                password = ""
                askPassword = true
            } else if (encrypted && password.isBlank()) {
                askPassword = true
            }
            if (!res.authFailed && listing.isEmpty() && res.error != null) {
                error = res.error
            }
            if (listing.isEmpty() && zipLikeNow) {
                val fb = withContext(Dispatchers.IO) { listWithCommonsZip() }
                if (fb.isNotEmpty()) listing = fb
            }
        }.onFailure { ex ->
            loading = false
            listing = emptyList()

            if (zipLikeNow) {
                val fb = withContext(Dispatchers.IO) { listWithCommonsZip() }
                if (fb.isNotEmpty()) {
                    error = null
                    listing = fb
                    return@onFailure
                }
            }

            val msg = ex.localizedMessage ?: msgUnknownError
            error = when {
                msg.contains("EISDIR", ignoreCase = true) ||
                        msg.contains("is a directory", ignoreCase = true) -> {
                    canOpenAsFolder = true
                    msgFolderNotArchive
                }
                msg.contains("password", ignoreCase = true) ||
                        msg.contains("Wrong Password", ignoreCase = true) -> {
                    askPassword = true
                    msgArchivePassword
                }
                msg.contains("not supported", ignoreCase = true) -> {
                    msgArchiveFormat
                }
                else -> fmtFailedArchive.format(msg)
            }
        }

        selected.clear()
    }

    fun runUpdate(
        remove: List<String> = emptyList(),
        add: List<Pair<String, () -> java.io.InputStream>> = emptyList(),
        comment: String? = null,
        replaceComment: Boolean = false,
    ) {
        scope.launch {
            updating = true
            error = null
            try {
                withContext(Dispatchers.IO) {
                    archive.updateZip(
                        title,
                        { io.openIn(archiveUri) },
                        password = password.ifBlank { null }?.toCharArray(),
                        remove = remove,
                        add = add,
                        comment = comment,
                        replaceComment = replaceComment,
                        writeBack = { io.openOut(archiveUri) }
                    )
                }
                selectionMode = false
                load()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: msgUnknownError
            } finally {
                updating = false
            }
        }
    }

    val addPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val pairs = uris.map { uri ->
                val entryName = io.queryDisplayName(uri).ifBlank { "item" }
                entryName to { io.openIn(uri) }
            }
            runUpdate(add = pairs)
        }
    }

    fun openApkInstaller() {
        val installUri = when (archiveUri.scheme) {
            "file" -> try {
                FileProvider.getUriForFile(
                    ctx,
                    "${ctx.packageName}.fileprovider",
                    File(requireNotNull(archiveUri.path))
                )
            } catch (e: Exception) {
                AppLog.w("ArchiveViewer", "install FileProvider failed: $archiveUri", e)
                snackBarManager.show(msgFileProvider)
                return
            }
            else -> archiveUri
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(installUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val pm = ctx.packageManager
        if (intent.resolveActivity(pm) != null) {
            runCatching { ctx.startActivity(intent) }.onFailure {
                snackBarManager.show(msgCannotLaunch)
            }
        } else {
            snackBarManager.show(msgNoInstaller)
        }
    }

    LaunchedEffect(archiveUri) { load() }
    LaunchedEffect(password) { if (password.isNotEmpty()) load() }

    Scaffold(
        topBar = {
            AppTopBar(
                title = { Text(title.ifBlank { stringResource(R.string.archive) }) },
                navigationIcon = {
                    val canGoUp = currentPath.isNotBlank()
                    IconButton(onClick = {
                        if (canGoUp) {
                            val parent = currentPath.trimEnd('/').substringBeforeLast('/', "")
                            currentPath = if (parent.isNotBlank()) "$parent/" else ""
                        } else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                },
                actions = {
                    if (listing.isNotEmpty()) {
                        IconButton(onClick = { searchActive = true }) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search))
                        }
                        var overflowMenu by remember { mutableStateOf(false) }
                        val hasSelection = selectionMode && selected.values.any { it }
                        val isApk = remember(title) { title.lowercase().endsWith(".apk") }
                        Box {
                            IconButton(onClick = { overflowMenu = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options))
                            }
                            DropdownMenu(
                                expanded = overflowMenu,
                                onDismissRequest = { overflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.extract_all)) },
                                    leadingIcon = { Icon(Icons.Filled.FileOpen, null) },
                                    onClick = {
                                        overflowMenu = false
                                        onExtractTo(archiveUri, password.ifBlank { null })
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.select_entries)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.FactCheck, null) },
                                    trailingIcon = { if (selectionMode) Icon(Icons.Filled.Check, null) },
                                    onClick = {
                                        overflowMenu = false
                                        selectionMode = !selectionMode
                                    }
                                )
                                if (hasSelection) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.extract_selected)) },
                                        leadingIcon = { Icon(Icons.Filled.DoneAll, null) },
                                        onClick = {
                                            overflowMenu = false
                                            val paths = selected.entries.filter { it.value }.map { it.key }
                                            onExtractSelected(archiveUri, paths, password.ifBlank { null })
                                        }
                                    )
                                }
                                if (isZipLike && !updating) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.add_files)) },
                                        leadingIcon = { Icon(Icons.Filled.Add, null) },
                                        onClick = {
                                            overflowMenu = false
                                            addPicker.launch("*/*")
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.archive_comment)) },
                                        leadingIcon = { Icon(Icons.Filled.Comment, null) },
                                        onClick = {
                                            overflowMenu = false
                                            showCommentDialog = true
                                        }
                                    )
                                }
                                if (isZipLike && hasSelection && !updating) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.delete)) },
                                        leadingIcon = { Icon(Icons.Filled.Delete, null) },
                                        onClick = {
                                            overflowMenu = false
                                            val picked = selected.entries.filter { it.value }.map { it.key }.toSet()
                                            val expanded = listing
                                                .filter { e -> !e.isDir && picked.any { p -> e.path == p || e.path.startsWith(p.trimEnd('/') + "/") } }
                                                .map { it.path }
                                            confirmDeletePaths = picked.toList() + expanded.filter { it !in picked }
                                        }
                                    )
                                }
                                if (isApk) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.install_open_with)) },
                                        leadingIcon = { Icon(Icons.Default.InstallDesktop, null) },
                                        onClick = {
                                            overflowMenu = false
                                            openApkInstaller()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.test_archive)) },
                                    leadingIcon = { Icon(Icons.Filled.Verified, null) },
                                    enabled = !testRunning && !updating,
                                    onClick = {
                                        overflowMenu = false
                                        testRunning = true
                                        scope.launch {
                                            val outcome = runCatching {
                                                withContext(Dispatchers.IO) {
                                                    archive.verify(
                                                        title,
                                                        { io.openIn(archiveUri) },
                                                        password = password.ifBlank { null }?.toCharArray()
                                                    )
                                                }
                                            }
                                            testRunning = false
                                            testResult = outcome.getOrElse { e ->
                                                ArchiveEngine.VerifyResult(
                                                    false, 0,
                                                    error = e.message ?: e.toString()
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        }
                        
                    }
                }
            )
            if (searchActive) {
                SearchFilterBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    matchCount = visible.size,
                    totalCount = levelTotal,
                    onClose = { closeSearch() },
                )
            }
        }
    ) { pv ->
        Column(Modifier.fillMaxSize().padding(pv)) {
            AnimatedContent(
                targetState = Triple(loading, error, listing.isNotEmpty()),
                label = "archive_content_xfade",
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) }
            ) { (isLoading, err, hasList) ->
                when {
                    isLoading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            LoadingIndicator()
                        }
                    }
                    err != null -> {
                        Column(Modifier.padding(16.dp)) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(
                                        err,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (canOpenAsFolder) {
                                        Spacer(Modifier.height(12.dp))
                                        Button(
                                            onClick = { onOpenAsFolder(archiveUri) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary
                                            )
                                        ) {
                                            Text(stringResource(R.string.open_as_folder))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    hasList && visible.isEmpty() && isArchiveFiltering -> {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                stringResource(R.string.search_no_matches),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    hasList && visible.isEmpty() -> {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                stringResource(R.string.this_folder_is_empty_or_inaccessible),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    hasList -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(visible, key = { it.path }) { e ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    onClick = {
                                        if (e.isDir) {
                                            currentPath = ensureDirSuffix(
                                                if (currentPath.isBlank()) e.path
                                                else currentPath + e.path
                                            )
                                        } else {
                                            val pathInArchive = currentPath + e.path
                                            scope.launch {
                                                val uri = try {
                                                    extractEntryToCache(
                                                        pathInArchive = pathInArchive,
                                                        ctx = ctx,
                                                        archiveName = title,
                                                        archiveUri = archiveUri,
                                                        pwd = password.ifBlank { null },
                                                        archiveEngine = archive,
                                                        safIo = io,
                                                        cacheManager = cacheManager
                                                    )
                                                } catch (e: PasswordRequiredException) {
                                                    password = ""
                                                    askPassword = true
                                                    null
                                                } catch (e: net.lingala.zip4j.exception.ZipException) {
                                                    if (password.isNotBlank() &&
                                                        e.type == net.lingala.zip4j.exception.ZipException.Type.WRONG_PASSWORD
                                                    ) {
                                                        password = ""
                                                        askPassword = true
                                                    }
                                                    null
                                                } catch (e: CorruptedInputException) {
                                                    if (password.isNotBlank()) {
                                                        password = ""
                                                        askPassword = true
                                                    }
                                                    null
                                                } catch (e: kotlinx.coroutines.CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    AppLog.w("ArchiveViewer", "preview extract failed: $pathInArchive", e)
                                                    null
                                                }
                                                if (uri != null) openPreview(uri, e.path, ctx, settings)
                                            }
                                        }
                                    }
                                ) {
                                    ListItem(
                                        headlineContent = { Text(e.path.trimEnd('/')) },
                                        supportingContent = {
                                            val kind = stringResource(if (e.isDir) R.string.folder else R.string.file)
                                            val meta = buildString {
                                                append(kind)
                                                if (!e.isDir && e.size > 0) {
                                                    append(" • ${formatSize(e.size)}")
                                                }
                                            }
                                            Text(meta)
                                        },
                                        trailingContent = {
                                            if (selectionMode) {
                                                val fullKey = if (e.isDir) {
                                                    currentPath + e.path.trimEnd('/') + "/"
                                                } else {
                                                    currentPath + e.path
                                                }
                                                val checked = selected[fullKey] == true
                                                Checkbox(
                                                    checked = checked,
                                                    onCheckedChange = { selected[fullKey] = it }
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                stringResource(R.string.no_entries_in_archive),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (askPassword) {
        var local by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { askPassword = false },
            title = { Text(stringResource(R.string.password_required)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.archive_encrypted))
                    OutlinedTextField(
                        value = local,
                        onValueChange = { local = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text(stringResource(R.string.password_plain)) },
                        colors = ThemeDefaults.outlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        askPassword = false
                        password = local
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(stringResource(R.string.unlock))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { askPassword = false },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    confirmDeletePaths?.let { paths ->
        AlertDialog(
            onDismissRequest = { confirmDeletePaths = null },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(stringResource(R.string.delete_entries_confirm, paths.size)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeletePaths = null
                    runUpdate(remove = paths)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePaths = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showCommentDialog) {
        var draft by remember(showCommentDialog) { mutableStateOf("") }
        var commentLoading by remember(showCommentDialog) { mutableStateOf(true) }
        LaunchedEffect(showCommentDialog) {
            draft = withContext(Dispatchers.IO) {
                runCatching {
                    archive.readComment(
                        title,
                        { io.openIn(archiveUri) },
                        password = password.ifBlank { null }?.toCharArray()
                    )
                }.getOrNull().orEmpty()
            }
            commentLoading = false
        }
        AlertDialog(
            onDismissRequest = { showCommentDialog = false },
            title = { Text(stringResource(R.string.archive_comment)) },
            text = {
                if (commentLoading) {
                    CircularProgressIndicator()
                } else {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text(stringResource(R.string.archive_comment)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !commentLoading,
                    onClick = {
                        showCommentDialog = false
                        runUpdate(comment = draft, replaceComment = true)
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showCommentDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    testResult?.let { outcome ->
        AlertDialog(
            onDismissRequest = { testResult = null },
            title = { Text(stringResource(R.string.test_archive)) },
            text = {
                Text(
                    when {
                        outcome.error != null ->
                            stringResource(R.string.test_archive_failed, outcome.error)
                        outcome.ok ->
                            stringResource(R.string.test_archive_ok, outcome.checked)
                        else -> stringResource(
                            R.string.test_archive_bad_entry,
                            outcome.checked,
                            outcome.failedPath.orEmpty()
                        )
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { testResult = null }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (updating) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.updating_archive)) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.please_wait))
                }
            },
            confirmButton = {}
        )
    }
}

// Helpers

private suspend fun extractEntryToCache(
    pathInArchive: String,
    ctx: Context,
    archiveName: String,
    archiveUri: Uri,
    pwd: String?,
    archiveEngine: ArchiveEngine,
    safIo: SafIo,
    cacheManager: CacheManager
): Uri? = withContext(Dispatchers.IO) {
    val stagedSplit = runCatching { safIo.stageSplitSet(archiveUri) }.getOrNull()
    try {
        fun norm(p: String) = p.trim().trimStart('/').replace('\\', '/')
        val cleanTarget = norm(pathInArchive)
        if (cleanTarget.isBlank() || cleanTarget.split('/').any { it == ".." || it == "." }) return@withContext null
        val rawName = cleanTarget.substringAfterLast('/').ifEmpty { "item" }
        val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(64).ifBlank { "item" }
        val out = cacheManager.tempFile(CacheManager.Area.Previews, "preview_", "_$safeName")
        var found = false
        val stagedSplit = runCatching { safIo.stageSplitSet(archiveUri) }.getOrNull()

        archiveEngine.extractAll(
            archiveName.ifBlank { "archive" },
            { safIo.openIn(archiveUri) },
            create = { p, isDir ->
                val candidate = norm(p)
                if (candidate != cleanTarget || isDir) {
                    object : OutputStream() {
                        override fun write(b: Int) {}
                        override fun write(b: ByteArray, off: Int, len: Int) {}
                    }
                } else {
                    found = true
                    FileOutputStream(out)
                }
            },
            password = pwd?.toCharArray(),
            onProgress = { _, _ -> },
            stagedSplit = stagedSplit
        )
        if (found && out.exists() && out.length() > 0) {
            runCatching {
                FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", out)
            }.getOrElse { Uri.fromFile(out) }
        } else {
            runCatching { out.delete() }
            null
        }
    } catch (e: PasswordRequiredException) {
        throw e
    } catch (e: net.lingala.zip4j.exception.ZipException) {
        if (pwd != null && e.type == net.lingala.zip4j.exception.ZipException.Type.WRONG_PASSWORD) throw e
        AppLog.w("ArchiveViewer", "extractEntryToCache failed: $pathInArchive", e)
        null
    } catch (e: CorruptedInputException) {
        if (pwd != null) throw e
        AppLog.w("ArchiveViewer", "extractEntryToCache failed: $pathInArchive", e)
        null
    } catch (e: Exception) {
        AppLog.w("ArchiveViewer", "extractEntryToCache failed: $pathInArchive", e)
        null
    } finally {
        safIo.releaseStagedSplit(stagedSplit)
    }
}

private fun ensureDirSuffix(p: String) = if (p.endsWith("/")) p else "$p/"
