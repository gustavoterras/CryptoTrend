package br.com.terras.app.coinbase.ws

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.Locale

/**
 * Shared protocol helpers for the Coinbase Advanced Trade public WebSocket API
 * (`wss://advanced-trade-ws.coinbase.com`).
 */
object AdvancedTradeWsProtocol {

    const val CHANNEL_HEARTBEATS = "heartbeats"
    const val CHANNEL_TICKER = "ticker"
    const val CHANNEL_TICKER_BATCH = "ticker_batch"
    const val CHANNEL_LEVEL2 = "level2"
    const val CHANNEL_L2_DATA = "l2_data"
    const val CHANNEL_CANDLES = "candles"
    const val CHANNEL_MARKET_TRADES = "market_trades"
    const val CHANNEL_SUBSCRIPTIONS = "subscriptions"

    /**
     * Builds an Advanced Trade WebSocket subscription frame for a single channel.
     * Note: Coinbase Advanced Trade requires one subscribe message per channel within 5s of connect.
     */
    fun buildSubscribeFrame(
        channel: String,
        productIds: List<String> = emptyList()
    ): String = buildJsonObject {
        put("type", "subscribe")
        if (productIds.isNotEmpty()) {
            put("product_ids", buildJsonArray {
                productIds.forEach { add(JsonPrimitive(it)) }
            })
        }
        put("channel", channel)
    }.toString()

    /**
     * Builds the recommended `heartbeats` keep-alive subscription frame (1s server ping)
     * to prevent 60–90s idle disconnects on quiet markets.
     */
    fun buildHeartbeatsSubscribeFrame(): String =
        buildSubscribeFrame(channel = CHANNEL_HEARTBEATS)

    fun parseEnvelope(rawText: String, json: Json): AdvancedTradeWsEnvelope? {
        val root = runCatching { json.parseToJsonElement(rawText).jsonObject }.getOrNull()
            ?: return null

        val type = root["type"]?.jsonPrimitive?.safeContentOrNull?.lowercase(Locale.US)
        if (type == "error") {
            val message = root["message"]?.jsonPrimitive?.safeContentOrNull
                ?: root["reason"]?.jsonPrimitive?.safeContentOrNull
                ?: "Coinbase Advanced Trade WebSocket error"
            return AdvancedTradeWsEnvelope.Error(message = message)
        }

        val channel = root["channel"]?.jsonPrimitive?.safeContentOrNull?.lowercase(Locale.US)
            ?: return null
        val sequenceNum = root["sequence_num"]?.jsonPrimitive?.safeLongOrNull
        val timestampIso = root["timestamp"]?.jsonPrimitive?.safeContentOrNull
        val timestampMillis = timestampIso?.let { iso ->
            runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull()
        }
        val events = root["events"] as? JsonArray ?: JsonArray(emptyList())

        return AdvancedTradeWsEnvelope.ChannelMessage(
            channel = channel,
            sequenceNum = sequenceNum,
            timestampMillis = timestampMillis,
            events = events
        )
    }

    fun parseIsoTimestampMillis(iso: String?, fallbackMillis: Long): Long {
        if (iso.isNullOrBlank()) return fallbackMillis
        return runCatching { Instant.parse(iso).toEpochMilli() }.getOrElse { fallbackMillis }
    }

    fun parsePositiveDouble(obj: JsonObject, key: String): Double? {
        val value = obj[key]?.jsonPrimitive?.safeDoubleOrNull ?: return null
        return value.takeIf { it.isFinite() && it > 0.0 }
    }

    fun parseNonNegativeDouble(obj: JsonObject, key: String): Double? {
        val value = obj[key]?.jsonPrimitive?.safeDoubleOrNull ?: return null
        return value.takeIf { it.isFinite() && it >= 0.0 }
    }

    fun parseFiniteDouble(obj: JsonObject, key: String): Double? {
        val value = obj[key]?.jsonPrimitive?.safeDoubleOrNull ?: return null
        return value.takeIf { it.isFinite() }
    }

    fun parseLong(obj: JsonObject, key: String): Long? =
        obj[key]?.jsonPrimitive?.safeLongOrNull

    fun parseString(obj: JsonObject, key: String): String? =
        obj[key]?.jsonPrimitive?.safeContentOrNull
}

sealed interface AdvancedTradeWsEnvelope {
    data class Error(val message: String) : AdvancedTradeWsEnvelope
    data class ChannelMessage(
        val channel: String,
        val sequenceNum: Long?,
        val timestampMillis: Long?,
        val events: JsonArray
    ) : AdvancedTradeWsEnvelope
}

val JsonPrimitive.safeContentOrNull: String?
    get() = if (isString) content else null

val JsonPrimitive.safeDoubleOrNull: Double?
    get() = safeContentOrNull?.toDoubleOrNull() ?: doubleOrNull

val JsonPrimitive.safeLongOrNull: Long?
    get() = safeContentOrNull?.toLongOrNull() ?: longOrNull
