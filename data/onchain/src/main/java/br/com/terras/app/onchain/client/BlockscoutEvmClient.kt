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
import io.ktor.client.request.parameter
import io.ktor.client.request.url
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigDecimal
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

interface EvmChainClient {
    suspend fun fetchChainSnapshot(
        network: BlockchainNetwork,
        address: String
    ): RawChainSnapshot
}

@Singleton
class BlockscoutEvmClient @Inject constructor(
    @OnChainClient private val client: HttpClient
) : EvmChainClient {

    override suspend fun fetchChainSnapshot(
        network: BlockchainNetwork,
        address: String
    ): RawChainSnapshot {
        val baseUrl = baseUrlFor(network)
            ?: return RawChainSnapshot(network, emptyList(), emptyList())

        return supervisorScope {
            val addressDeferred = async { fetchAddressInfo(baseUrl, network, address) }
            val tokensDeferred = async { fetchErc20Tokens(baseUrl, network, address) }
            val txDeferred = async { fetchRecentTransactions(baseUrl, network, address) }

            val nativeBalance = addressDeferred.await()
            val tokenHoldings = runCatching { tokensDeferred.await() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(emptyList())
            val transactions = runCatching { txDeferred.await() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(emptyList())

            val holdings = buildList {
                if (nativeBalance > 0.0) {
                    add(
                        RawChainHolding(
                            network = network,
                            contractAddress = null,
                            symbol = network.nativeSymbol,
                            name = network.nativeName,
                            quantity = nativeBalance,
                            isNative = true
                        )
                    )
                }
                addAll(tokenHoldings)
            }

            RawChainSnapshot(
                network = network,
                holdings = holdings,
                recentTransactions = transactions
            )
        }
    }

    private suspend fun fetchAddressInfo(
        baseUrl: String,
        network: BlockchainNetwork,
        address: String
    ): Double {
        return try {
            val body: JsonObject = client.get {
                url("$baseUrl/addresses/$address")
            }.body()
            val coinBalanceRaw = body["coin_balance"]?.jsonPrimitive?.contentOrNull
            weiToDecimal(coinBalanceRaw, 18)
        } catch (e: ClientRequestException) {
            when (e.response.status) {
                HttpStatusCode.NotFound -> 0.0
                HttpStatusCode.TooManyRequests -> throw OnChainRateLimitException(network)
                else -> throw e
            }
        }
    }

    private suspend fun fetchErc20Tokens(
        baseUrl: String,
        network: BlockchainNetwork,
        address: String
    ): List<RawChainHolding> {
        val body: JsonObject = try {
            client.get {
                url("$baseUrl/addresses/$address/tokens")
                parameter("type", "ERC-20")
            }.body()
        } catch (e: ClientRequestException) {
            when (e.response.status) {
                HttpStatusCode.NotFound -> return emptyList()
                HttpStatusCode.TooManyRequests -> throw OnChainRateLimitException(network)
                else -> throw e
            }
        }

        val items = body["items"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
        return items.mapNotNull { element ->
            parseTokenItem(network, element)
        }
    }

    private suspend fun fetchRecentTransactions(
        baseUrl: String,
        network: BlockchainNetwork,
        address: String
    ): List<RawChainTransaction> {
        val body: JsonObject = try {
            client.get {
                url("$baseUrl/addresses/$address/transactions")
            }.body()
        } catch (e: ClientRequestException) {
            when (e.response.status) {
                HttpStatusCode.NotFound -> return emptyList()
                HttpStatusCode.TooManyRequests -> throw OnChainRateLimitException(network)
                else -> throw e
            }
        }

        val items: JsonArray = body["items"]?.let { runCatching { it.jsonArray }.getOrNull() }
            ?: return emptyList()

        return items.take(MAX_RECENT_TRANSACTIONS).mapNotNull { element ->
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            val timestampStr = obj["timestamp"]?.jsonPrimitive?.contentOrNull
            val timestampMillis = timestampStr?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            val feeWei = obj["fee"]?.let { runCatching { it.jsonObject["value"]?.jsonPrimitive?.contentOrNull }.getOrNull() }
            val feeNative = weiToDecimal(feeWei, 18)
            RawChainTransaction(
                timestampMillis = timestampMillis,
                feeNativeAmount = feeNative
            )
        }
    }

    private fun parseTokenItem(
        network: BlockchainNetwork,
        element: JsonElement
    ): RawChainHolding? {
        val obj = runCatching { element.jsonObject }.getOrNull() ?: return null
        val tokenObj = obj["token"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: return null
        val type = tokenObj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (type.isNotEmpty() && !type.equals("ERC-20", ignoreCase = true)) {
            return null
        }

        val symbol = tokenObj["symbol"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val name = tokenObj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifEmpty { symbol }
        if (symbol.isEmpty() || symbol.length > MAX_SYMBOL_LENGTH) return null

        val decimals = tokenObj["decimals"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 18
        if (decimals !in 0..36) return null

        val rawValue = obj["value"]?.jsonPrimitive?.contentOrNull
        val quantity = weiToDecimal(rawValue, decimals)
        if (!quantity.isFinite() || quantity <= 0.0) return null

        val contractAddress = tokenObj["address"]?.jsonPrimitive?.contentOrNull
            ?: tokenObj["address_hash"]?.jsonPrimitive?.contentOrNull
        val iconUrl = tokenObj["icon_url"]?.jsonPrimitive?.contentOrNull.orEmpty()

        return RawChainHolding(
            network = network,
            contractAddress = contractAddress,
            symbol = symbol,
            name = name,
            imageUrl = iconUrl,
            quantity = quantity,
            isNative = false
        )
    }

    private fun weiToDecimal(raw: String?, decimals: Int): Double {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return 0.0
        return runCatching {
            BigDecimal(clean).movePointLeft(decimals).toDouble()
        }.getOrDefault(0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    }

    private fun baseUrlFor(network: BlockchainNetwork): String? = when (network) {
        BlockchainNetwork.ETHEREUM -> "https://eth.blockscout.com/api/v2"
        BlockchainNetwork.ARBITRUM -> "https://arbitrum.blockscout.com/api/v2"
        BlockchainNetwork.OPTIMISM -> "https://optimism.blockscout.com/api/v2"
        BlockchainNetwork.POLYGON -> "https://polygon.blockscout.com/api/v2"
        BlockchainNetwork.BASE -> "https://base.blockscout.com/api/v2"
        BlockchainNetwork.BNB_CHAIN -> "https://bsc.blockscout.com/api/v2"
        BlockchainNetwork.BITCOIN, BlockchainNetwork.SOLANA -> null
    }

    private companion object {
        const val MAX_RECENT_TRANSACTIONS = 30
        const val MAX_SYMBOL_LENGTH = 16
    }
}
