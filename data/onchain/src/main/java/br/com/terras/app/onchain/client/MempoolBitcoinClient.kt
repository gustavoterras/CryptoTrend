package br.com.terras.app.onchain.client

import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.onchain.di.OnChainClient
import br.com.terras.app.onchain.model.OnChainRateLimitException
import br.com.terras.app.onchain.model.RawChainHolding
import br.com.terras.app.onchain.model.RawChainSnapshot
import br.com.terras.app.onchain.model.RawChainTransaction
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.get
import io.ktor.client.request.url
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import javax.inject.Inject
import javax.inject.Singleton

interface BitcoinChainClient {
    suspend fun fetchBitcoinSnapshot(address: String): RawChainSnapshot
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
    }
}
