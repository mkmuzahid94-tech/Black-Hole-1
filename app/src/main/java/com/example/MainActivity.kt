package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.CloudFileEntity
import com.example.ui.navigation.Routes
import com.example.ui.screens.activity.ActivityCenterScreen
import com.example.ui.screens.auth.*
import com.example.ui.screens.backup.AutoBackupScreen
import com.example.ui.screens.favorites.FavoritesScreen
import com.example.ui.screens.favorites.SearchScreen
import com.example.ui.screens.files.FileManagerScreen
import com.example.ui.screens.folders.CloudFolderExplorerScreen
import com.example.ui.screens.folders.CreateFolderDialog
import com.example.ui.screens.folders.FolderDetailsScreen
import com.example.ui.screens.gallery.AlbumsScreen
import com.example.ui.screens.gallery.GalleryScreen
import com.example.ui.screens.gallery.PeopleFaceGroupingScreen
import com.example.ui.screens.home.HomeDashboardScreen
import com.example.ui.screens.onboarding.PermissionsScreen
import com.example.ui.screens.onboarding.SplashScreen
import com.example.ui.screens.onboarding.WelcomeScreen
import com.example.ui.screens.settings.AboutScreen
import com.example.ui.screens.settings.AccountDetailsScreen
import com.example.ui.screens.settings.NotificationsScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.sync.PcSyncScreen
import com.example.ui.screens.sync.ShareManagementScreen
import com.example.ui.screens.telegram.TelegramExplorerScreen
import com.example.ui.screens.upload.UploadCenterScreen
import com.example.ui.screens.upload.UploadQueueScreen
import com.example.ui.screens.vault.PrivateVaultScreen
import com.example.ui.screens.vault.VaultAuthenticationScreen
import com.example.ui.screens.viewers.FilePreviewScreen
import com.example.ui.screens.viewers.MusicPlayerScreen
import com.example.ui.screens.viewers.PdfReaderScreen
import com.example.ui.screens.viewers.PhotoViewerScreen
import com.example.ui.screens.viewers.VideoPlayerScreen
import com.example.ui.theme.LocalBlackHoleColors
import com.example.ui.theme.LocalStrings
import com.example.ui.theme.MyBlackHoleTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.util.FileCategoryUtils
import java.io.File

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val prefs by vm.preferences.collectAsStateWithLifecycle()

            MyBlackHoleTheme(
                themeMode = prefs.themeMode,
                accentOption = prefs.accentOption,
                animationsEnabled = prefs.animationsEnabled,
                languageCode = prefs.languageCode
            ) {
                MyBlackHoleRoot(vm)
            }
        }
    }
}

