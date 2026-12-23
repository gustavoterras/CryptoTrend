package br.com.terras.app.simbot.binance

import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.binance.execution.BinanceLiveAccountSnapshot
import br.com.terras.app.simbot.binance.execution.BinanceLiveReportExporter
import br.com.terras.app.simbot.binance.network.BinanceOrderResponse
import br.com.terras.app.simbot.binance.vault.BinanceHealthStatus
import br.com.terras.app.simbot.binance.vault.BinanceSignatureType
import br.com.terras.app.simbot.binance.vault.BinanceVaultState
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimCalibrationReportBuilder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BinanceLiveReportExporterTest {

    @Test
    fun `exportJson embeds integration telemetry and filters unrelated exchange orders without leaking secrets`() {
        val vault = BinanceVaultState(
            isConfigured = true,
            keyFingerprint = "AB12",
            signatureType = BinanceSignatureType.ED25519,
            permissionsVerifiedAtMillis = 1_700_000_000_000L,
            withdrawalsDisabledConfirmed = true,
            maxAllocatedCapitalUsd = 250.0,
            profile = SimBotRiskProfile.MODERATE,
            isLiveBotActive = true,
            lastReconciledAtMillis = 1_700_000_050_000L,
            trackedCoins = listOf(
                MarketCoinTarget(coinId = "bitcoin", symbol = "BTC", name = "Bitcoin", imageUrl = ""),
                MarketCoinTarget(coinId = "ethereum", symbol = "ETH", name = "Ethereum", imageUrl = "")
            )
        )
        val snapshot = BinanceLiveAccountSnapshot(
            freeUsdt = 180.5,
            lockedUsdt = 40.25,
            openOrders = listOf(
                BinanceOrderResponse(symbol = "BTCUSDT", orderId = 101L, clientOrderId = "CTL_1", status = "NEW", type = "LIMIT", side = "BUY", price = "65000", origQty = "0.001"),
                BinanceOrderResponse(symbol = "DOGEUSDT", orderId = 102L, clientOrderId = "OTHER_2", status = "NEW", type = "LIMIT", side = "BUY", price = "0.10", origQty = "500")
            ),
            syncedAtMillis = 1_700_000_060_000L
        )
        val report = SimCalibrationReportBuilder.build(
            allTrades = emptyList(),
            initialEquityUsd = vault.maxAllocatedCapitalUsd
        )

        val jsonText = BinanceLiveReportExporter.exportJson(
            report = report,
            vaultState = vault,
            healthStatus = BinanceHealthStatus.Online(syncedAtMillis = 1_700_000_060_000L, usedWeight1m = 18),
            snapshot = snapshot,
            allLiveTrades = emptyList(),
            exportedAtMillis = 1_700_000_070_000L
        )

        val parsed = Json.parseToJsonElement(jsonText).jsonObject
        val integration = parsed["integration"]!!.jsonObject
        assertEquals("BINANCE_SPOT_LIVE", integration["mode"]?.jsonPrimitive?.content)
        assertEquals("ED25519", integration["signatureType"]?.jsonPrimitive?.content)
        assertEquals("ONLINE", integration["healthStatus"]?.jsonPrimitive?.content)
        assertEquals("AB12", integration["keyFingerprintLast4"]?.jsonPrimitive?.content)
        assertEquals(180.5, integration["freeUsdt"]?.jsonPrimitive?.content?.toDouble() ?: 0.0, 0.01)
        assertEquals(40.25, integration["lockedUsdt"]?.jsonPrimitive?.content?.toDouble() ?: 0.0, 0.01)
        assertEquals(1, integration["openExchangeOrdersCount"]?.jsonPrimitive?.content?.toInt())
        val exportedOrders = integration["openExchangeOrders"]!!.jsonArray
        assertEquals(1, exportedOrders.size)
        assertEquals("BTCUSDT", exportedOrders.first().jsonObject["symbol"]?.jsonPrimitive?.content)

        val tracked = integration["trackedCoins"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("BTC", "ETH"), tracked)
        assertEquals(0, parsed["totalClosedTrades"]?.jsonPrimitive?.content?.toInt())

        // Security assertion: no raw credential fields anywhere in exported JSON
        assertFalse(jsonText.contains("apiKey", ignoreCase = true))
        assertFalse(jsonText.contains("secret", ignoreCase = true))
        assertFalse(jsonText.contains("privateKey", ignoreCase = true))
        assertFalse(jsonText.contains("listenKey", ignoreCase = true))
    }

    @Test
    fun `healthStatusCode maps all states deterministically`() {
        assertEquals("DISCONNECTED", BinanceLiveReportExporter.healthStatusCode(BinanceHealthStatus.Disconnected))
        assertEquals("ONLINE", BinanceLiveReportExporter.healthStatusCode(BinanceHealthStatus.Online(1L)))
        assertEquals("RECONNECTING", BinanceLiveReportExporter.healthStatusCode(BinanceHealthStatus.Reconnecting(2)))
        assertEquals("RATE_LIMITED", BinanceLiveReportExporter.healthStatusCode(BinanceHealthStatus.RateLimited(30)))
        assertEquals("DESYNCED", BinanceLiveReportExporter.healthStatusCode(BinanceHealthStatus.Desynced("err")))
        assertEquals("KEY_INVALID", BinanceLiveReportExporter.healthStatusCode(BinanceHealthStatus.KeyInvalid("bad")))
        assertTrue(BinanceLiveReportExporter.healthStatusCode(BinanceHealthStatus.EmergencyCloseTriggered("BTCUSDT", "panic")) == "EMERGENCY_CLOSE")
    }
}
