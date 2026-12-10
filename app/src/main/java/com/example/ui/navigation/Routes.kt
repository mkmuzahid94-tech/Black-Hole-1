package com.example.ui.navigation

object Routes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val PERMISSIONS = "permissions"
    const val TELEGRAM_CONNECT = "telegram_connect"
    const val PHONE_NUMBER = "phone_number"
    const val VERIFICATION = "verification"
    const val TWO_STEP_VERIFICATION = "two_step_verification"
    const val STORAGE_SETUP = "storage_setup"
    const val SETUP_COMPLETE = "setup_complete"

    // 4 Main Bottom Navigation Tabs
    const val HOME = "home"
    const val GALLERY = "gallery"
    const val FILES = "files"
    const val ACTIVITY = "activity"

    // Secondary & Feature Destinations
    const val FOLDERS = "folders"
    const val FOLDER_DETAILS = "folder_details/{folderId}"
    fun folderDetails(folderId: Long) = "folder_details/$folderId"

    const val UPLOAD_CENTER = "upload_center"
    const val UPLOAD_QUEUE = "upload_queue"
    const val ALBUMS = "albums"
    const val PEOPLE = "people"

    const val PHOTO_VIEWER = "photo_viewer/{fileId}"
    fun photoViewer(fileId: Long) = "photo_viewer/$fileId"

    const val VIDEO_PLAYER = "video_player/{fileId}"
    fun videoPlayer(fileId: Long) = "video_player/$fileId"

    const val FILE_PREVIEW = "file_preview/{fileId}"
    fun filePreview(fileId: Long) = "file_preview/$fileId"

    const val PDF_READER = "pdf_reader/{fileId}"
    fun pdfReader(fileId: Long) = "pdf_reader/$fileId"

    const val MUSIC_PLAYER = "music_player/{fileId}"
    fun musicPlayer(fileId: Long) = "music_player/$fileId"

    const val FAVORITES = "favorites"
    const val SEARCH = "search"
    const val AUTO_BACKUP = "auto_backup"
    const val PC_SYNC = "pc_sync"
    const val SHARE_MANAGEMENT = "share_management"
    const val VAULT_AUTH = "vault_auth"
    const val PRIVATE_VAULT = "private_vault"
    const val TELEGRAM_EXPLORER = "telegram_explorer"
    const val ACCOUNT_DETAILS = "account_details"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val NOTIFICATIONS = "notifications"

    val mainTabs = setOf(HOME, GALLERY, FILES, ACTIVITY)
}
