package app.fluffy.ui.screens

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import app.fluffy.R
import app.fluffy.data.repository.Bookmark
import app.fluffy.io.FileSystemAccess
import app.fluffy.io.ShellEntry
import app.fluffy.io.ShellIo
import app.fluffy.helper.DeviceUtils
import app.fluffy.helper.cardAsFocusGroup
import app.fluffy.ui.components.AlertBanner
import app.fluffy.ui.components.AlertBannerManager
import app.fluffy.ui.components.ConfirmationDialog
import app.fluffy.ui.components.FileGridItem
import app.fluffy.ui.components.FileListRow
import app.fluffy.ui.components.DialogCloseButton
import app.fluffy.ui.components.ItemPropertiesDialog
import app.fluffy.ui.components.RowModel
import app.fluffy.ui.components.TvDialogScrollBox
import app.fluffy.ui.components.toRowModel
import app.fluffy.ui.dialogs.AddBookmarkDialog
import app.fluffy.viewmodel.BrowseLocation
import app.fluffy.viewmodel.FileBrowserState
import app.fluffy.util.UiFormat.formatDate
import app.fluffy.util.UiFormat.formatSize
import app.fluffy.viewmodel.QuickAccessItem
import app.fluffy.archive.ArchiveEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.File

data class ZipCreateRequest(
    val sources: List<Uri>,
    val targetDir: Uri? = null,
    val outName: String,
    val password: String?,
    val encryption: ArchiveEngine.ZipEncryption,
    val comment: String?,
    val splitBytes: Long?,
    val overwrite: Boolean,
)

