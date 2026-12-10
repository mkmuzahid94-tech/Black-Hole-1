package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileCategoryUtils {

    fun classifyMime(mimeType: String?, fileName: String): String {
        val mime = mimeType?.lowercase(Locale.ROOT) ?: ""
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when {
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "bmp") -> "IMAGES"
            mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "avi", "webm", "3gp") -> "VIDEOS"
            mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "flac", "wav", "ogg", "aac", "opus") -> "AUDIO"
            ext == "apk" || mime == "application/vnd.android.package-archive" -> "APPLICATIONS"
            ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz") || mime.contains("zip") || mime.contains("archive") -> "ARCHIVES"
            mime.startsWith("text/") || mime == "application/pdf" ||
                ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json", "xml", "rtf") -> "DOCUMENTS"
            else -> "OTHER"
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIdx = 0
        while (value >= 1024.0 && unitIdx < units.lastIndex) {
            value /= 1024.0
            unitIdx++
        }
        return if (unitIdx == 0) "${bytes} B" else String.format(Locale.US, "%.2f %s", value, units[unitIdx])
    }

    fun formatTimestamp(epochMs: Long): String {
        if (epochMs <= 0L) return "Never"
        val fmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
        return fmt.format(Date(epochMs))
    }

    fun formatMonthYear(epochMs: Long): String {
        val fmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        return fmt.format(Date(epochMs))
    }

    fun formatDuration(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
