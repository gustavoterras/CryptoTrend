package br.com.terras.app.coins.detail.network

import br.com.terras.app.coinbase.ws.AdvancedTradeWsProtocol
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

internal data class L2ParsedFrame(
    val channel: String?,
    val sequenceNum: Long?,
    val outcome: OrderBookFrameOutcome
)

/**
 * Zero-DOM streaming JSON parser for Coinbase Advanced Trade WebSocket `level2` (`l2_data`)
 * frames and sibling control frames (`subscriptions`, `heartbeats`, `error`).
 *
 * Liquid pairs like `BTC-USD` deliver 3–8 MB initial `snapshot` payloads with 30k–60k levels.
 * Parsing those frames into a `JsonElement` DOM tree allocates tens of megabytes of intermediate
 * maps/primitives and can stall the reader loop (triggering `ErrSlowConsume`) or exhaust heap on
 * Android devices. Streaming directly into [OrderBookAggregator] eliminates DOM allocations while
 * supporting both legacy (`price_level`/`new_quantity`) and newer CDP (`px`/`qty`) field names.
 */
internal object StreamingL2FrameParser {

    suspend fun parseAndApply(
        rawText: String,
        productId: String,
        aggregator: OrderBookAggregator,
        mutex: Mutex
    ): L2ParsedFrame? {
        val cursor = JsonStreamCursor(rawText)
        if (!cursor.consumeChar('{')) return null

        var rootType: String? = null
        var errorMessage: String? = null
        var errorReason: String? = null
        var channel: String? = null
        var sequenceNum: Long? = null
        var appliedSnapshot = false
        var appliedDelta = false
        var deferredEvents: MutableList<DeferredL2Event>? = null

        while (true) {
            cursor.skipWhitespace()
            if (cursor.peek() == '}') {
                cursor.advance()
                break
            }
            val key = cursor.readString() ?: return null
            if (!cursor.consumeChar(':')) return null

            when (key) {
                "type" -> rootType = cursor.readStringOrNull()
                "message" -> errorMessage = cursor.readStringOrNull()
                "reason" -> errorReason = cursor.readStringOrNull()
                "channel" -> channel = cursor.readStringOrNull()?.lowercase(Locale.US)
                "sequence_num" -> sequenceNum = cursor.readLongOrNull()
                "events" -> {
                    when {
                        channel == AdvancedTradeWsProtocol.CHANNEL_L2_DATA -> {
                            val result = parseEventsArrayStreaming(
                                cursor = cursor,
                                expectedProductId = productId,
                                aggregator = aggregator,
                                mutex = mutex
                            )
                            if (result.appliedSnapshot) appliedSnapshot = true
                            if (result.appliedDelta) appliedDelta = true
                        }
                        channel != null -> {
                            // Control channel (`subscriptions`, `heartbeats`, etc.) — skip without allocations
                            cursor.skipValue()
                        }
                        else -> {
                            // Rare case where `events` precedes `channel`: capture events without mutating book yet
                            deferredEvents = parseEventsArrayDeferred(cursor, productId)
                        }
                    }
                }
                else -> cursor.skipValue()
            }

            cursor.skipWhitespace()
            if (cursor.peek() == ',') {
                cursor.advance()
            } else if (cursor.peek() == '}') {
                cursor.advance()
                break
            } else {
                return null
            }
        }

        if (rootType.equals("error", ignoreCase = true)) {
            val reason = errorMessage ?: errorReason ?: "Coinbase Advanced Trade WebSocket error"
            return L2ParsedFrame(
                channel = null,
                sequenceNum = sequenceNum,
                outcome = OrderBookFrameOutcome.Rejected(reason)
            )
        }

        val resolvedChannel = channel ?: return null
        if (resolvedChannel != AdvancedTradeWsProtocol.CHANNEL_L2_DATA) {
            return L2ParsedFrame(
                channel = resolvedChannel,
                sequenceNum = sequenceNum,
                outcome = OrderBookFrameOutcome.Ignored
            )
        }

        if (!deferredEvents.isNullOrEmpty()) {
            for (event in deferredEvents) {
                val eventResult = applyDeferredEvent(event, productId, aggregator, mutex)
                if (eventResult.appliedSnapshot) appliedSnapshot = true
                if (eventResult.appliedDelta) appliedDelta = true
            }
        }

        val outcome = when {
            appliedSnapshot -> OrderBookFrameOutcome.SnapshotApplied
            appliedDelta -> OrderBookFrameOutcome.DeltaApplied
            else -> OrderBookFrameOutcome.Ignored
        }
        return L2ParsedFrame(
            channel = resolvedChannel,
            sequenceNum = sequenceNum,
            outcome = outcome
        )
    }

