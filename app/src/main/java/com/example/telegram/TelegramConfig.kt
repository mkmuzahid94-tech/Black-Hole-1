package com.example.telegram

import com.example.BuildConfig
import java.net.URI

object TelegramConfig {

    private val HEX_32_REGEX = Regex("^[0-9a-fA-F]{32}$")

    fun parseApiId(raw: String?): Int? = raw
        ?.trim()
        ?.takeIf { it.isNotEmpty() && !it.equals("CONFIGURE_IN_SECRETS", ignoreCase = true) }
        ?.toIntOrNull()
        ?.takeIf { it > 0 }

    fun parseApiHash(raw: String?): String? = raw
        ?.trim()
        ?.takeIf { HEX_32_REGEX.matches(it) }

    /**
     * Normalizes optional SHARE_BACKEND_BASE_URL.
     * Returns null when empty/unset/placeholder or not a valid HTTPS URL with a host.
     */
    fun normalizeShareBackendUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (
            trimmed.isEmpty() ||
            trimmed.equals("NOT_CONFIGURED", ignoreCase = true) ||
            trimmed.equals("CONFIGURE_IN_SECRETS", ignoreCase = true) ||
            trimmed.equals("null", ignoreCase = true)
        ) {
            return null
        }
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = parsed.scheme ?: return null
        val host = parsed.host ?: return null
        if (!scheme.equals("https", ignoreCase = true) || host.isBlank()) {
            return null
        }
        return trimmed.trimEnd('/')
    }

    val apiId: Int?
        get() = parseApiId(BuildConfig.TELEGRAM_API_ID)

    val apiHash: String?
        get() = parseApiHash(BuildConfig.TELEGRAM_API_HASH)

    val shareBackendBaseUrl: String?
        get() = normalizeShareBackendUrl(BuildConfig.SHARE_BACKEND_BASE_URL)

    fun isApiConfigured(): Boolean = apiId != null && apiHash != null

    /**
     * Returns a clear, non-secret configuration error message when Telegram API credentials
     * are missing or invalid, or null when properly configured.
     */
    fun configurationErrorMessage(
        rawApiId: String? = BuildConfig.TELEGRAM_API_ID,
        rawApiHash: String? = BuildConfig.TELEGRAM_API_HASH
    ): String? {
        val idValid = parseApiId(rawApiId) != null
        val hashValid = parseApiHash(rawApiHash) != null
        return when {
            !idValid && !hashValid ->
                "Configuration Error: TELEGRAM_API_ID and TELEGRAM_API_HASH are missing or invalid. TELEGRAM_API_HASH must be a 32-character hexadecimal string from my.telegram.org/apps."
            !idValid ->
                "Configuration Error: TELEGRAM_API_ID is missing or invalid. Set a positive numeric API ID in the AI Studio Secrets panel."
            !hashValid ->
                "Configuration Error: TELEGRAM_API_HASH is missing or invalid (must be 32 hexadecimal characters). Set a valid Telegram API Hash in the AI Studio Secrets panel."
            else -> null
        }
    }

    fun requireCredentials(): Pair<Int, String> {
        val error = configurationErrorMessage()
        if (error != null) {
            throw IllegalStateException(error)
        }
        return apiId!! to apiHash!!
    }

    fun isShareBackendConfigured(): Boolean = shareBackendBaseUrl != null

    const val FREE_MAX_FILE_BYTES: Long = 2L * 1024L * 1024L * 1024L // 2 GB
    const val PREMIUM_MAX_FILE_BYTES: Long = 4L * 1024L * 1024L * 1024L // 4 GB

    // Production Telegram Data Center endpoints (MTProto 2.0)
    val dcAddresses: Map<Int, Pair<String, Int>> = mapOf(
        1 to ("149.154.175.53" to 443),
        2 to ("149.154.167.51" to 443),
        3 to ("149.154.175.100" to 443),
        4 to ("149.154.167.91" to 443),
        5 to ("91.108.56.130" to 443)
    )
}