val ArchiveEngine.ZipEncryption.labelRes: Int
    get() = when (this) {
        ArchiveEngine.ZipEncryption.NONE -> R.string.zip_encryption_none
        ArchiveEngine.ZipEncryption.ZIP_CRYPTO -> R.string.zip_encryption_zipcrypto
        ArchiveEngine.ZipEncryption.AES_128 -> R.string.zip_encryption_aes128
        ArchiveEngine.ZipEncryption.AES_192 -> R.string.zip_encryption_aes192
        ArchiveEngine.ZipEncryption.AES_256 -> R.string.zip_encryption_aes256
    }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FileBrowserScreen(
    state: FileBrowserState,
    isPickerMode: Boolean = false,
    onPickFile: (Uri) -> Unit = {},
    onPickRoot: (() -> Unit)? = null,
    onOpenDir: (Uri) -> Unit,
    onBack: () -> Unit,
    onExtractArchive: (Uri, Uri) -> Unit,
    onCreateZip: (ZipCreateRequest) -> Unit,
    taskMode: Boolean = false,
    zipSplitEnabled: Boolean = false,
    onZipSplitEnabledChange: (Boolean) -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenTasks: () -> Unit,
    onAddBookmark: (String) -> Unit = {},
    onOpenContent: (Uri, String) -> Unit = { _, _ -> },
    onOpenWith: (Uri, String) -> Unit = { _, _ -> },
    onOpenArchive: (Uri) -> Unit,
    onOpenRecursiveSearch: (Uri) -> Unit = {},
    onOpenDuplicates: (Uri) -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onTrashSelected: (List<Uri>) -> Unit = {},
    trashEnabled: Boolean = false,
    onCopySelected: (List<Uri>) -> Unit = {},
    onMoveSelected: (List<Uri>) -> Unit = {},
    onDeleteSelected: (List<Uri>) -> Unit = {},
    onShareSelected: (List<Uri>) -> Unit = {},
    onPasteClipboard: (String) -> Unit = {},
    onRenameOne: (Uri, String, String) -> Unit = { _, _, _ -> },
    onCreate7z: (List<Uri>, String, String?, Uri?, Boolean) -> Unit = { _, _, _, _, _ -> },
    onOpenFile: (File) -> Unit = {},
    onQuickAccessClick: (QuickAccessItem) -> Unit = {},
    onBookmarkClick: (Bookmark) -> Unit = {},
    onRemoveBookmark: (Bookmark) -> Unit = {},
    customBookmarks: List<Bookmark> = emptyList(),
    onRequestPermission: () -> Unit = {},
    onShowQuickAccess: () -> Unit = {},
    onCreateFolder: (String) -> Unit = {},
    onCreateFile: (String) -> Unit = {},
    onCreatedItemHandled: () -> Unit = {},
    showFileCount: Boolean = true,
    showStorageInfo: Boolean = true,
    viewMode: Int = 0,
    showThumbnails: Boolean = true,
    onViewModeChange: (Int) -> Unit = {},

    pickFolderMode: Boolean = false,
    pickFolderTitle: String = "Choose destination folder",
    onPickFolder: (Uri) -> Unit = {},
    onCancelPickFolder: () -> Unit = {},

    isTreePickMode: Boolean = false,
    isCreateDocumentMode: Boolean = false,
    createDocumentInitialName: String? = null,
    onPickTreeFolder: (Uri) -> Unit = {},
    onCancelTreePick: () -> Unit = {},
    onCreateDocumentConfirmed: (Uri, String) -> Unit = { _, _ -> },
) {
    val shellIo: ShellIo = koinInject()
    val safIo: app.fluffy.io.SafIo = koinInject()

    val currentLocation = state.currentLocation
    val canUp = state.stack.size > 1
    val canGoBack = currentLocation != null && currentLocation !is BrowseLocation.QuickAccess

    val context = LocalContext.current

    val selected = state.selectedItems
    val currentDirKey = when (val loc = currentLocation) {
        is BrowseLocation.FileSystem -> "file:${loc.file.absolutePath}"
        is BrowseLocation.SAF -> "saf:${loc.uri}"
        else -> "qa"
    }
    val selectedFiles = remember(currentDirKey) { mutableStateListOf<File>() }
    LaunchedEffect(currentDirKey) {
        selectedFiles.clear()
    }
    var showZipNameDialog by remember { mutableStateOf(false) }
    var show7zDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Uri?>(null) }
    var renameOriginalName by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameTextFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showPasteClipboardDialog by remember { mutableStateOf(false) }
    var createMenuExpanded by remember { mutableStateOf(false) }
    var overflowMenuExpanded by remember { mutableStateOf(false) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var pendingBookmarkName by remember { mutableStateOf("") }
    var showStorageInfoDialog by remember { mutableStateOf(false) }
    var showPropertiesDialog by remember { mutableStateOf(false) }
    var propertiesUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val scope = rememberCoroutineScope()
    var showCtaBanner by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        showCtaBanner = AlertBannerManager.shouldShowBanner(context)
    }

    var pendingZipRequest by remember { mutableStateOf<ZipCreateRequest?>(null) }
    var pending7zName by remember { mutableStateOf<String?>(null) }
    var pending7zPwd by remember { mutableStateOf<String?>(null) }
    var showOverwriteConfirm by remember { mutableStateOf(false) }
    var overwriteMessage by remember { mutableStateOf("") }

    val currentDirUri: Uri? = when (currentLocation) {
        is BrowseLocation.FileSystem -> Uri.fromFile(currentLocation.file)
        is BrowseLocation.SAF -> state.currentDir
        else -> null
    }

    val anySelected = selected.isNotEmpty() || selectedFiles.isNotEmpty()

    val isShellDir = state.currentDir?.scheme in listOf("root", "shizuku", "sftp", "ftp", "smb", "webdav")
    val isFileSystemDir = state.currentLocation is BrowseLocation.FileSystem

    var searchActive by rememberSaveable(currentDirKey) { mutableStateOf(false) }
    var searchQuery by rememberSaveable(currentDirKey) { mutableStateOf("") }

    val filterQuery = searchQuery.trim()
    val isFiltering = filterQuery.isNotEmpty()

    // Filtering is done on the source lists, before RowModel mapping, so the
    // per-item stat calls in toRowModel() stay lazy inside the list item scope.
    val visibleNames: String? = remember(filterQuery) {
        if (filterQuery.isEmpty()) null else filterQuery.lowercase()
    }

    val fileRows: List<File> = remember(state.fileItems, visibleNames) {
        if (visibleNames == null) state.fileItems else state.fileItems.filter { it.name.lowercase().contains(visibleNames) }
    }
    val shellRows: List<ShellEntry> = remember(state.shellItems, visibleNames) {
        if (visibleNames == null) state.shellItems else state.shellItems.filter { it.name.lowercase().contains(visibleNames) }
    }
    val docRows: List<DocumentFile> = remember(state.items, visibleNames) {
        if (visibleNames == null) state.items else state.items.filter { (it.name ?: "").lowercase().contains(visibleNames) }
    }

    val browseCount: Int
    val visibleCount: Int
    when {
        isFileSystemDir -> { browseCount = state.fileItems.size; visibleCount = fileRows.size }
        state.currentLocation is BrowseLocation.SAF && isShellDir -> { browseCount = state.shellItems.size; visibleCount = shellRows.size }
        state.currentLocation is BrowseLocation.SAF -> { browseCount = state.items.size; visibleCount = docRows.size }
        else -> { browseCount = 0; visibleCount = 0 }
    }
    val totalCount = browseCount
    val isEmptyFolder = browseCount == 0

    fun closeSearch() {
        searchActive = false
        searchQuery = ""
    }

    BackHandler(enabled = searchActive) {
        closeSearch()
    }

    BackHandler(enabled = canGoBack && !searchActive) {
        onBack()
    }

    val totalItems = if (isFiltering) visibleCount else totalCount
    val allSelected = (selected.size + selectedFiles.size) == totalItems && totalItems > 0

    fun toggleSelectAll() {
        if (allSelected) {
            selected.clear()
            selectedFiles.clear()
            return
        }
        selected.clear()
        selectedFiles.clear()
        if (isFileSystemDir) {
            selectedFiles.addAll(fileRows)
        } else if (isShellDir) {
            selected.addAll(shellRows.map { it.uri })
        } else {
            selected.addAll(docRows.map { it.uri })
        }
    }

    fun uriChildExists(parent: Uri, name: String): Boolean {
        return runCatching { safIo.childExists(parent, name) }.getOrDefault(false)
    }

    fun confirmOrCreateZip(
        name: String,
        pwd: String? = null,
        encryption: ArchiveEngine.ZipEncryption = ArchiveEngine.ZipEncryption.NONE,
        comment: String? = null,
        splitBytes: Long? = null
    ) {
        val dir = currentDirUri ?: return
        val sources = selected + selectedFiles.map { Uri.fromFile(it) }
        val fixedName = if (splitBytes != null && !name.endsWith(".zip", ignoreCase = true)) {
            "$name.zip"
        } else {
            name
        }
        val request = ZipCreateRequest(
            sources = sources,
            targetDir = dir,
            outName = fixedName,
            password = pwd?.ifBlank { null },
            encryption = encryption,
            comment = comment?.ifBlank { null },
            splitBytes = splitBytes,
            overwrite = false
        )
        if (!taskMode && uriChildExists(dir, fixedName)) {
            pendingZipRequest = request
            overwriteMessage = "A file named \"$fixedName\" already exists here. Overwrite it?"
            showOverwriteConfirm = true
        } else {
            onCreateZip(request)
            selected.clear(); selectedFiles.clear()
        }
    }

    fun confirmOrCreate7z(name: String, pwd: String?) {
        val dir = currentDirUri ?: return
        val sources = selected + selectedFiles.map { Uri.fromFile(it) }
        if (!taskMode && uriChildExists(dir, name)) {
            pending7zName = name
            pending7zPwd = pwd
            overwriteMessage = "A file named \"$name\" already exists here. Overwrite it?"
            showOverwriteConfirm = true
        } else {
            onCreate7z(sources, name, pwd?.ifBlank { null }, dir, false)
            selected.clear(); selectedFiles.clear()
        }
    }

    Scaffold(
        topBar = {
            Column {
                if (showCtaBanner) {
                    AlertBanner(
                        text = stringResource(R.string.cta_banner),
                        linkText = stringResource(R.string.learn_more),
                        url = "https://keepandroidopen.org",
                        onDismiss = {
                            showCtaBanner = false
                            scope.launch { AlertBannerManager.dismissBanner() }
                        }
                    )
                }
                TopAppBar(
                    title = {
                        Text(
                            text = when (currentLocation) {
                                is BrowseLocation.FileSystem -> currentLocation.file.absolutePath
                                is BrowseLocation.SAF -> state.currentDir?.toString() ?: stringResource(R.string.saf_location)
                                is BrowseLocation.QuickAccess -> stringResource(R.string.quick_access)
                                null -> stringResource(R.string.select_a_location)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (canUp) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                            }
                        } else {
                            IconButton(onClick = onShowQuickAccess) {
                                Icon(Icons.Default.Home, contentDescription = stringResource(R.string.home))
                            }
                        }
                    },
                    actions = {
                        if (currentLocation !is BrowseLocation.QuickAccess) {
                            // Create dropdown menu (New File / New Folder)
                            if (!pickFolderMode) {
                                Box {
                                    IconButton(onClick = { createMenuExpanded = true }) {
                                        Icon(Icons.Default.CreateNewFolder, contentDescription = stringResource(R.string.create))
                                    }
                                    DropdownMenu(
                                        expanded = createMenuExpanded,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        onDismissRequest = { createMenuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.new_folder)) },
                                            leadingIcon = { Icon(Icons.Default.CreateNewFolder, null) },
                                            onClick = {
                                                createMenuExpanded = false
                                                showNewFolderDialog = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.new_file)) },
                                            leadingIcon = { Icon(Icons.Default.Description, null) },
                                            onClick = {
                                                createMenuExpanded = false
                                                showNewFileDialog = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.paste_from_clipboard)) },
                                            leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                            onClick = {
                                                createMenuExpanded = false
                                                showPasteClipboardDialog = true
                                            }
                                        )
                                    }
                                }
                            }
                            if (totalCount > 0) {
                                IconButton(onClick = { searchActive = true }) {
                                    Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search))
                                }
                            }
                        }
                        if (showStorageInfo &&
                            currentLocation is BrowseLocation.QuickAccess &&
                            state.canAccessFileSystem
                        ) {
                            IconButton(onClick = { showStorageInfoDialog = true }) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = stringResource(R.string.storage_info)
                                )
                            }
                        }
                        IconButton(onClick = onOpenSettings) {
                                Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings))
                        }
                        Box {
                            IconButton(onClick = { overflowMenuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more))
                            }
                            DropdownMenu(
                                expanded = overflowMenuExpanded,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                onDismissRequest = { overflowMenuExpanded = false }
                            ) {
                                if (currentLocation !is BrowseLocation.QuickAccess && totalItems > 0 && !pickFolderMode) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (allSelected) R.string.deselect_all else R.string.select_all
                                                )
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Default.Checklist, null) },
                                        onClick = {
                                            overflowMenuExpanded = false
                                            toggleSelectAll()
                                        }
                                    )
                                }
                                if (!pickFolderMode && currentLocation !is BrowseLocation.QuickAccess && currentDirUri != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.search_recursive)) },
                                        leadingIcon = { Icon(Icons.Default.Search, null) },
                                        onClick = {
                                            overflowMenuExpanded = false
                                            onOpenRecursiveSearch(currentDirUri)
                                        }
                                    )
                                }
                                if (!pickFolderMode && currentLocation !is BrowseLocation.QuickAccess && currentDirUri != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.find_duplicates)) },
                                        leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                        onClick = {
                                            overflowMenuExpanded = false
                                            onOpenDuplicates(currentDirUri)
                                        }
                                    )
                                }
                                if (!pickFolderMode && currentLocation !is BrowseLocation.QuickAccess) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.add_bookmark)) },
                                        leadingIcon = { Icon(Icons.Default.Bookmark, null) },
                                        onClick = {
                                            overflowMenuExpanded = false
                                            pendingBookmarkName = when (currentLocation) {
                                                is BrowseLocation.FileSystem -> currentLocation.file.name.ifBlank { currentLocation.file.absolutePath }
                                                is BrowseLocation.SAF -> {
                                                    val path = state.currentDir?.path
                                                    path?.trimEnd('/')?.substringAfterLast('/') ?: ""
                                                }
                                                else -> ""
                                            }
                                            showAddBookmarkDialog = true
                                        }
                                    )
                                }
                                if (!pickFolderMode && currentLocation !is BrowseLocation.QuickAccess && currentDirUri != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.properties)) },
                                        leadingIcon = { Icon(Icons.Default.Info, null) },
                                        onClick = {
                                            overflowMenuExpanded = false
                                            propertiesUris = listOf(currentDirUri)
                                            showPropertiesDialog = true
                                        }
                                    )
                                }
                                if (!pickFolderMode && trashEnabled) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.trash)) },
                                        leadingIcon = { Icon(Icons.Default.Delete, null) },
                                        onClick = {
                                            overflowMenuExpanded = false
                                            onOpenTrash()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tasks)) },
                                    leadingIcon = { Icon(Icons.Default.Archive, null) },
                                    onClick = {
                                        overflowMenuExpanded = false
                                        onOpenTasks()
                                    }
                                )
                                if (canUp && currentLocation !is BrowseLocation.QuickAccess) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.home)) },
                                        leadingIcon = { Icon(Icons.Default.Home, null) },
                                        onClick = {
                                            overflowMenuExpanded = false
                                            onShowQuickAccess()
                                        }
                                    )
                                }
                                if (currentLocation !is BrowseLocation.QuickAccess) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(if (viewMode == 0) R.string.option_grid else R.string.option_list))
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (viewMode == 0) Icons.Filled.GridView
                                                              else Icons.AutoMirrored.Filled.ViewList,
                                                null
                                            )
                                        },
                                        onClick = {
                                            overflowMenuExpanded = false
                                            onViewModeChange(if (viewMode == 0) 1 else 0)
                                        }
                                    )
                                }
                                if (!pickFolderMode && onPickRoot != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.pick_saf_folder)) },
                                        leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                                        onClick = {
                                            overflowMenuExpanded = false
                                            onPickRoot?.invoke()
                                        }
                                    )
                                }
                            }
                        }
                    }
                )

                var pendingCreateName by rememberSaveable(createDocumentInitialName) {
                    mutableStateOf(createDocumentInitialName ?: "")
                }

                if (searchActive) {
                    SearchFilterBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        matchCount = visibleCount,
                        totalCount = totalCount,
                        onClose = { closeSearch() },
                    )
                } else if (isTreePickMode) {
                    if (isCreateDocumentMode) {
                        CreateDocumentBar(
                            pendingCreateName = pendingCreateName,
                            onNameChange = { pendingCreateName = it },
                            currentDirUri = currentDirUri,
                            onCancel = onCancelTreePick,
                            onConfirm = { name, dir -> onCreateDocumentConfirmed(dir, name) },
                        )
                    } else {
                        PickFolderBar(
                            currentDirUri = currentDirUri,
                            onCancel = onCancelTreePick,
                            onConfirm = { dir -> onPickTreeFolder(dir) },
                        )
                    }
                } else if (pickFolderMode) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = pickFolderTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = onCancelPickFolder) { Text(stringResource(R.string.cancel)) }
                                Button(
                                    onClick = { currentDirUri?.let(onPickFolder) },
                                    enabled = currentDirUri != null
                                ) { Text(stringResource(R.string.use_this_folder)) }
                            }
                        }
                    }
                } else if (isPickerMode && currentLocation !is BrowseLocation.QuickAccess) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.select_a_file),
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // Animated selection action bar (disabled during picker/folder-pick mode)
                AnimatedVisibility(
                    visible = (selected.isNotEmpty() || selectedFiles.isNotEmpty()) &&
                            currentLocation !is BrowseLocation.QuickAccess &&
                            !isPickerMode &&
                            !pickFolderMode,
                    enter = fadeIn(animationSpec = tween(200)),
                    exit = fadeOut(animationSpec = tween(200))
                ) {
                    val count = selected.size + selectedFiles.size
                    val allSelectedUris = selected + selectedFiles.map { Uri.fromFile(it) }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        pluralStringResource(R.plurals.selected_count, count, count),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    TooltipBox(
                                        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                                            TooltipAnchorPosition.Above
                                        ),
                                        tooltip = { PlainTooltip { Text(stringResource(R.string.clear)) } },
                                        state = rememberTooltipState(),
                                    ) {
                                        IconButton(
                                            onClick = {
                                                selected.clear()
                                                selectedFiles.clear()
                                            }
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = stringResource(R.string.clear),
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    AssistChip(
                                        onClick = { showZipNameDialog = true },
                                        label = { Text(stringResource(R.string.zip)) },
                                        leadingIcon = {
                                            Icon(Icons.Default.FolderZip, null, Modifier.size(18.dp))
                                        }
                                    )
                                    AssistChip(
                                        onClick = { show7zDialog = true },
                                        label = { Text("7z") },
                                        leadingIcon = {
                                            Icon(Icons.Default.Archive, null, Modifier.size(18.dp))
                                        }
                                    )

                                    if (trashEnabled) {
                                        AssistChip(
                                            onClick = {
                                                onTrashSelected(allSelectedUris)
                                                selected.clear()
                                                selectedFiles.clear()
                                            },
                                            label = { Text(stringResource(R.string.move_to_trash)) },
                                            leadingIcon = {
                                                Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                                            }
                                        )
                                    }
                                    AssistChip(
                                        onClick = { onShareSelected(allSelectedUris) },
                                        label = { Text(stringResource(R.string.share)) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Share, null, Modifier.size(18.dp))
                                        }
                                    )
                                    AssistChip(
                                        onClick = { onCopySelected(allSelectedUris) },
                                        label = { Text(stringResource(R.string.copy)) },
                                        leadingIcon = {
                                            Icon(Icons.Default.ContentCopy, null, Modifier.size(18.dp))
                                        }
                                    )
                                    AssistChip(
                                        onClick = { onMoveSelected(allSelectedUris); selected.clear(); selectedFiles.clear() },
                                        label = { Text(stringResource(R.string.move)) },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, null, Modifier.size(18.dp))
                                        }
                                    )
                                    AssistChip(
                                        onClick = {
                                            onDeleteSelected(allSelectedUris)
                                            selected.clear()
                                            selectedFiles.clear()
                                        },
                                        label = { Text(stringResource(R.string.delete)) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                                        }
                                    )
                                    AssistChip(
                                        onClick = {
                                            propertiesUris = allSelectedUris
                                            showPropertiesDialog = true
                                        },
                                        label = { Text(stringResource(R.string.info)) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Info, null, Modifier.size(18.dp))
                                        }
                                    )
                                    if (count == 1) {
                                        AssistChip(
                                            onClick = {
                                                val target = allSelectedUris.first()
                                                val name = getNameForUri(target, currentLocation, state) ?: ""
                                                val ext = name.substringAfterLast('.', "")
                                                val baseLen = if (ext.isNotEmpty()) name.length - ext.length - 1 else name.length
                                                renameTarget = target
                                                renameOriginalName = name
                                                renameTextFieldValue = TextFieldValue(text = name, selection = TextRange(0, baseLen))
                                                showRenameDialog = true
                                            },
                                            label = { Text(stringResource(R.string.rename)) },
                                            leadingIcon = {
                                                Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
                                            }
                                        )
                                        AssistChip(
                                            onClick = {
                                                onOpenWith(allSelectedUris.first(), "")
                                            },
                                            label = { Text(stringResource(R.string.open_with)) },
                                            leadingIcon = {
                                                Icon(Icons.Default.OpenWith, null, Modifier.size(18.dp))
                                            }
                                        )
                                    }
                                }
                            }
                    }
                }
            }
        }
    ) {
        val isGrid = viewMode == 1

        val scrollKey = state.currentDir?.path?.takeIf { it.isNotBlank() }
            ?: currentDirUri?.toString()
            ?: currentLocation.toString()
        var scrollMemory by rememberSaveable { mutableStateOf(emptyMap<String, Int>()) }
        val listState = remember(scrollKey) { LazyListState(scrollMemory[scrollKey] ?: 0) }
        val gridState = remember(scrollKey) { LazyGridState(scrollMemory[scrollKey] ?: 0) }
        val createdKey = state.createdItemKey
        LaunchedEffect(createdKey, isFileSystemDir, isGrid, fileRows, shellRows, docRows) {
            if (createdKey == null) return@LaunchedEffect
            val rows = when {
                isFileSystemDir -> fileRows.map { it.absolutePath }
                isShellDir -> shellRows.map { it.uri.toString() }
                else -> docRows.map { it.uri.toString() }
            }
            val index = rows.indexOfFirst { it == createdKey }
            if (index >= 0) {
                if (isGrid) gridState.animateScrollToItem(index) else listState.animateScrollToItem(index)
                onCreatedItemHandled()
            }
        }
        DisposableEffect(scrollKey) {
            onDispose {
                val index = if (isGrid) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
                if (index > 0) scrollMemory = scrollMemory + (scrollKey to index)
            }
        }

        @Composable
        fun FileBrowserEntry(
            model: RowModel,
            selected: Boolean,
            hasSelection: Boolean,
            onToggleSelect: (Boolean) -> Unit,
            onOpenDir: (Uri) -> Unit,
            onOpenArchive: (Uri) -> Unit,
            onOpenContent: (Uri, String) -> Unit,
            onOpenWith: (Uri, String) -> Unit,
            onClick: (() -> Unit)?,
            onExtractHere: (() -> Unit)?,
        ) {
            if (isGrid) {
                FileGridItem(
                    model = model,
                    selected = selected,
                    hasSelection = hasSelection,
                    showFileCount = showFileCount,
                    showThumbnail = showThumbnails,
                    onToggleSelect = onToggleSelect,
                    onOpenDir = onOpenDir,
                    onOpenArchive = onOpenArchive,
                    onOpenContent = onOpenContent,
                    onOpenWith = onOpenWith,
                    onClick = onClick,
                    onExtractHere = onExtractHere,
                )
            } else {
                FileListRow(
                    model = model,
                    selected = selected,
                    hasSelection = hasSelection,
                    showFileCount = showFileCount,
                    showThumbnail = showThumbnails,
                    onToggleSelect = onToggleSelect,
                    onOpenDir = onOpenDir,
                    onOpenArchive = onOpenArchive,
                    onOpenContent = onOpenContent,
                    onOpenWith = onOpenWith,
                    onClick = onClick,
                    onExtractHere = onExtractHere,
                )
            }
        }

        when (currentLocation) {
            is BrowseLocation.QuickAccess -> {
                QuickAccessView(
                    items = state.quickAccessItems,
                    customBookmarks = customBookmarks,
                    onItemClick = onQuickAccessClick,
                    onBookmarkClick = onBookmarkClick,
                    onRemoveBookmark = onRemoveBookmark,
                    onRequestPermission = onRequestPermission,
                    onPickFolder = onPickRoot,
                    hasPermission = state.canAccessFileSystem,
                    modifier = Modifier.padding(it)
                )
            }

            is BrowseLocation.FileSystem, is BrowseLocation.SAF -> {
                if (isEmptyFolder) {
                    EmptyFolderView(
                        pv = it,
                        onBack = onBack,
                        canUp = canUp,
                        onShowQuickAccess = onShowQuickAccess
                    )
                } else if (visibleCount == 0) {
                    NoSearchResultsView(
                        pv = it,
                        onClear = { searchQuery = "" }
                    )
                } else {
                    val listMod = Modifier
                        .fillMaxSize()
                        .padding(it)

                    val content: @Composable (RowModel) -> Unit = { model ->
                        val file = if (isFileSystemDir) {
                            model.uri.path?.let(::File)
                        } else null
                        val isSelected = !pickFolderMode && when {
                            file != null -> selectedFiles.contains(file)
                            else -> selected.contains(model.uri)
                        }
                        FileBrowserEntry(
                            model = model,
                            selected = isSelected,
                            hasSelection = !pickFolderMode && anySelected,
                            onToggleSelect = { toggled ->
                                if (pickFolderMode) return@FileBrowserEntry
                                if (file != null) {
                                    if (toggled) selectedFiles.add(file) else selectedFiles.remove(file)
                                } else {
                                    if (toggled) selected.add(model.uri) else selected.remove(model.uri)
                                }
                            },
                            onOpenDir = {
                                if (file != null) onOpenFile(file) else onOpenDir(model.uri)
                            },
                            onOpenArchive = { onOpenArchive(model.uri) },
                            onOpenContent = { _, _ -> onOpenContent(model.uri, model.name) },
                            onOpenWith = { _, _ -> onOpenWith(model.uri, model.name) },
                            onClick = when {
                                pickFolderMode -> {
                                    if (model.isDir) {
                                        {
                                            if (file != null) onOpenFile(file) else onOpenDir(model.uri)
                                        }
                                    } else null
                                }
                                isPickerMode -> {
                                    {
                                        if (model.isDir) {
                                            if (file != null) onOpenFile(file) else onOpenDir(model.uri)
                                        } else {
                                            onPickFile(model.uri)
                                        }
                                    }
                                }
                                else -> null
                            },
                            onExtractHere = {
                                currentDirUri?.let { targetDir -> onExtractArchive(model.uri, targetDir) }
                            },
                        )
                    }

                    if (isFileSystemDir) {
                        if (isGrid) {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(minSize = 140.dp),
                                modifier = listMod,
                                contentPadding = PaddingValues(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(fileRows, key = { f -> f.absolutePath }) { file ->
                                    content(file.toRowModel())
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = listMod,
                                contentPadding = PaddingValues(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(fileRows, key = { f -> f.absolutePath }) { file ->
                                    content(file.toRowModel())
                                }
                            }
                        }
                    } else if (isShellDir) {
                        if (isGrid) {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(minSize = 140.dp),
                                modifier = listMod,
                                contentPadding = PaddingValues(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(shellRows, key = { e -> e.uri.toString() }) { entry ->
                                    content(entry.toRowModel())
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = listMod,
                                contentPadding = PaddingValues(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(shellRows, key = { e -> e.uri.toString() }) { entry ->
                                    content(entry.toRowModel())
                                }
                            }
                        }
                    } else {
                        if (isGrid) {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(minSize = 140.dp),
                                modifier = listMod,
                                contentPadding = PaddingValues(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(docRows, key = { df -> df.uri.toString() }) { df ->
                                    content(df.toRowModel())
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = listMod,
                                contentPadding = PaddingValues(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(docRows, key = { df -> df.uri.toString() }) { df ->
                                    content(df.toRowModel())
                                }
                            }
                        }
                    }
                }
            }

            null -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(it),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Icon(
                            Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(stringResource(R.string.no_location_selected), style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = onShowQuickAccess) { Text(stringResource(R.string.browse_files)) }
                            onPickRoot?.let { pick -> OutlinedButton(onClick = pick) { Text(stringResource(R.string.pick_folder)) } }
                        }
                    }
                }
            }
        }
    }

    if (showZipNameDialog && currentDirUri != null) {
        var name by rememberSaveable { mutableStateOf("archive.zip") }
        var pwd by rememberSaveable { mutableStateOf("") }
        var encryption by remember { mutableStateOf(ArchiveEngine.ZipEncryption.AES_256) }
        var comment by rememberSaveable { mutableStateOf("") }
        var splitMb by rememberSaveable { mutableStateOf("") }
        var encryptionMenu by remember { mutableStateOf(false) }
        val hasPassword = pwd.isNotBlank()
        val dlgScroll = rememberScrollState()
        val splitEnabled = zipSplitEnabled
        AlertDialog(
            onDismissRequest = { showZipNameDialog = false },
            title = { Text(stringResource(R.string.create_zip)) },
            text = {
                Box(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(dlgScroll),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.filename)) }
                    )
                    OutlinedTextField(
                        value = pwd,
                        onValueChange = { pwd = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text(stringResource(R.string.zip_password)) }
                    )
                    Box {
                        OutlinedTextField(
                            value = stringResource(encryption.labelRes),
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            enabled = hasPassword,
                            label = { Text(stringResource(R.string.zip_encryption)) },
                            trailingIcon = {
                                IconButton(
                                    enabled = hasPassword,
                                    onClick = { encryptionMenu = true }
                                ) {
                                    Icon(
                                        Icons.Default.ArrowDropDown,
                                        contentDescription = null
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(
                            expanded = encryptionMenu,
                            onDismissRequest = { encryptionMenu = false }
                        ) {
                            ArchiveEngine.ZipEncryption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(option.labelRes)) },
                                    onClick = {
                                        encryption = option
                                        encryptionMenu = false
                                    }
                                )
                            }
                        }
                    }
                    Text(
                        stringResource(
                            if (!hasPassword) R.string.zip_encryption_hint
                            else if (encryption == ArchiveEngine.ZipEncryption.ZIP_CRYPTO) {
                                R.string.zip_crypto_warning
                            } else {
                                R.string.zip_encryption_hint
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasPassword &&
                            encryption == ArchiveEngine.ZipEncryption.ZIP_CRYPTO
                        ) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.zip_comment)) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.zip_split_enable),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = splitEnabled,
                            onCheckedChange = { onZipSplitEnabledChange(it) }
                        )
                    }
                    if (splitEnabled) {
                        OutlinedTextField(
                            value = splitMb,
                            onValueChange = { splitMb = it.filter { c -> c.isDigit() }.take(5) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            label = { Text(stringResource(R.string.zip_split_mb)) }
                        )
                    }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showZipNameDialog = false
                    val splitBytes = splitMb.toLongOrNull()
                        ?.takeIf { it >= 1 }
                        ?.times(1024L * 1024L)
                    confirmOrCreateZip(
                        name = name,
                        pwd = pwd,
                        encryption = if (hasPassword) encryption
                        else ArchiveEngine.ZipEncryption.NONE,
                        comment = comment,
                        splitBytes = splitBytes
                    )
                }) { Text(stringResource(R.string.create)) }
            },
            dismissButton = {
                TextButton(onClick = { showZipNameDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (show7zDialog && currentDirUri != null) {
        var name by rememberSaveable { mutableStateOf("archive.7z") }
        var pwd by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { show7zDialog = false },
            title = { Text(stringResource(R.string.create_7z)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.filename)) }
                    )
                    OutlinedTextField(
                        value = pwd,
                        onValueChange = { pwd = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text(stringResource(R.string.password)) }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    show7zDialog = false
                    confirmOrCreate7z(name, pwd.ifBlank { null })
                }) { Text(stringResource(R.string.create)) }
            },
            dismissButton = {
                TextButton(onClick = { show7zDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showNewFolderDialog) {
        var folderName by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text(stringResource(R.string.create_new_folder)) },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.folder_name)) }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (folderName.isNotBlank()) {
                            onCreateFolder(folderName)
                            showNewFolderDialog = false
                        }
                    }
                ) { Text(stringResource(R.string.create)) }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showNewFileDialog) {
        var fileName by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text(stringResource(R.string.create_new_file)) },
            text = {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.file_name)) }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (fileName.isNotBlank()) {
                            onCreateFile(fileName)
                            showNewFileDialog = false
                        }
                    }
                ) { Text(stringResource(R.string.create)) }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showPasteClipboardDialog) {
        var clipboardFileName by rememberSaveable { mutableStateOf("clipboard.txt") }
        AlertDialog(
            onDismissRequest = { showPasteClipboardDialog = false },
            title = { Text(stringResource(R.string.paste_from_clipboard)) },
            text = {
                OutlinedTextField(
                    value = clipboardFileName,
                    onValueChange = { clipboardFileName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.file_name)) }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (clipboardFileName.isNotBlank()) {
                            onPasteClipboard(clipboardFileName)
                            showPasteClipboardDialog = false
                        }
                    }
                ) { Text(stringResource(R.string.paste)) }
            },
            dismissButton = {
                TextButton(onClick = { showPasteClipboardDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showAddBookmarkDialog) {
        AddBookmarkDialog(
            initialName = pendingBookmarkName,
            onDismiss = { showAddBookmarkDialog = false },
            onConfirm = { name ->
                onAddBookmark(name)
                showAddBookmarkDialog = false
            }
        )
    }

    if (showRenameDialog && renameTarget != null) {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(showRenameDialog) {
            if (showRenameDialog) focusRequester.requestFocus()
        }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(stringResource(R.string.rename)) },
            text = {
                OutlinedTextField(
                    value = renameTextFieldValue,
                    onValueChange = { renameTextFieldValue = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.new_name)) },
                    modifier = Modifier.focusRequester(focusRequester)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = renameTarget!!
                    onRenameOne(t, renameTextFieldValue.text, renameOriginalName)
                    showRenameDialog = false
                    selected.clear()
                    selectedFiles.clear()
                }) { Text(stringResource(R.string.apply)) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showOverwriteConfirm) {
        ConfirmationDialog(
            title = stringResource(R.string.overwrite_file),
            message = overwriteMessage,
            onConfirm = {
                showOverwriteConfirm = false
                if (currentDirUri != null) {
                    val sources = selected + selectedFiles.map { Uri.fromFile(it) }
                    pendingZipRequest?.let { req ->
                        onCreateZip(req.copy(overwrite = true))
                        pendingZipRequest = null
                    }
                    pending7zName?.let { n ->
                        onCreate7z(sources, n, pending7zPwd, currentDirUri, true)
                        pending7zName = null
                        pending7zPwd = null
                    }
                    selected.clear(); selectedFiles.clear()
                }
            },
            onDismiss = {
                showOverwriteConfirm = false
                pendingZipRequest = null
                pending7zName = null
                pending7zPwd = null
            }
        )
    }

    if (showStorageInfoDialog) {
        StorageInfoDialog(onDismiss = { showStorageInfoDialog = false })
    }

    if (showPropertiesDialog && propertiesUris.isNotEmpty()) {
        ItemPropertiesDialog(
            uris = propertiesUris,
            knownIsDir = { uri ->
                when (val loc = state.currentLocation) {
                    is BrowseLocation.FileSystem ->
                        state.fileItems.find { Uri.fromFile(it) == uri }?.isDirectory
                    is BrowseLocation.SAF -> {
                        if (state.currentDir?.scheme in listOf("root", "shizuku")) {
                            state.shellItems.find { it.uri == uri }?.isDir
                        } else {
                            state.items.find { it.uri == uri }?.isDirectory
                        }
                    }
                    else -> null
                }
            },
            onDismiss = {
                showPropertiesDialog = false
                propertiesUris = emptyList()
            }
        )
    }
}

