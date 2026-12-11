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
import io.ktor.client.request.parameter
import io.ktor.client.request.url
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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

    suspend fun fetchRecentTokenWhaleTransfers(
        network: BlockchainNetwork,
        contractAddress: String,
        minQuantity: Double
    ): List<RawWhaleTransfer> = emptyList()

    suspend fun fetchRecentNativeWhaleTransfers(
        network: BlockchainNetwork,
        minNativeAmount: Double,
        monitoredAddresses: List<String> = emptyList()
    ): List<RawWhaleTransfer> = emptyList()

    suspend fun fetchAddressAssetStatus(
        network: BlockchainNetwork,
        address: String,
        contractAddress: String?
    ): RawWhaleWalletStatus = RawWhaleWalletStatus()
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

    override suspend fun fetchRecentTokenWhaleTransfers(
        network: BlockchainNetwork,
        contractAddress: String,
        minQuantity: Double
    ): List<RawWhaleTransfer> {
        val baseUrl = baseUrlFor(network) ?: return emptyList()
        val body: JsonObject = try {
            client.get {
                url("$baseUrl/tokens/$contractAddress/transfers")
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
            parseBlockscoutTokenTransfer(network, element, minQuantity)
        }.take(MAX_WHALE_TRANSFERS)
    }

    override suspend fun fetchRecentNativeWhaleTransfers(
        network: BlockchainNetwork,
        minNativeAmount: Double,
        monitoredAddresses: List<String>
    ): List<RawWhaleTransfer> = supervisorScope {
        val baseUrl = baseUrlFor(network) ?: return@supervisorScope emptyList()

        val globalDeferred = async {
            val body: JsonObject = try {
                client.get { url("$baseUrl/transactions") }.body()
            } catch (e: ClientRequestException) {
                if (e.response.status == HttpStatusCode.TooManyRequests) {
                    throw OnChainRateLimitException(network)
                }
                return@async emptyList()
            }
            val items = body["items"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return@async emptyList()
            items.mapNotNull { parseBlockscoutNativeTx(network, it, minNativeAmount) }
        }

        val exchangeDeferred = async {
            monitoredAddresses.take(2).map { address ->
                async {
                    runCatching {
                        val body: JsonObject = client.get {
                            url("$baseUrl/addresses/$address/transactions")
                        }.body()
                        val items = body["items"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return@runCatching emptyList()
                        items.mapNotNull { parseBlockscoutNativeTx(network, it, minNativeAmount) }
                    }.onFailure { if (it is CancellationException) throw it }
                        .getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }

        (globalDeferred.await() + exchangeDeferred.await())
            .distinctBy { it.txHash }
            .sortedWith(
                compareByDescending<RawWhaleTransfer> { it.timestampMillis ?: Long.MIN_VALUE }
                    .thenByDescending { it.quantity }
            )
            .take(MAX_WHALE_TRANSFERS)
    }

    override suspend fun fetchAddressAssetStatus(
        network: BlockchainNetwork,
        address: String,
        contractAddress: String?
    ): RawWhaleWalletStatus = supervisorScope {
        val baseUrl = baseUrlFor(network) ?: return@supervisorScope RawWhaleWalletStatus()

        if (contractAddress.isNullOrBlank()) {
            val balDeferred = async {
                runCatching { fetchAddressInfo(baseUrl, network, address) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrNull()
            }
            val lastTxDeferred = async {
                runCatching {
                    val body: JsonObject = client.get {
                        url("$baseUrl/addresses/$address/transactions")
                    }.body()
                    val items = body["items"]?.let { runCatching { it.jsonArray }.getOrNull() }
                    items?.firstOrNull()?.let { parseBlockscoutNativeTx(network, it, minNativeAmount = 0.0) }
                }.onFailure { if (it is CancellationException) throw it }
                    .getOrNull()
            }
            val lastTx = lastTxDeferred.await()
            RawWhaleWalletStatus(
                assetBalance = balDeferred.await(),
                lastActivityTimestampMillis = lastTx?.timestampMillis,
                lastActivityQuantity = lastTx?.quantity?.takeIf { it > 0.0 },
                isLastActivityIncoming = lastTx?.let { it.toAddress.equals(address, ignoreCase = true) }
            )
        } else {
            val tokensDeferred = async {
                runCatching { fetchErc20Tokens(baseUrl, network, address) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrDefault(emptyList())
            }
            val lastTransferDeferred = async {
                runCatching {
                    val body: JsonObject = client.get {
                        url("$baseUrl/addresses/$address/token-transfers")
                        parameter("token", contractAddress)
                    }.body()
                    val items = body["items"]?.let { runCatching { it.jsonArray }.getOrNull() }
                    items?.firstOrNull()?.let { parseBlockscoutTokenTransfer(network, it, minQuantity = 0.0) }
                }.onFailure { if (it is CancellationException) throw it }
                    .getOrNull()
            }
            val matchingToken = tokensDeferred.await().firstOrNull {
                it.contractAddress.equals(contractAddress, ignoreCase = true)
            }
            val lastTransfer = lastTransferDeferred.await()
            RawWhaleWalletStatus(
                assetBalance = matchingToken?.quantity ?: 0.0,
                lastActivityTimestampMillis = lastTransfer?.timestampMillis,
                lastActivityQuantity = lastTransfer?.quantity?.takeIf { it > 0.0 },
                isLastActivityIncoming = lastTransfer?.let { it.toAddress.equals(address, ignoreCase = true) }
            )
        }
    }

    private fun parseBlockscoutTokenTransfer(
        network: BlockchainNetwork,
        element: JsonElement,
        minQuantity: Double
    ): RawWhaleTransfer? {
        val obj = runCatching { element.jsonObject }.getOrNull() ?: return null
        val txHash = obj["transaction_hash"]?.jsonPrimitive?.contentOrNull
            ?: obj["tx_hash"]?.jsonPrimitive?.contentOrNull
            ?: return null
        val totalObj = obj["total"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: return null
        val decimals = totalObj["decimals"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 18
        if (decimals !in 0..36) return null
        val quantity = weiToDecimal(totalObj["value"]?.jsonPrimitive?.contentOrNull, decimals)
        if (!quantity.isFinite() || quantity <= 0.0 || quantity < minQuantity) return null

        val fromMeta = parseBlockscoutAddressMeta(obj["from"])
        val toMeta = parseBlockscoutAddressMeta(obj["to"])
        val timestampMillis = obj["timestamp"]?.jsonPrimitive?.contentOrNull
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }

        return RawWhaleTransfer(
            txHash = txHash,
            network = network,
            quantity = quantity,
            fromAddress = fromMeta.hash,
            fromExplorerName = fromMeta.name,
            fromExplorerTags = fromMeta.tags,
            toAddress = toMeta.hash,
            toExplorerName = toMeta.name,
            toExplorerTags = toMeta.tags,
            timestampMillis = timestampMillis,
            isConfirmed = true
        )
    }

    private fun parseBlockscoutNativeTx(
        network: BlockchainNetwork,
        element: JsonElement,
        minNativeAmount: Double
    ): RawWhaleTransfer? {
        val obj = runCatching { element.jsonObject }.getOrNull() ?: return null
        val txHash = obj["hash"]?.jsonPrimitive?.contentOrNull ?: return null
        val quantity = weiToDecimal(obj["value"]?.jsonPrimitive?.contentOrNull, 18)
        if (!quantity.isFinite() || quantity < minNativeAmount) return null
        if (minNativeAmount > 0.0 && quantity <= 0.0) return null

        val fromMeta = parseBlockscoutAddressMeta(obj["from"])
        val toMeta = parseBlockscoutAddressMeta(obj["to"])
        val timestampMillis = obj["timestamp"]?.jsonPrimitive?.contentOrNull
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }

        return RawWhaleTransfer(
            txHash = txHash,
            network = network,
            quantity = quantity,
            fromAddress = fromMeta.hash,
            fromExplorerName = fromMeta.name,
            fromExplorerTags = fromMeta.tags,
            toAddress = toMeta.hash,
            toExplorerName = toMeta.name,
            toExplorerTags = toMeta.tags,
            timestampMillis = timestampMillis,
            isConfirmed = true
        )
    }

    private data class BlockscoutAddressMeta(
        val hash: String,
        val name: String?,
        val tags: List<String>
    )

    private fun parseBlockscoutAddressMeta(element: JsonElement?): BlockscoutAddressMeta {
        val obj = element?.let { runCatching { it.jsonObject }.getOrNull() }
            ?: return BlockscoutAddressMeta("", null, emptyList())
        val hash = obj["hash"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        val tags = buildList {
            obj["public_tags"]?.let { runCatching { it.jsonArray }.getOrNull() }?.forEach { tagEl ->
                val tagObj = runCatching { tagEl.jsonObject }.getOrNull()
                val displayName = tagObj?.get("display_name")?.jsonPrimitive?.contentOrNull
                    ?: tagObj?.get("name")?.jsonPrimitive?.contentOrNull
                    ?: runCatching { tagEl.jsonPrimitive.contentOrNull }.getOrNull()
                if (!displayName.isNullOrBlank()) add(displayName.trim())
            }
            obj["metadata"]?.let { runCatching { it.jsonObject["tags"]?.jsonArray }.getOrNull() }?.forEach { tagEl ->
                val tagObj = runCatching { tagEl.jsonObject }.getOrNull()
                val tagName = tagObj?.get("name")?.jsonPrimitive?.contentOrNull
                if (!tagName.isNullOrBlank()) add(tagName.trim())
            }
        }
        return BlockscoutAddressMeta(hash = hash, name = name, tags = tags)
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
        const val MAX_WHALE_TRANSFERS = 25
        const val MAX_SYMBOL_LENGTH = 16
    }
}
