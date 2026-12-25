package br.com.terras.app.simbot.binance.network

import java.net.URI

/**
 * Strict Binance official host allowlist to ensure signed credentials are never dispatched
 * to unexpected endpoints or redirects.
 */
object BinanceHosts {
    const val PRIMARY_REST_BASE_URL = "https://api.binance.com"
    const val FALLBACK_REST_BASE_URL = "https://api-gcp.binance.com"
    const val WS_API_URL = "wss://ws-api.binance.com:443/ws-api/v3"

    private val ALLOWED_HOSTS = setOf(
        "api.binance.com",
        "api-gcp.binance.com",
        "ws-api.binance.com"
    )

    fun isAllowedUrl(rawUrl: String): Boolean = runCatching {
        val uri = URI(rawUrl)
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        val portValid = uri.port == -1 || uri.port == 443
        uri.userInfo == null && portValid && (scheme == "https" || scheme == "wss") && host in ALLOWED_HOSTS
    }.getOrDefault(false)
}