@Composable
private fun QuickAccessView(
    items: List<QuickAccessItem>,
    customBookmarks: List<Bookmark>,
    onItemClick: (QuickAccessItem) -> Unit,
    onBookmarkClick: (Bookmark) -> Unit,
    onRemoveBookmark: (Bookmark) -> Unit,
    onRequestPermission: () -> Unit,
    hasPermission: Boolean,
    modifier: Modifier = Modifier,
    onPickFolder: (() -> Unit)? = null
) {
    if (!hasPermission) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.error
                )
                Text(stringResource(R.string.storage_permission_required), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.grant_permission),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onRequestPermission) { Text(stringResource(R.string.grant_permission_action)) }
                onPickFolder?.let { pick -> OutlinedButton(onClick = pick) { Text(stringResource(R.string.pick_folder)) } }
            }
        }
    } else {
        val uniqueItems = remember(items) {
            items.distinctBy { it.file?.absolutePath ?: it.uri?.toString() ?: it.name }
        }
        var isEditMode by remember { mutableStateOf(false) }
        val hasBookmarks = customBookmarks.isNotEmpty()

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 120.dp),
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                uniqueItems,
                key = { item ->
                    item.file?.absolutePath
                        ?: item.uri?.toString()
                        ?: item.name
                }
            ) { item ->
                QuickAccessCard(item = item, onClick = { if (item.enabled) onItemClick(item) })
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.bookmarks),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (hasBookmarks) {
                        val editHint = stringResource(if (isEditMode) R.string.done else R.string.edit)
                        TooltipBox(
                            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                                TooltipAnchorPosition.Above
                            ),
                            tooltip = { PlainTooltip { Text(editHint) } },
                            state = rememberTooltipState(),
                        ) {
                            IconButton(onClick = { isEditMode = !isEditMode }) {
                                Icon(
                                    if (isEditMode) Icons.Default.Check else Icons.Default.Edit,
                                    contentDescription = editHint,
                                )
                            }
                        }
                    }
                }
            }

            items(customBookmarks, key = { "bm_${it.path}_${it.access}" }) { bookmark ->
                BookmarkCard(
                    bookmark = bookmark,
                    isEditMode = isEditMode,
                    onClick = {
                        if (isEditMode) onRemoveBookmark(bookmark) else onBookmarkClick(bookmark)
                    }
                )
            }
        }
    }
}

