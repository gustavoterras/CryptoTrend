package br.com.terras.app.onchain.client

import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.onchain.di.OnChainClient
import br.com.terras.app.onchain.model.OnChainRateLimitException
import br.com.terras.app.onchain.model.RawChainHolding
import br.com.terras.app.onchain.model.RawChainSnapshot
import br.com.terras.app.onchain.model.RawChainTransaction
import br.com.terras.app.onchain.model.RawWhaleTransfer
import br.com.terras.app.onchain.model.RawWhaleWalletStatus
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.get
import io.ktor.client.request.url
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import javax.inject.Inject
import javax.inject.Singleton

interface BitcoinChainClient {
    suspend fun fetchBitcoinSnapshot(address: String): RawChainSnapshot

    suspend fun fetchRecentLargeBtcTransfers(
        minBtc: Double,
        monitoredAddresses: List<String> = emptyList()
    ): List<RawWhaleTransfer> = emptyList()

    suspend fun fetchAddressBtcStatus(address: String): RawWhaleWalletStatus = RawWhaleWalletStatus()
}

@Singleton
class MempoolBitcoinClient @Inject constructor(
    @OnChainClient private val client: HttpClient
) : BitcoinChainClient {

    override suspend fun fetchBitcoinSnapshot(address: String): RawChainSnapshot {
        return supervisorScope {
            val summaryDeferred = async { fetchAddressSummary(address) }
            val txsDeferred = async { fetchRecentTransactions(address) }

            val totalBtc = summaryDeferred.await()
            val transactions = runCatching { txsDeferred.await() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(emptyList())

            val holdings = if (totalBtc > 0.0) {
                listOf(
                    RawChainHolding(
                        network = BlockchainNetwork.BITCOIN,
                        contractAddress = null,
                        symbol = BlockchainNetwork.BITCOIN.nativeSymbol,
                        name = BlockchainNetwork.BITCOIN.nativeName,
                        quantity = totalBtc,
                        isNative = true
                    )
                )
            } else {
                emptyList()
            }

            RawChainSnapshot(
                network = BlockchainNetwork.BITCOIN,
                holdings = holdings,
                recentTransactions = transactions
            )
        }
    }

    override suspend fun fetchRecentLargeBtcTransfers(
        minBtc: Double,
        monitoredAddresses: List<String>
    ): List<RawWhaleTransfer> = supervisorScope {
        val safeMinBtc = minBtc.coerceAtLeast(0.05)
        val minSats = (safeMinBtc * SATOSHIS_PER_BTC).toLong()

        val mempoolDeferred = async {
            runCatching { fetchLargeMempoolTransfers(minSats) }
                .onFailure {
                    if (it is CancellationException) throw it
                    if (it is OnChainRateLimitException) throw it
                }
                .getOrDefault(emptyList())
        }
        val latestBlockDeferred = async {
            runCatching { fetchLatestBlockLargeTransfers(minSats) }
                .onFailure {
                    if (it is CancellationException) throw it
                    if (it is OnChainRateLimitException) throw it
                }
                .getOrDefault(emptyList())
        }
        val exchangeTxsDeferred = async {
            monitoredAddresses.take(2).map { addr ->
                async {
                    runCatching { fetchAddressLargeTransfers(addr, minSats) }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }

        val combined = buildList {
            addAll(mempoolDeferred.await())
            addAll(latestBlockDeferred.await())
            addAll(exchangeTxsDeferred.await())
        }

        combined
            .distinctBy { it.txHash }
            .sortedWith(
                compareByDescending<RawWhaleTransfer> { it.timestampMillis ?: Long.MAX_VALUE }
                    .thenByDescending { it.quantity }
            )
            .take(MAX_WHALE_TRANSFERS)
    }

    override suspend fun fetchAddressBtcStatus(address: String): RawWhaleWalletStatus = supervisorScope {
        val balanceDeferred = async {
            runCatching { fetchAddressSummary(address) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
        }
        val txsDeferred = async {
            runCatching { fetchAddressRawTxObjects(address, limit = 5) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(emptyList())
        }

        val balance = balanceDeferred.await()
        val recentTxs = txsDeferred.await()
        val latest = recentTxs.firstOrNull()
        val lastTimestamp = latest?.get("status")
            ?.let { runCatching { it.jsonObject["block_time"]?.jsonPrimitive?.longOrNull }.getOrNull() }
            ?.times(1000L)
        val deltaInfo = latest?.let { computeAddressDeltaInTx(it, address) }

        RawWhaleWalletStatus(
            assetBalance = balance,
            lastActivityTimestampMillis = lastTimestamp,
            lastActivityQuantity = deltaInfo?.first,
            isLastActivityIncoming = deltaInfo?.second
        )
    }

    private suspend fun fetchLargeMempoolTransfers(minSats: Long): List<RawWhaleTransfer> {
        val recentArray: JsonArray = try {
            client.get { url("$BASE_URL/mempool/recent") }.body()
        } catch (e: ClientRequestException) {
            if (e.response.status == HttpStatusCode.TooManyRequests) {
                throw OnChainRateLimitException(BlockchainNetwork.BITCOIN)
            }
            return emptyList()
        }

        val bigTxIds = recentArray.mapNotNull { element ->
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            val txid = obj["txid"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val valueSats = obj["value"]?.jsonPrimitive?.longOrNull ?: 0L
            if (valueSats >= minSats) txid to valueSats else null
        }.sortedByDescending { it.second }
            .take(4)

        if (bigTxIds.isEmpty()) return emptyList()

        return supervisorScope {
            bigTxIds.map { (txid, _) ->
                async {
                    runCatching {
                        val txObj: JsonObject = client.get { url("$BASE_URL/tx/$txid") }.body()
                        parseBtcWhaleTransfer(txObj, minSats, defaultConfirmed = false)
                    }.onFailure { if (it is CancellationException) throw it }
                        .getOrNull()
                }
            }.awaitAll().filterNotNull()
        }
    }

    private suspend fun fetchLatestBlockLargeTransfers(minSats: Long): List<RawWhaleTransfer> {
        val blocks: JsonArray = try {
            client.get { url("$BASE_URL/blocks") }.body()
        } catch (e: ClientRequestException) {
            if (e.response.status == HttpStatusCode.TooManyRequests) {
                throw OnChainRateLimitException(BlockchainNetwork.BITCOIN)
            }
            return emptyList()
        }

        val latestHash = blocks.firstOrNull()
            ?.let { runCatching { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }.getOrNull() }
            ?: return emptyList()

        val blockTxs: JsonArray = try {
            client.get { url("$BASE_URL/block/$latestHash/txs") }.body()
        } catch (e: ClientRequestException) {
            if (e.response.status == HttpStatusCode.TooManyRequests) {
                throw OnChainRateLimitException(BlockchainNetwork.BITCOIN)
            }
            return emptyList()
        }

        return blockTxs.mapNotNull { element ->
            val txObj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            parseBtcWhaleTransfer(txObj, minSats, defaultConfirmed = true)
        }
    }

    private suspend fun fetchAddressLargeTransfers(
        address: String,
        minSats: Long
    ): List<RawWhaleTransfer> {
        val txs = fetchAddressRawTxObjects(address, limit = 12)
        return txs.mapNotNull { txObj ->
            parseBtcWhaleTransfer(txObj, minSats, defaultConfirmed = true)
        }
    }

    private suspend fun fetchAddressRawTxObjects(address: String, limit: Int): List<JsonObject> {
        val array: JsonArray = try {
            client.get { url("$BASE_URL/address/$address/txs") }.body()
        } catch (e: ClientRequestException) {
            if (e.response.status == HttpStatusCode.TooManyRequests) {
                throw OnChainRateLimitException(BlockchainNetwork.BITCOIN)
            }
            return emptyList()
        }
        return array.take(limit).mapNotNull { runCatching { it.jsonObject }.getOrNull() }
    }

    private fun parseBtcWhaleTransfer(
        txObj: JsonObject,
        minSats: Long,
        defaultConfirmed: Boolean
    ): RawWhaleTransfer? {
        val txid = txObj["txid"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (txid.isEmpty()) return null

        val vinArray = txObj["vin"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null
        val voutArray = txObj["vout"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null

        val inputTotalsByAddress = linkedMapOf<String, Long>()
        for (vin in vinArray) {
            val vinObj = runCatching { vin.jsonObject }.getOrNull() ?: continue
            val prevout = vinObj["prevout"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: continue
            val addr = prevout["scriptpubkey_address"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val value = prevout["value"]?.jsonPrimitive?.longOrNull ?: 0L
            if (addr.isNotEmpty() && value > 0L) {
                inputTotalsByAddress[addr] = (inputTotalsByAddress[addr] ?: 0L) + value
            }
        }
        if (inputTotalsByAddress.isEmpty()) return null

        val inputAddressSet = inputTotalsByAddress.keys
        val outputTotalsByAddress = linkedMapOf<String, Long>()
        var externalTransferSats = 0L

        for (vout in voutArray) {
            val voutObj = runCatching { vout.jsonObject }.getOrNull() ?: continue
            val addr = voutObj["scriptpubkey_address"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val value = voutObj["value"]?.jsonPrimitive?.longOrNull ?: 0L
            if (addr.isNotEmpty() && value > 0L && addr !in inputAddressSet) {
                outputTotalsByAddress[addr] = (outputTotalsByAddress[addr] ?: 0L) + value
                externalTransferSats += value
            }
        }

        // Fall back to largest output if self-consolidation transaction
        val primaryTo = outputTotalsByAddress.maxByOrNull { it.value }
        val effectiveSats = if (externalTransferSats >= minSats && primaryTo != null) {
            primaryTo.value
        } else {
            return null
        }

        if (effectiveSats < minSats) return null

        val primaryFrom = inputTotalsByAddress.maxByOrNull { it.value }?.key.orEmpty()
        val statusObj = txObj["status"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val confirmed = statusObj?.get("confirmed")?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()
            ?: defaultConfirmed
        val blockTimeSeconds = statusObj?.get("block_time")?.jsonPrimitive?.longOrNull

        return RawWhaleTransfer(
            txHash = txid,
            network = BlockchainNetwork.BITCOIN,
            quantity = effectiveSats.toDouble() / SATOSHIS_PER_BTC,
            fromAddress = primaryFrom,
            toAddress = primaryTo.key,
            timestampMillis = blockTimeSeconds?.times(1000L) ?: if (!confirmed) System.currentTimeMillis() else null,
            isConfirmed = confirmed
        )
    }

    private fun computeAddressDeltaInTx(txObj: JsonObject, targetAddress: String): Pair<Double, Boolean>? {
        val vinArray = txObj["vin"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null
        val voutArray = txObj["vout"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null
        var spentSats = 0L
        var receivedSats = 0L

        for (vin in vinArray) {
            val prevout = runCatching { vin.jsonObject["prevout"]?.jsonObject }.getOrNull() ?: continue
            val addr = prevout["scriptpubkey_address"]?.jsonPrimitive?.contentOrNull
            if (addr.equals(targetAddress, ignoreCase = true)) {
                spentSats += prevout["value"]?.jsonPrimitive?.longOrNull ?: 0L
            }
        }
        for (vout in voutArray) {
            val voutObj = runCatching { vout.jsonObject }.getOrNull() ?: continue
            val addr = voutObj["scriptpubkey_address"]?.jsonPrimitive?.contentOrNull
            if (addr.equals(targetAddress, ignoreCase = true)) {
                receivedSats += voutObj["value"]?.jsonPrimitive?.longOrNull ?: 0L
            }
        }
        val netSats = receivedSats - spentSats
        if (netSats == 0L) return null
        return (kotlin.math.abs(netSats).toDouble() / SATOSHIS_PER_BTC) to (netSats > 0L)
    }

    private suspend fun fetchAddressSummary(address: String): Double {
        val body: JsonObject = try {
            client.get {
                url("$BASE_URL/address/$address")
            }.body()
        } catch (e: ClientRequestException) {
            when (e.response.status) {
                HttpStatusCode.NotFound -> return 0.0
                HttpStatusCode.TooManyRequests -> throw OnChainRateLimitException(BlockchainNetwork.BITCOIN)
                else -> throw e
            }
        }

        val chainStats = body["chain_stats"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val mempoolStats = body["mempool_stats"]?.let { runCatching { it.jsonObject }.getOrNull() }

        val confirmedSats = (chainStats?.get("funded_txo_sum")?.jsonPrimitive?.longOrNull ?: 0L) -
            (chainStats?.get("spent_txo_sum")?.jsonPrimitive?.longOrNull ?: 0L)
        val pendingSats = (mempoolStats?.get("funded_txo_sum")?.jsonPrimitive?.longOrNull ?: 0L) -
            (mempoolStats?.get("spent_txo_sum")?.jsonPrimitive?.longOrNull ?: 0L)

        val totalSats = (confirmedSats + pendingSats).coerceAtLeast(0L)
        return totalSats.toDouble() / SATOSHIS_PER_BTC
    }

    private suspend fun fetchRecentTransactions(address: String): List<RawChainTransaction> {
        val array: JsonArray = try {
            client.get {
                url("$BASE_URL/address/$address/txs")
            }.body()
        } catch (e: ClientRequestException) {
            when (e.response.status) {
                HttpStatusCode.NotFound -> return emptyList()
                HttpStatusCode.TooManyRequests -> throw OnChainRateLimitException(BlockchainNetwork.BITCOIN)
                else -> throw e
            }
        }

        return array.take(MAX_RECENT_TRANSACTIONS).mapNotNull { element ->
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            val feeSats = obj["fee"]?.jsonPrimitive?.longOrNull ?: 0L
            val blockTimeSeconds = obj["status"]
                ?.let { runCatching { it.jsonObject["block_time"]?.jsonPrimitive?.longOrNull }.getOrNull() }
            RawChainTransaction(
                timestampMillis = blockTimeSeconds?.times(1000L),
                feeNativeAmount = feeSats.toDouble() / SATOSHIS_PER_BTC
            )
        }
    }

    private companion object {
        const val BASE_URL = "https://mempool.space/api"
        const val SATOSHIS_PER_BTC = 100_000_000.0
        const val MAX_RECENT_TRANSACTIONS = 30
        const val MAX_WHALE_TRANSFERS = 25
    }
}
