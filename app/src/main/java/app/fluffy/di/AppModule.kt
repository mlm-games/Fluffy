package app.fluffy.di

import androidx.work.WorkManager
import app.fluffy.archive.ArchiveEngine
import app.fluffy.archive.DefaultArchiveEngine
import app.fluffy.cache.CacheManager
import app.fluffy.data.repository.BookmarksRepository
import app.fluffy.data.repository.SettingsRepository
import app.fluffy.data.repository.TaskQueueRepository
import app.fluffy.data.repository.fluffyStringResourceProvider
import app.fluffy.io.FileSystemAccess
import app.fluffy.io.SafIo
import app.fluffy.io.ShellIo
import app.fluffy.operations.ArchiveJobManager
import app.fluffy.platform.StorageAccessPolicy
import app.fluffy.shell.RemountApprover
import app.fluffy.shell.RootAccess
import app.fluffy.shell.RootBackend
import app.fluffy.shell.ShizukuAccess
import app.fluffy.shell.ShizukuBackend
import app.fluffy.search.FileSearchEngine
import app.fluffy.ui.components.snackbar.SnackbarManager
import app.fluffy.remote.RemoteConnectionRepository
import app.fluffy.remote.RemoteManager
import app.fluffy.util.TrashManager
import app.fluffy.viewmodel.ConnectionsViewModel
import app.fluffy.viewmodel.DuplicatesViewModel
import app.fluffy.viewmodel.FileBrowserViewModel
import app.fluffy.viewmodel.SearchViewModel
import app.fluffy.viewmodel.SettingsViewModel
import app.fluffy.viewmodel.TasksViewModel
import io.github.mlmgames.settings.core.resources.StringResourceProvider
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    single<StringResourceProvider> { fluffyStringResourceProvider(androidContext()) }

    single { StorageAccessPolicy(androidContext()) }

    single { SettingsRepository(androidContext()) }
    single { BookmarksRepository(androidContext()) }
    single { TaskQueueRepository(androidContext()) }

    single { RootAccess() }
    single { ShizukuAccess() }
    single { RemountApprover(get<SettingsRepository>()) }
    single { RootBackend(get<RootAccess>(), get<RemountApprover>()) }
    single { ShizukuBackend(get<ShizukuAccess>()) }
    single { ShellIo(get<RootBackend>(), get<ShizukuBackend>()) }

    single { FileSystemAccess(androidContext(), get()) }
    single { RemoteConnectionRepository(androidContext()) }
    single { RemoteManager(get(), androidContext().filesDir) }
    single { SafIo(androidContext(), get(), get(), get(), get()) }

    single<ArchiveEngine> { DefaultArchiveEngine(androidContext(), get()) }

    single { WorkManager.getInstance(androidContext()) }
    single { ArchiveJobManager(get()) }

    single { SnackbarManager() }

    single { FileSearchEngine(get()) }
    single { TrashManager { get<FileSystemAccess>().getAllStorageRoots() } }
    single { CacheManager(androidContext()) }

    viewModel { FileBrowserViewModel(androidContext(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { SearchViewModel(get(), get()) }
    viewModel { DuplicatesViewModel(get()) }
    viewModel { ConnectionsViewModel(get(), get()) }
    viewModel { TasksViewModel(get(), get(), get()) }
    viewModel { SettingsViewModel(get(), get()) }
}