private data class DeviceStorage(val totalBytes: Long, val freeBytes: Long)

private fun loadDeviceStorage(): DeviceStorage = runCatching {
    val path = Environment.getExternalStorageDirectory().path
    val stat = StatFs(path)
    DeviceStorage(
        totalBytes = stat.totalBytes,
        freeBytes = stat.availableBytes
    )
}.getOrElse { DeviceStorage(0L, 0L) }

@Composable
private fun StorageInfoDialog(onDismiss: () -> Unit) {
    val storage = remember { loadDeviceStorage() }
    val scroll = rememberScrollState()
    val contentFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.storage_info)) },
        text = {
            TvDialogScrollBox(
                scroll = scroll,
                contentFocus = contentFocus,
                confirmFocus = confirmFocus,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StorageInfoCard(
                        modifier = Modifier.weight(1f),
                        label = stringResource(R.string.total_storage),
                        value = formatSize(storage.totalBytes)
                    )
                    StorageInfoCard(
                        modifier = Modifier.weight(1f),
                        label = stringResource(R.string.remaining_storage),
                        value = formatSize(storage.freeBytes)
                    )
                }
                StorageUsageBar(
                    usedBytes = (storage.totalBytes - storage.freeBytes).coerceAtLeast(0L),
                    totalBytes = storage.totalBytes
                )
            }
        },
        confirmButton = {
            DialogCloseButton(onDismiss = onDismiss, contentFocus = contentFocus, confirmFocus = confirmFocus)
        }
    )
}