private data class BottomTabItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun MyBlackHoleRoot(vm: MainViewModel) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val strings = LocalStrings.current
    val ext = LocalBlackHoleColors.current

    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val folders by vm.allFolders.collectAsStateWithLifecycle()
    val allFiles by vm.allFiles.collectAsStateWithLifecycle()
    val recentFiles by vm.recentFiles.collectAsStateWithLifecycle()
    val galleryMedia by vm.galleryMedia.collectAsStateWithLifecycle()
    val audioFiles by vm.audioFiles.collectAsStateWithLifecycle()
    val favoriteFiles by vm.favoriteFiles.collectAsStateWithLifecycle()
    val favoriteFolders by vm.favoriteFolders.collectAsStateWithLifecycle()
    val fileMetadata by vm.fileMetadata.collectAsStateWithLifecycle()
    val channels by vm.telegramChannels.collectAsStateWithLifecycle()
    val uploadTasks by vm.uploadTasks.collectAsStateWithLifecycle()
    val downloadTasks by vm.downloadTasks.collectAsStateWithLifecycle()
    val backupTasks by vm.backupTasks.collectAsStateWithLifecycle()
    val activityLogs by vm.activityLogs.collectAsStateWithLifecycle()
    val pairedDevices by vm.pairedDevices.collectAsStateWithLifecycle()
    val shareRecords by vm.shareRecords.collectAsStateWithLifecycle()
    val vaultItems by vm.vaultItems.collectAsStateWithLifecycle()

    val totalFileCount by vm.totalFileCount.collectAsStateWithLifecycle()
    val totalIndexedBytes by vm.totalIndexedBytes.collectAsStateWithLifecycle()
    val pendingUploadCount by vm.pendingUploadCount.collectAsStateWithLifecycle()
    val completedBackupCount by vm.completedBackupCount.collectAsStateWithLifecycle()
    val failedBackupCount by vm.failedBackupCount.collectAsStateWithLifecycle()
    val pendingBackupCount by vm.pendingBackupCount.collectAsStateWithLifecycle()
    val vaultTotalBytes by vm.vaultTotalBytes.collectAsStateWithLifecycle()
    val localCacheBytes by vm.localCacheBytes.collectAsStateWithLifecycle()
    val isOnline by vm.isOnline.collectAsStateWithLifecycle()

    val authUi by vm.authUi.collectAsStateWithLifecycle()
    val storageSetupUi by vm.storageSetupUi.collectAsStateWithLifecycle()
    val vaultUi by vm.vaultUi.collectAsStateWithLifecycle()
    val isAppLocked by vm.isAppLocked.collectAsStateWithLifecycle()
    val isSyncingTelegram by vm.isSyncingTelegram.collectAsStateWithLifecycle()
    val selectedExplorerChannelId by vm.selectedExplorerChannelId.collectAsStateWithLifecycle()
    val selectedChannelMessages by vm.selectedChannelMessages.collectAsStateWithLifecycle()
    val actionMessage by vm.actionMessage.collectAsStateWithLifecycle()
    val isCreatingExternalShare by vm.isCreatingExternalShare.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                vm.onAppBackgrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var showHomeCreateFolder by remember { mutableStateOf(false) }

    LaunchedEffect(actionMessage) {
        actionMessage?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearActionMessage()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showMainNav = currentRoute in Routes.mainTabs

    val tabs = remember(strings) {
        listOf(
            BottomTabItem(Routes.HOME, strings.navHome, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
            BottomTabItem(Routes.GALLERY, strings.navGallery, Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary, "nav_gallery"),
            BottomTabItem(Routes.FILES, strings.navFiles, Icons.Filled.Folder, Icons.Outlined.Folder, "nav_files"),
            BottomTabItem(Routes.ACTIVITY, strings.navActivity, Icons.Filled.History, Icons.Outlined.History, "nav_activity")
        )
    }

    fun openFileSmart(file: CloudFileEntity) {
        vm.markFileAccessed(file.id)
        when {
            file.category == "IMAGES" -> navController.navigate(Routes.photoViewer(file.id))
            file.category == "VIDEOS" -> navController.navigate(Routes.videoPlayer(file.id))
            file.category == "AUDIO" -> navController.navigate(Routes.musicPlayer(file.id))
            file.mimeType == "application/pdf" || file.name.endsWith(".pdf", true) ->
                navController.navigate(Routes.pdfReader(file.id))
            else -> navController.navigate(Routes.filePreview(file.id))
        }
    }

    fun shareFileSmart(file: CloudFileEntity) {
        val cached = file.localCachePath?.let { File(it) }?.takeIf { it.exists() }
        val intent = Intent(Intent.ACTION_SEND).apply {
            if (cached != null) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cached)
                type = file.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "${file.name} (${FileCategoryUtils.formatBytes(file.sizeBytes)})")
            }
        }
        context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
        vm.recordShare(file, "ANDROID_SHEET")
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 840.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (showMainNav && useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    Spacer(Modifier.height(16.dp))
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (showMainNav && !useNavRail) {
                        NavigationBar(
                            containerColor = ext.deepGraphite,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(Routes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = Routes.SPLASH,
                    enterTransition = { fadeIn() },
                    exitTransition = { fadeOut() },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    composable(Routes.SPLASH) {
                        SplashScreen {
                            val target = if (prefs.onboardingComplete) Routes.HOME else Routes.WELCOME
                            navController.navigate(target) {
                                popUpTo(Routes.SPLASH) { inclusive = true }
                            }
                        }
                    }

                    composable(Routes.WELCOME) {
                        WelcomeScreen(onGetStarted = { navController.navigate(Routes.PERMISSIONS) })
                    }

                    composable(Routes.PERMISSIONS) {
                        PermissionsScreen(
                            onContinue = { navController.navigate(Routes.TELEGRAM_CONNECT) },
                            onSkip = { navController.navigate(Routes.TELEGRAM_CONNECT) }
                        )
                    }

                    composable(Routes.TELEGRAM_CONNECT) {
                        TelegramConnectionScreen(
                            isApiConfigured = vm.isTelegramApiConfigured(),
                            onContinueToPhone = { navController.navigate(Routes.PHONE_NUMBER) },
                            onSkipToApp = {
                                vm.completeOnboarding()
                                navController.navigate(Routes.HOME) {
                                    popUpTo(Routes.WELCOME) { inclusive = true }
                                }
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.PHONE_NUMBER) {
                        PhoneNumberScreen(
                            authState = authUi,
                            isApiConfigured = vm.isTelegramApiConfigured(),
                            onUpdatePhone = vm::updatePhone,
                            onRequestCode = {
                                vm.requestVerificationCode { navController.navigate(Routes.VERIFICATION) }
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.VERIFICATION) {
                        VerificationScreen(
                            authState = authUi,
                            onUpdateCode = vm::updateVerificationCode,
                            onVerifyCode = {
                                vm.submitVerificationCode(
                                    onAuthenticated = { navController.navigate(Routes.STORAGE_SETUP) },
                                    onTwoStepRequired = { navController.navigate(Routes.TWO_STEP_VERIFICATION) }
                                )
                            },
                            onResendCode = { vm.requestVerificationCode {} },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.TWO_STEP_VERIFICATION) {
                        TwoStepVerificationScreen(
                            authState = authUi,
                            onUpdatePassword = vm::updateTwoStepPassword,
                            onSubmitPassword = {
                                vm.submitTwoStepPassword { navController.navigate(Routes.STORAGE_SETUP) }
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.STORAGE_SETUP) {
                        StorageSetupScreen(
                            setupState = storageSetupUi,
                            onUpdateSetup = vm::updateStorageSetup,
                            onProvisionStorage = {
                                vm.runStorageSetup { navController.navigate(Routes.SETUP_COMPLETE) }
                            },
                            onSkip = { navController.navigate(Routes.SETUP_COMPLETE) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.SETUP_COMPLETE) {
                        SetupCompleteScreen(
                            onExplore = {
                                vm.completeOnboarding()
                                navController.navigate(Routes.HOME) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        )
                    }

                    // 4 Main Tabs
                    composable(Routes.HOME) {
                        HomeDashboardScreen(
                            account = account,
                            preferences = prefs,
                            totalFiles = totalFileCount,
                            totalIndexedBytes = totalIndexedBytes,
                            localCacheBytes = localCacheBytes,
                            pendingUploads = pendingUploadCount,
                            isOnline = isOnline,
                            folders = folders,
                            recentFiles = recentFiles,
                            activityLogs = activityLogs,
                            onOpenSearch = { navController.navigate(Routes.SEARCH) },
                            onOpenAccount = { navController.navigate(Routes.ACCOUNT_DETAILS) },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                            onOpenAbout = { navController.navigate(Routes.ABOUT) },
                            onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                            onOpenFavorites = { navController.navigate(Routes.FAVORITES) },
                            onOpenVault = {
                                navController.navigate(if (vaultUi.isUnlocked) Routes.PRIVATE_VAULT else Routes.VAULT_AUTH)
                            },
                            onOpenTelegramExplorer = { navController.navigate(Routes.TELEGRAM_EXPLORER) },
                            onOpenShareManagement = { navController.navigate(Routes.SHARE_MANAGEMENT) },
                            onOpenPcSync = { navController.navigate(Routes.PC_SYNC) },
                            onOpenUploadCenter = { navController.navigate(Routes.UPLOAD_CENTER) },
                            onOpenUploadPhotos = { navController.navigate(Routes.UPLOAD_CENTER) },
                            onCreateFolder = { showHomeCreateFolder = true },
                            onImportDocs = { navController.navigate(Routes.UPLOAD_CENTER) },
                            onOpenBackupSettings = { navController.navigate(Routes.AUTO_BACKUP) },
                            onOpenAllFolders = { navController.navigate(Routes.FOLDERS) },
                            onOpenFolder = { id -> navController.navigate(Routes.folderDetails(id)) },
                            onOpenFile = ::openFileSmart,
                            onConnectTelegram = { navController.navigate(Routes.TELEGRAM_CONNECT) }
                        )
                    }

                    composable(Routes.GALLERY) {
                        GalleryScreen(
                            mediaFiles = galleryMedia,
                            folders = folders,
                            metadataList = fileMetadata,
                            faceGroupingEnabled = prefs.faceGroupingEnabled,
                            onToggleFaceGrouping = vm::setFaceGroupingEnabled,
                            onScanFaces = vm::scanFacesOnDevice,
                            onOpenPhoto = { id -> navController.navigate(Routes.photoViewer(id)) },
                            onOpenVideo = { id -> navController.navigate(Routes.videoPlayer(id)) },
                            onOpenFolder = { id -> navController.navigate(Routes.folderDetails(id)) },
                            onOpenUploadPhotos = { navController.navigate(Routes.UPLOAD_CENTER) },
                            onToggleFavorite = vm::toggleFavoriteFile,
                            onDownloadFile = vm::downloadFile,
                            onShareFile = ::shareFileSmart,
                            onMoveFiles = vm::moveFiles,
                            onDeleteFiles = vm::deleteFiles
                        )
                    }

                    composable(Routes.FILES) {
                        FileManagerScreen(
                            files = allFiles,
                            folders = folders,
                            onOpenFile = ::openFileSmart,
                            onOpenUploadCenter = { navController.navigate(Routes.UPLOAD_CENTER) },
                            onRenameFile = vm::renameFile,
                            onMoveFiles = vm::moveFiles,
                            onCopyFiles = vm::copyFiles,
                            onDownloadFile = vm::downloadFile,
                            onShareFile = ::shareFileSmart,
                            onDeleteFiles = vm::deleteFiles,
                            onToggleFavorite = vm::toggleFavoriteFile
                        )
                    }

                    composable(Routes.ACTIVITY) {
                        ActivityCenterScreen(
                            uploadTasks = uploadTasks,
                            downloadTasks = downloadTasks,
                            backupTasks = backupTasks,
                            activityLogs = activityLogs,
                            onPauseUpload = vm::pauseUpload,
                            onRetryUpload = vm::resumeOrRetryUpload,
                            onCancelUpload = vm::cancelUpload,
                            onClearLogs = vm::clearActivityLogs
                        )
                    }

                    // Folder Explorer & Details
                    composable(Routes.FOLDERS) {
                        CloudFolderExplorerScreen(
                            folders = folders,
                            onBack = { navController.popBackStack() },
                            onOpenFolder = { id -> navController.navigate(Routes.folderDetails(id)) },
                            onCreateFolder = vm::createFolder,
                            onRenameFolder = vm::renameFolder,
                            onUpdateFolderColor = vm::updateFolderColor,
                            onTogglePin = vm::togglePinFolder,
                            onToggleFavorite = vm::toggleFavoriteFolder,
                            onDeleteFolder = vm::deleteFolder,
                            onExportManifest = { vm.repository.exportCloudManifestJson() }
                        )
                    }

                    composable(
                        route = Routes.FOLDER_DETAILS,
                        arguments = listOf(navArgument("folderId") { type = NavType.LongType })
                    ) { entry ->
                        val folderId = entry.arguments?.getLong("folderId") ?: 0L
                        val folder = folders.firstOrNull { it.id == folderId }
                        val childFolders = folders.filter { it.parentFolderId == folderId }
                        val folderFiles = allFiles.filter { it.folderId == folderId }
                        FolderDetailsScreen(
                            folder = folder,
                            childFolders = childFolders,
                            files = folderFiles,
                            allFolders = folders,
                            onBack = { navController.popBackStack() },
                            onOpenFolder = { id -> navController.navigate(Routes.folderDetails(id)) },
                            onOpenFile = ::openFileSmart,
                            onCreateSubfolder = vm::createFolder,
                            onUploadToFolder = { navController.navigate(Routes.UPLOAD_CENTER) },
                            onMoveFiles = vm::moveFiles,
                            onCopyFiles = vm::copyFiles,
                            onDeleteFiles = vm::deleteFiles
                        )
                    }

                    // Upload Center & Queue
                    composable(Routes.UPLOAD_CENTER) {
                        UploadCenterScreen(
                            account = account,
                            folders = folders,
                            uploadTasks = uploadTasks,
                            isOnline = isOnline,
                            wifiOnlyDefault = prefs.wifiOnlyUpload,
                            onEnqueueUploads = vm::enqueueUploads,
                            onOpenQueue = { navController.navigate(Routes.UPLOAD_QUEUE) },
                            onConnectTelegram = { navController.navigate(Routes.TELEGRAM_CONNECT) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.UPLOAD_QUEUE) {
                        UploadQueueScreen(
                            uploadTasks = uploadTasks,
                            onPause = vm::pauseUpload,
                            onResumeOrRetry = vm::resumeOrRetryUpload,
                            onCancel = vm::cancelUpload,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    // Dedicated Albums & People routes
                    composable(Routes.ALBUMS) {
                        AlbumsScreen(
                            folders = folders,
                            mediaFiles = galleryMedia,
                            onOpenFolder = { id -> navController.navigate(Routes.folderDetails(id)) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.PEOPLE) {
                        PeopleFaceGroupingScreen(
                            enabled = prefs.faceGroupingEnabled,
                            onToggle = vm::setFaceGroupingEnabled,
                            onScan = vm::scanFacesOnDevice,
                            metadataList = fileMetadata,
                            mediaFiles = galleryMedia,
                            onOpenPhoto = { id -> navController.navigate(Routes.photoViewer(id)) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    // Viewers & Players
                    composable(
                        route = Routes.PHOTO_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.LongType })
                    ) { entry ->
                        val fileId = entry.arguments?.getLong("fileId") ?: 0L
                        val file = allFiles.firstOrNull { it.id == fileId }
                        PhotoViewerScreen(
                            file = file,
                            onBack = { navController.popBackStack() },
                            onToggleFavorite = vm::toggleFavoriteFile,
                            onDownload = vm::downloadFile,
                            onShare = ::shareFileSmart
                        )
                    }

                    composable(
                        route = Routes.VIDEO_PLAYER,
                        arguments = listOf(navArgument("fileId") { type = NavType.LongType })
                    ) { entry ->
                        val fileId = entry.arguments?.getLong("fileId") ?: 0L
                        val file = allFiles.firstOrNull { it.id == fileId }
                        VideoPlayerScreen(
                            file = file,
                            onBack = { navController.popBackStack() },
                            onDownload = vm::downloadFile
                        )
                    }

                    composable(
                        route = Routes.FILE_PREVIEW,
                        arguments = listOf(navArgument("fileId") { type = NavType.LongType })
                    ) { entry ->
                        val fileId = entry.arguments?.getLong("fileId") ?: 0L
                        val file = allFiles.firstOrNull { it.id == fileId }
                        FilePreviewScreen(
                            file = file,
                            onBack = { navController.popBackStack() },
                            onOpenPdfReader = { id -> navController.navigate(Routes.pdfReader(id)) },
                            onOpenMusicPlayer = { id -> navController.navigate(Routes.musicPlayer(id)) },
                            onOpenPhotoViewer = { id -> navController.navigate(Routes.photoViewer(id)) },
                            onOpenVideoPlayer = { id -> navController.navigate(Routes.videoPlayer(id)) },
                            onDownload = vm::downloadFile,
                            onShare = ::shareFileSmart,
                            onToggleFavorite = vm::toggleFavoriteFile
                        )
                    }

                    composable(
                        route = Routes.PDF_READER,
                        arguments = listOf(navArgument("fileId") { type = NavType.LongType })
                    ) { entry ->
                        val fileId = entry.arguments?.getLong("fileId") ?: 0L
                        val file = allFiles.firstOrNull { it.id == fileId }
                        PdfReaderScreen(
                            file = file,
                            onBack = { navController.popBackStack() },
                            onDownload = vm::downloadFile
                        )
                    }

                    composable(
                        route = Routes.MUSIC_PLAYER,
                        arguments = listOf(navArgument("fileId") { type = NavType.LongType })
                    ) { entry ->
                        val fileId = entry.arguments?.getLong("fileId") ?: 0L
                        MusicPlayerScreen(
                            initialFileId = fileId,
                            audioFiles = audioFiles,
                            onBack = { navController.popBackStack() },
                            onDownloadFile = vm::downloadFile
                        )
                    }

                    // Favorites & Global Search
                    composable(Routes.FAVORITES) {
                        FavoritesScreen(
                            favoriteFiles = favoriteFiles,
                            favoriteFolders = favoriteFolders,
                            onBack = { navController.popBackStack() },
                            onOpenFile = ::openFileSmart,
                            onOpenFolder = { id -> navController.navigate(Routes.folderDetails(id)) },
                            onToggleFavoriteFile = vm::toggleFavoriteFile,
                            onToggleFavoriteFolder = vm::toggleFavoriteFolder,
                            onDownloadFile = vm::downloadFile
                        )
                    }

                    composable(Routes.SEARCH) {
                        SearchScreen(
                            allFiles = allFiles,
                            allFolders = folders,
                            onBack = { navController.popBackStack() },
                            onOpenFile = ::openFileSmart,
                            onOpenFolder = { id -> navController.navigate(Routes.folderDetails(id)) }
                        )
                    }

                    // Auto Backup, PC Sync, Share Management
                    composable(Routes.AUTO_BACKUP) {
                        AutoBackupScreen(
                            preferences = prefs,
                            folders = folders,
                            completedCount = completedBackupCount,
                            failedCount = failedBackupCount,
                            pendingCount = pendingBackupCount,
                            onUpdateConfig = vm::updateAutoBackupConfig,
                            onUpdateTypes = vm::updateBackupFileTypes,
                            onSetDestinationFolder = vm::setBackupDestinationFolder,
                            onAddSourceFolder = vm::addBackupSourceFolder,
                            onRemoveSourceFolder = vm::removeBackupSourceFolder,
                            onRunNow = vm::triggerManualBackup,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.PC_SYNC) {
                        PcSyncScreen(
                            pairedDevices = pairedDevices,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.SHARE_MANAGEMENT) {
                        ShareManagementScreen(
                            files = allFiles,
                            shareRecords = shareRecords,
                            isShareBackendConfigured = vm.isShareBackendConfigured(),
                            isCreatingExternalShare = isCreatingExternalShare,
                            onRecordShare = vm::recordShare,
                            onCreateExternalShare = vm::createExternalShareLink,
                            onRevokeShare = vm::revokeShare,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    // Private Vault & Auth
                    composable(Routes.VAULT_AUTH) {
                        VaultAuthenticationScreen(
                            vaultUi = vaultUi,
                            biometricEnabled = prefs.biometricEnabled,
                            onSetupPin = vm::setupVaultPin,
                            onUnlockWithPin = vm::unlockVaultWithPin,
                            onUnlockWithBiometric = vm::unlockVaultWithBiometric,
                            onRecoverPin = vm::recoverVaultPin,
                            onSuccessNavigate = {
                                navController.navigate(Routes.PRIVATE_VAULT) {
                                    popUpTo(Routes.VAULT_AUTH) { inclusive = true }
                                }
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.PRIVATE_VAULT) {
                        BackHandler {
                            vm.lockVault()
                            navController.popBackStack()
                        }
                        PrivateVaultScreen(
                            vaultItems = vaultItems,
                            vaultTotalBytes = vaultTotalBytes,
                            onImportUris = vm::importToVault,
                            onOpenVaultItem = vm::openVaultItemPreview,
                            onExportVaultItem = vm::exportVaultItem,
                            onDeleteVaultItem = vm::deleteVaultItem,
                            onChangePin = vm::changeVaultPin,
                            onLockVault = {
                                vm.lockVault()
                                navController.popBackStack()
                            }
                        )
                    }

                    // Telegram Explorer
                    composable(Routes.TELEGRAM_EXPLORER) {
                        TelegramExplorerScreen(
                            account = account,
                            channels = channels,
                            isSyncing = isSyncingTelegram,
                            selectedChannelId = selectedExplorerChannelId,
                            selectedChannelMessages = selectedChannelMessages,
                            onConnectTelegram = { navController.navigate(Routes.TELEGRAM_CONNECT) },
                            onSetupStorageChannel = { navController.navigate(Routes.STORAGE_SETUP) },
                            onSyncDialogs = vm::syncTelegramDialogs,
                            onSyncIndex = vm::syncMetadataToIndexChannel,
                            onRestoreIndex = vm::restoreFromIndexChannel,
                            onInspectChannel = vm::inspectExplorerChannel,
                            onVerifyChannel = vm::verifyExplorerChannel,
                            onDismissChannelMessages = vm::closeExplorerChannelMessages,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    // Settings, Account, About, Notifications
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            account = account,
                            preferences = prefs,
                            localCacheBytes = localCacheBytes,
                            onSetThemeMode = vm::setThemeMode,
                            onSetAccent = vm::setAccentOption,
                            onSetAnimations = vm::setAnimationsEnabled,
                            onSetLanguage = vm::setLanguageCode,
                            onClearCache = vm::clearLocalCache,
                            onSetAppLock = vm::setAppLockEnabled,
                            onSetBiometric = vm::setBiometricEnabled,
                            onSetFaceGrouping = vm::setFaceGroupingEnabled,
                            onSetWifiOnlyUpload = vm::setWifiOnlyUpload,
                            onSetUploadConcurrency = vm::setUploadConcurrency,
                            onOpenAccount = { navController.navigate(Routes.ACCOUNT_DETAILS) },
                            onOpenAutoBackup = { navController.navigate(Routes.AUTO_BACKUP) },
                            onOpenVault = {
                                navController.navigate(if (vaultUi.isUnlocked) Routes.PRIVATE_VAULT else Routes.VAULT_AUTH)
                            },
                            onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                            onOpenAbout = { navController.navigate(Routes.ABOUT) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.ACCOUNT_DETAILS) {
                        AccountDetailsScreen(
                            account = account,
                            onConnectTelegram = { navController.navigate(Routes.TELEGRAM_CONNECT) },
                            onDisconnectTelegram = vm::disconnectTelegram,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.ABOUT) {
                        AboutScreen(onBack = { navController.popBackStack() })
                    }

                    composable(Routes.NOTIFICATIONS) {
                        NotificationsScreen(
                            preferences = prefs,
                            onUpdateNotifications = vm::setNotificationPrefs,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    if (showHomeCreateFolder) {
        CreateFolderDialog(
            onDismiss = { showHomeCreateFolder = false },
            onConfirm = { name, color ->
                vm.createFolder(name, null, color)
                showHomeCreateFolder = false
            }
        )
    }

    if (isAppLocked) {
        var appLockError by remember { mutableStateOf<String?>(null) }
        BackHandler(enabled = true) { }
        VaultAuthenticationScreen(
            vaultUi = vaultUi.copy(isUnlocked = false, errorMessage = appLockError),
            biometricEnabled = prefs.biometricEnabled,
            onSetupPin = vm::setupVaultPin,
            onUnlockWithPin = { pin ->
                val ok = vm.unlockAppWithPin(pin)
                appLockError = if (ok) null else "Incorrect PIN."
                ok
            },
            onUnlockWithBiometric = {
                appLockError = null
                vm.unlockAppWithBiometric()
            },
            onRecoverPin = { code, newPin ->
                val ok = vm.recoverVaultPin(code, newPin)
                if (ok) {
                    appLockError = null
                    vm.unlockAppWithBiometric()
                } else {
                    appLockError = "Invalid recovery code."
                }
                ok
            },
            onSuccessNavigate = {},
            onBack = {}
        )
    }
}
