package com.example.data.share

import com.example.data.local.CloudFileEntity
import com.example.telegram.TelegramConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class ExternalShareResult(
    val shareId: String,
    val shareUrl: String,
    val expiresAt: Long?,
    val hasPassword: Boolean
)

/**
 * Optional HTTP client for future external downloadable share-link backend integration.
 * Remains completely inactive when SHARE_BACKEND_BASE_URL is empty or unset.
 * Never fabricates URLs and never transmits Telegram API credentials or MTProto session keys.
 */
class ExternalShareBackendClient(
    private val baseUrlProvider: () -> String? = { TelegramConfig.shareBackendBaseUrl },
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun isConfigured(): Boolean = TelegramConfig.normalizeShareBackendUrl(baseUrlProvider()) != null

    suspend fun createShareLink(
        file: CloudFileEntity,
        expiresInHours: Int,
        password: String?
    ): Result<ExternalShareResult> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = TelegramConfig.normalizeShareBackendUrl(baseUrlProvider())
                ?: throw IllegalStateException(
                    "External share links are disabled because SHARE_BACKEND_BASE_URL is not configured."
                )

            val cleanPassword = password?.trim()?.takeIf { it.isNotEmpty() }
            val payload = JSONObject()
                .put("fileName", file.name)
                .put("mimeType", file.mimeType)
                .put("sizeBytes", file.sizeBytes)
                .put("telegramChannelId", file.telegramChannelId)
                .put("telegramMessageId", file.telegramMessageId)
                .put("telegramDocumentId", file.telegramDocumentId)
                .put("dcId", file.dcId)
                .put("expiresInHours", expiresInHours.coerceAtLeast(1))
            if (cleanPassword != null) {
                payload.put("password", cleanPassword)
            }

            val request = Request.Builder()
                .url("$baseUrl/api/shares")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Share backend returned HTTP ${response.code}.")
                }
                val json = JSONObject(rawBody)
                val shareUrl = json.optString("shareUrl").ifBlank { json.optString("url") }.trim()
                val shareId = json.optString("shareId").ifBlank { json.optString("id") }.trim()
                if (!shareUrl.startsWith("https://", ignoreCase = true) &&
                    !shareUrl.startsWith("http://", ignoreCase = true)
                ) {
                    throw IllegalStateException("Share backend response did not include a valid share URL.")
                }
                val expiresAt = if (json.has("expiresAt") && !json.isNull("expiresAt")) {
                    json.optLong("expiresAt").takeIf { it > 0L }
                } else {
                    System.currentTimeMillis() + expiresInHours.coerceAtLeast(1) * 3_600_000L
                }
                ExternalShareResult(
                    shareId = shareId.ifBlank { shareUrl.substringAfterLast('/') },
                    shareUrl = shareUrl,
                    expiresAt = expiresAt,
                    hasPassword = cleanPassword != null
                )
            }
        }
    }

    suspend fun revokeShareLink(externalShareId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = TelegramConfig.normalizeShareBackendUrl(baseUrlProvider())
                ?: throw IllegalStateException(
                    "External share links are disabled because SHARE_BACKEND_BASE_URL is not configured."
                )
            val encodedId = URLEncoder.encode(externalShareId, "UTF-8")
            val request = Request.Builder()
                .url("$baseUrl/api/shares/$encodedId/revoke")
                .post("{}".toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Failed to revoke share link (HTTP ${response.code}).")
                }
            }
        }
    }
}