@Composable
private fun StorageInfoCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(100.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Storage,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StorageUsageBar(usedBytes: Long, totalBytes: Long) {
    val usedRatio = if (totalBytes > 0) (usedBytes.toFloat() / totalBytes) else 0f
    val used = formatSize(usedBytes)
    val total = formatSize(totalBytes)
    Column(modifier = Modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = { usedRatio.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.used_of_total, used, total),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun QuickAccessCard(item: QuickAccessItem, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.enabled) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = getIconForQuickAccess(item.icon),
                contentDescription = item.name,
                modifier = Modifier.size(32.dp),
                tint = if (item.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                item.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (item.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BookmarkCard(
    bookmark: Bookmark,
    isEditMode: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isEditMode) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (isEditMode) Icons.Default.Delete else Icons.Default.Bookmark,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = if (isEditMode) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (isEditMode) stringResource(R.string.tap_to_remove) else bookmark.name,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = if (isEditMode) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

private fun getNameForUri(uri: Uri, location: BrowseLocation?, state: FileBrowserState): String? {
    return when (location) {
        is BrowseLocation.FileSystem -> state.fileItems.find { Uri.fromFile(it) == uri }?.name
        is BrowseLocation.SAF -> {
            if (state.currentDir?.scheme in listOf("root", "shizuku")) {
                state.shellItems.find { it.uri == uri }?.name
            } else {
                state.items.find { it.uri == uri }?.name
            }
        }
        else -> null
    }
}

private fun getIconForQuickAccess(icon: String) = when (icon.lowercase()) {
    "storage" -> Icons.Default.Storage
    "downloads" -> Icons.Default.Download
    "documents" -> Icons.Default.Description
    "pictures" -> Icons.Default.Image
    "music" -> Icons.Default.MusicNote
    "movies" -> Icons.Default.Movie
    "dcim" -> Icons.Default.CameraAlt
    "root" -> Icons.Default.Security
    "shizuku" -> Icons.Default.Settings
    "sd" -> Icons.Filled.SdCard
    "terminal" -> Icons.Default.Settings
    "cloud" -> Icons.Default.Cloud
    else -> Icons.Default.Folder
}

@Composable
internal fun SearchFilterBar(
    query: String,
    onQueryChange: (String) -> Unit,
    matchCount: Int,
    totalCount: Int,
    onClose: () -> Unit,
) {
    val fieldFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        runCatching { fieldFocus.requestFocus() }
        keyboard?.show()
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_filter_hint)) },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(fieldFocus)
                    .focusProperties {
                        right = closeFocus
                        down = closeFocus
                    }
            )
            if (query.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.search_match_count, matchCount, totalCount),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .focusRequester(closeFocus)
                    .focusProperties { left = fieldFocus }
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.cancel),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun NoSearchResultsView(
    pv: PaddingValues,
    onClear: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(pv),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                Icons.Default.SearchOff,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.search_no_matches),
                style = MaterialTheme.typography.titleMedium
            )
            OutlinedButton(onClick = onClear) {
                Text(stringResource(R.string.clear))
            }
        }
    }
}