    private data class EventApplyResult(
        val appliedSnapshot: Boolean = false,
        val appliedDelta: Boolean = false
    )

    private class CompactUpdatesBuffer(initialCapacity: Int = 64) {
        var count: Int = 0
            private set
        var isBids: BooleanArray = BooleanArray(initialCapacity)
            private set
        var prices: DoubleArray = DoubleArray(initialCapacity)
            private set
        var sizes: DoubleArray = DoubleArray(initialCapacity)
            private set

        fun add(isBid: Boolean, price: Double, size: Double) {
            if (count == prices.size) {
                val nextCap = prices.size * 2
                isBids = isBids.copyOf(nextCap)
                prices = prices.copyOf(nextCap)
                sizes = sizes.copyOf(nextCap)
            }
            isBids[count] = isBid
            prices[count] = price
            sizes[count] = size
            count++
        }
    }

    private class DeferredL2Event(
        val type: String?,
        val productId: String?,
        val updates: CompactUpdatesBuffer
    )

    private suspend fun parseEventsArrayStreaming(
        cursor: JsonStreamCursor,
        expectedProductId: String,
        aggregator: OrderBookAggregator,
        mutex: Mutex
    ): EventApplyResult {
        if (!cursor.consumeChar('[')) {
            cursor.skipValue()
            return EventApplyResult()
        }
        var appliedSnapshot = false
        var appliedDelta = false

        while (true) {
            cursor.skipWhitespace()
            if (cursor.peek() == ']') {
                cursor.advance()
                break
            }
            val eventResult = parseSingleEventStreaming(cursor, expectedProductId, aggregator, mutex)
            if (eventResult.appliedSnapshot) appliedSnapshot = true
            if (eventResult.appliedDelta) appliedDelta = true

            cursor.skipWhitespace()
            if (cursor.peek() == ',') {
                cursor.advance()
            } else if (cursor.peek() == ']') {
                cursor.advance()
                break
            } else {
                break
            }
        }
        return EventApplyResult(appliedSnapshot = appliedSnapshot, appliedDelta = appliedDelta)
    }

