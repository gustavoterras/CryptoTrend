package br.com.terras.app.simbot.binance.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed class BinanceApiError(val code: Int?, message: String) : Exception(message) {
    class ClockOutOfSync(code: Int?, message: String) : BinanceApiError(code, message)
    class InsufficientBalance(code: Int?, message: String) : BinanceApiError(code, message)
    class FilterFailure(code: Int?, message: String) : BinanceApiError(code, message)
    class InvalidKeyOrPermissions(code: Int?, message: String) : BinanceApiError(code, message)
    class RateLimited(val retryAfterSeconds: Int, message: String) : BinanceApiError(429, message)
    class IpBanned(val retryAfterSeconds: Int, message: String) : BinanceApiError(418, message)
    class Unknown(code: Int?, message: String) : BinanceApiError(code, message)
}

object BinanceErrorParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(
        httpStatus: Int,
        rawBody: String,
        retryAfterHeader: String? = null
    ): BinanceApiError {
        val retrySeconds = retryAfterHeader?.trim()?.toIntOrNull()?.coerceAtLeast(1) ?: 60
        if (httpStatus == 429) {
            return BinanceApiError.RateLimited(retrySeconds, "Rate limit HTTP 429 (retry after ${retrySeconds}s)")
        }
        if (httpStatus == 418) {
            return BinanceApiError.IpBanned(retrySeconds, "IP temporarily banned HTTP 418 (retry after ${retrySeconds}s)")
        }

        val obj = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
        val code = obj?.get("code")?.jsonPrimitive?.intOrNull
        val msg = obj?.get("msg")?.jsonPrimitive?.content ?: rawBody.take(180).ifBlank { "HTTP $httpStatus" }

        return when (code) {
            -1021 -> BinanceApiError.ClockOutOfSync(code, msg)
            -2010 -> if (msg.contains("insufficient balance", ignoreCase = true)) {
                BinanceApiError.InsufficientBalance(code, msg)
            } else {
                BinanceApiError.FilterFailure(code, msg)
            }
            -1013 -> BinanceApiError.FilterFailure(code, msg)
            -2014, -2015, -1022 -> BinanceApiError.InvalidKeyOrPermissions(code, msg)
            else -> BinanceApiError.Unknown(code ?: httpStatus, msg)
        }
    }
}