@Composable
private fun PickFolderBar(
    currentDirUri: Uri?,
    onCancel: () -> Unit,
    onConfirm: (Uri) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.save_into_folder),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                Button(
                    onClick = { currentDirUri?.let(onConfirm) },
                    enabled = currentDirUri != null
                ) { Text(stringResource(R.string.use_this_folder)) }
            }
        }
    }
}

@Composable
private fun CreateDocumentBar(
    pendingCreateName: String,
    onNameChange: (String) -> Unit,
    currentDirUri: Uri?,
    onCancel: () -> Unit,
    onConfirm: (String, Uri) -> Unit,
) {
    val saveFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        // Single-line layout: text field + icon actions on the same row.
        // TV remote: Down from the field jumps straight to Save/Cancel.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = pendingCreateName,
                onValueChange = onNameChange,
                label = { Text(stringResource(R.string.file_name)) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                            if (pendingCreateName.trim().isNotEmpty() && currentDirUri != null) {
                                saveFocus.requestFocus()
                            } else {
                                cancelFocus.requestFocus()
                            }
                            true
                        } else false
                    }
            )
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .focusRequester(cancelFocus)
                    .focusProperties { right = saveFocus }
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.cancel),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            IconButton(
                onClick = {
                    val name = pendingCreateName.trim()
                    if (name.isNotEmpty() && currentDirUri != null) {
                        onConfirm(name, currentDirUri)
                    }
                },
                enabled = pendingCreateName.trim().isNotEmpty() && currentDirUri != null,
                modifier = Modifier
                    .focusRequester(saveFocus)
                    .focusProperties { left = cancelFocus }
            ) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = stringResource(R.string.save_here),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun EmptyFolderView(
    pv: PaddingValues,
    onBack: () -> Unit,
    canUp: Boolean,
    onShowQuickAccess: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().padding(pv).padding(16.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.this_folder_is_empty_or_inaccessible),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onBack, enabled = canUp) { Text(stringResource(R.string.go_up)) }
                Button(onClick = onShowQuickAccess) { Text(stringResource(R.string.open_quick_access)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnimatedListCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val appeared = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared.value = true }

    AnimatedVisibility(
        visible = appeared.value,
        enter = fadeIn(tween(140)) + slideInVertically(initialOffsetY = { it / 8 }, animationSpec = tween(140))
    ) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .cardAsFocusGroup()
                .animateContentSize(animationSpec = tween(180)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) { content() }
    }
}