    private suspend fun parseSingleEventStreaming(
        cursor: JsonStreamCursor,
        expectedProductId: String,
        aggregator: OrderBookAggregator,
        mutex: Mutex
    ): EventApplyResult {
        if (!cursor.consumeChar('{')) {
            cursor.skipValue()
            return EventApplyResult()
        }

        var eventType: String? = null
        var frameProductId: String? = null
        var appliedSnapshot = false
        var appliedDelta = false
        var bufferedUpdates: CompactUpdatesBuffer? = null

        while (true) {
            cursor.skipWhitespace()
            if (cursor.peek() == '}') {
                cursor.advance()
                break
            }
            val key = cursor.readString() ?: break
            if (!cursor.consumeChar(':')) break

            when (key) {
                "type" -> eventType = cursor.readStringOrNull()?.lowercase(Locale.US)
                "product_id" -> frameProductId = cursor.readStringOrNull()
                "updates" -> {
                    val productMatches = frameProductId.isNullOrBlank() ||
                        frameProductId.equals(expectedProductId, ignoreCase = true)
                    if (!productMatches) {
                        cursor.skipValue()
                    } else if (eventType != null && frameProductId != null) {
                        when (eventType) {
                            "snapshot" -> {
                                val hasData = mutex.withLock {
                                    aggregator.clearBook()
                                    streamUpdatesIntoAggregator(cursor, aggregator)
                                    aggregator.hasBookData()
                                }
                                if (hasData) {
                                    appliedSnapshot = true
                                }
                            }
                            "update" -> {
                                val changed = mutex.withLock {
                                    streamUpdatesIntoAggregator(cursor, aggregator)
                                }
                                if (changed) {
                                    appliedDelta = true
                                }
                            }
                            else -> cursor.skipValue()
                        }
                    } else {
                        // `updates` arrived before `type` or `product_id` — buffer compactly until event closes
                        val buffer = CompactUpdatesBuffer()
                        readUpdatesIntoBuffer(cursor, buffer)
                        bufferedUpdates = buffer
                    }
                }
                else -> cursor.skipValue()
            }

            cursor.skipWhitespace()
            if (cursor.peek() == ',') {
                cursor.advance()
            } else if (cursor.peek() == '}') {
                cursor.advance()
                break
            } else {
                break
            }
        }

        if (bufferedUpdates != null && bufferedUpdates.count > 0) {
            val deferredResult = applyDeferredEvent(
                event = DeferredL2Event(eventType, frameProductId, bufferedUpdates),
                expectedProductId = expectedProductId,
                aggregator = aggregator,
                mutex = mutex
            )
            if (deferredResult.appliedSnapshot) appliedSnapshot = true
            if (deferredResult.appliedDelta) appliedDelta = true
        }

        return EventApplyResult(appliedSnapshot = appliedSnapshot, appliedDelta = appliedDelta)
    }

    private fun parseEventsArrayDeferred(
        cursor: JsonStreamCursor,
        expectedProductId: String
    ): MutableList<DeferredL2Event> {
        val result = ArrayList<DeferredL2Event>(2)
        if (!cursor.consumeChar('[')) {
            cursor.skipValue()
            return result
        }
        while (true) {
            cursor.skipWhitespace()
            if (cursor.peek() == ']') {
                cursor.advance()
                break
            }
            if (cursor.consumeChar('{')) {
                var eventType: String? = null
                var frameProductId: String? = null
                var buffer: CompactUpdatesBuffer? = null
                while (true) {
                    cursor.skipWhitespace()
                    if (cursor.peek() == '}') {
                        cursor.advance()
                        break
                    }
                    val key = cursor.readString() ?: break
                    if (!cursor.consumeChar(':')) break
                    when (key) {
                        "type" -> eventType = cursor.readStringOrNull()?.lowercase(Locale.US)
                        "product_id" -> frameProductId = cursor.readStringOrNull()
                        "updates" -> {
                            val productMatches = frameProductId.isNullOrBlank() ||
                                frameProductId.equals(expectedProductId, ignoreCase = true)
                            if (!productMatches) {
                                cursor.skipValue()
                            } else {
                                val nextBuffer = CompactUpdatesBuffer()
                                readUpdatesIntoBuffer(cursor, nextBuffer)
                                buffer = nextBuffer
                            }
                        }
                        else -> cursor.skipValue()
                    }
                    cursor.skipWhitespace()
                    if (cursor.peek() == ',') {
                        cursor.advance()
                    } else if (cursor.peek() == '}') {
                        cursor.advance()
                        break
                    } else {
                        break
                    }
                }
                if (buffer != null && buffer.count > 0) {
                    result.add(DeferredL2Event(eventType, frameProductId, buffer))
                }
            } else {
                cursor.skipValue()
            }
            cursor.skipWhitespace()
            if (cursor.peek() == ',') {
                cursor.advance()
            } else if (cursor.peek() == ']') {
                cursor.advance()
                break
            } else {
                break
            }
        }
        return result
    }

    private suspend fun applyDeferredEvent(
        event: DeferredL2Event,
        expectedProductId: String,
        aggregator: OrderBookAggregator,
        mutex: Mutex
    ): EventApplyResult {
        if (!event.productId.isNullOrBlank() &&
            !event.productId.equals(expectedProductId, ignoreCase = true)
        ) {
            return EventApplyResult()
        }
        val buf = event.updates
        return when (event.type) {
            "snapshot" -> {
                val hasData = mutex.withLock {
                    aggregator.clearBook()
                    for (i in 0 until buf.count) {
                        aggregator.applyLevel(buf.isBids[i], buf.prices[i], buf.sizes[i])
                    }
                    aggregator.hasBookData()
                }
                EventApplyResult(appliedSnapshot = hasData)
            }
            "update" -> {
                val changed = mutex.withLock {
                    var anyChanged = false
                    for (i in 0 until buf.count) {
                        if (aggregator.applyLevel(buf.isBids[i], buf.prices[i], buf.sizes[i])) {
                            anyChanged = true
                        }
                    }
                    anyChanged
                }
                EventApplyResult(appliedDelta = changed)
            }
            else -> EventApplyResult()
        }
    }

    private fun streamUpdatesIntoAggregator(
        cursor: JsonStreamCursor,
        aggregator: OrderBookAggregator
    ): Boolean {
        if (!cursor.consumeChar('[')) {
            cursor.skipValue()
            return false
        }
        var anyChanged = false
        while (true) {
            cursor.skipWhitespace()
            if (cursor.peek() == ']') {
                cursor.advance()
                break
            }
            if (parseUpdateObject(cursor) { isBid, price, size ->
                    if (aggregator.applyLevel(isBid, price, size)) {
                        anyChanged = true
                    }
                }
            ) {
                // parsed cleanly
            }
            cursor.skipWhitespace()
            if (cursor.peek() == ',') {
                cursor.advance()
            } else if (cursor.peek() == ']') {
                cursor.advance()
                break
            } else {
                break
            }
        }
        return anyChanged
    }

    private fun readUpdatesIntoBuffer(
        cursor: JsonStreamCursor,
        buffer: CompactUpdatesBuffer
    ) {
        if (!cursor.consumeChar('[')) {
            cursor.skipValue()
            return
        }
        while (true) {
            cursor.skipWhitespace()
            if (cursor.peek() == ']') {
                cursor.advance()
                break
            }
            parseUpdateObject(cursor) { isBid, price, size ->
                buffer.add(isBid, price, size)
            }
            cursor.skipWhitespace()
            if (cursor.peek() == ',') {
                cursor.advance()
            } else if (cursor.peek() == ']') {
                cursor.advance()
                break
            } else {
                break
            }
        }
    }

    private inline fun parseUpdateObject(
        cursor: JsonStreamCursor,
        onLevel: (isBid: Boolean, price: Double, size: Double) -> Unit
    ): Boolean {
        if (!cursor.consumeChar('{')) {
            cursor.skipValue()
            return false
        }

        var sideFlag = 0 // 1 = bid, -1 = ask, 0 = unknown
        var price = Double.NaN
        var size = Double.NaN

        while (true) {
            cursor.skipWhitespace()
            if (cursor.peek() == '}') {
                cursor.advance()
                break
            }
            val key = cursor.readString() ?: return false
            if (!cursor.consumeChar(':')) return false

            when (key) {
                "side" -> {
                    val rawSide = cursor.readStringOrNull()
                    sideFlag = when {
                        rawSide.equals("bid", ignoreCase = true) ||
                            rawSide.equals("buy", ignoreCase = true) -> 1
                        rawSide.equals("offer", ignoreCase = true) ||
                            rawSide.equals("ask", ignoreCase = true) ||
                            rawSide.equals("sell", ignoreCase = true) -> -1
                        else -> 0
                    }
                }
                "price_level", "px" -> {
                    val parsed = cursor.readDoubleOrNull()
                    if (parsed != null && parsed.isFinite() && parsed > 0.0) {
                        price = parsed
                    }
                }
                "new_quantity", "qty" -> {
                    val parsed = cursor.readDoubleOrNull()
                    if (parsed != null && parsed.isFinite() && parsed >= 0.0) {
                        size = parsed
                    }
                }
                else -> cursor.skipValue()
            }

            cursor.skipWhitespace()
            if (cursor.peek() == ',') {
                cursor.advance()
            } else if (cursor.peek() == '}') {
                cursor.advance()
                break
            } else {
                return false
            }
        }

        if (sideFlag != 0 && price.isFinite() && price > 0.0 && size.isFinite() && size >= 0.0) {
            onLevel(sideFlag == 1, price, size)
            return true
        }
        return false
    }
}

/**
 * Lightweight RFC-8259 streaming cursor over a JSON [String] with zero DOM allocations.
 */
internal class JsonStreamCursor(private val text: String) {
    private val length = text.length
    private var pos = 0

    fun skipWhitespace() {
        while (pos < length) {
            when (text[pos]) {
                ' ', '\t', '\r', '\n' -> pos++
                else -> return
            }
        }
    }

    fun peek(): Char = if (pos < length) text[pos] else '\u0000'

    fun advance() {
        if (pos < length) pos++
    }

    fun consumeChar(expected: Char): Boolean {
        skipWhitespace()
        if (pos < length && text[pos] == expected) {
            pos++
            return true
        }
        return false
    }

    fun readString(): String? {
        skipWhitespace()
        if (pos >= length || text[pos] != '"') return null
        pos++ // opening quote
        val start = pos
        while (pos < length) {
            val ch = text[pos]
            if (ch == '"') {
                val result = text.substring(start, pos)
                pos++ // closing quote
                return result
            }
            if (ch == '\\') {
                return readEscapedString(start)
            }
            pos++
        }
        return null
    }

    private fun readEscapedString(start: Int): String? {
        val sb = StringBuilder((pos - start) + 16)
        sb.append(text, start, pos)
        while (pos < length) {
            val ch = text[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= length) return null
                    when (val esc = text[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > length) return null
                            val hex = text.substring(pos, pos + 4).toIntOrNull(16) ?: return null
                            sb.append(hex.toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        return null
    }

    fun readStringOrNull(): String? {
        skipWhitespace()
        return when (peek()) {
            '"' -> readString()
            'n' -> {
                skipLiteral()
                null
            }
            else -> {
                skipValue()
                null
            }
        }
    }

    fun readLongOrNull(): Long? {
        skipWhitespace()
        return when (peek()) {
            '"' -> readString()?.toLongOrNull()
            in '0'..'9', '-' -> readNumberSlice().toLongOrNull()
            else -> {
                skipValue()
                null
            }
        }
    }

    fun readDoubleOrNull(): Double? {
        skipWhitespace()
        return when (peek()) {
            '"' -> readString()?.toDoubleOrNull()
            in '0'..'9', '-' -> readNumberSlice().toDoubleOrNull()
            else -> {
                skipValue()
                null
            }
        }
    }

    private fun readNumberSlice(): String {
        val start = pos
        while (pos < length) {
            when (text[pos]) {
                in '0'..'9', '-', '+', '.', 'e', 'E' -> pos++
                else -> break
            }
        }
        return text.substring(start, pos)
    }

    fun skipValue() {
        skipWhitespace()
        if (pos >= length) return
        when (text[pos]) {
            '"' -> skipString()
            '{', '[' -> skipComposite()
            else -> skipLiteral()
        }
    }

    private fun skipString() {
        if (pos >= length || text[pos] != '"') return
        pos++
        while (pos < length) {
            val ch = text[pos++]
            if (ch == '"') return
            if (ch == '\\' && pos < length) {
                pos++
            }
        }
    }

    private fun skipComposite() {
        var depth = 0
        while (pos < length) {
            when (text[pos]) {
                '"' -> skipString()
                '{', '[' -> {
                    depth++
                    pos++
                }
                '}', ']' -> {
                    depth--
                    pos++
                    if (depth <= 0) return
                }
                else -> pos++
            }
        }
    }

    private fun skipLiteral() {
        while (pos < length) {
            when (text[pos]) {
                ',', '}', ']', ' ', '\t', '\r', '\n' -> return
                else -> pos++
            }
        }
    }
}
