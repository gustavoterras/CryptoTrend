package br.com.terras.app.onchain.client

import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.onchain.di.OnChainClient
import br.com.terras.app.onchain.model.KnownOnChainTokenRegistry
import br.com.terras.app.onchain.model.OnChainRateLimitException
import br.com.terras.app.onchain.model.RawChainHolding
import br.com.terras.app.onchain.model.RawChainSnapshot
import br.com.terras.app.onchain.model.RawChainTransaction
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

interface SolanaChainClient {
    suspend fun fetchSolanaSnapshot(address: String): RawChainSnapshot
}

@Singleton
class SolanaRpcClient @Inject constructor(
    @OnChainClient private val client: HttpClient
) : SolanaChainClient {

    override suspend fun fetchSolanaSnapshot(address: String): RawChainSnapshot {
        return supervisorScope {
            val solBalanceDeferred = async { fetchSolBalance(address) }
            val splTokensDeferred = async { fetchSplTokens(address) }
            val recentTxsDeferred = async { fetchRecentSignatures(address) }

            val solBalance = solBalanceDeferred.await()
            val splHoldings = runCatching { splTokensDeferred.await() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(emptyList())
            val transactions = runCatching { recentTxsDeferred.await() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(emptyList())

            val holdings = buildList {
                if (solBalance > 0.0) {
                    add(
                        RawChainHolding(
                            network = BlockchainNetwork.SOLANA,
                            contractAddress = null,
                            symbol = BlockchainNetwork.SOLANA.nativeSymbol,
                            name = BlockchainNetwork.SOLANA.nativeName,
                            quantity = solBalance,
                            isNative = true
                        )
                    )
                }
                addAll(splHoldings)
            }

            RawChainSnapshot(
                network = BlockchainNetwork.SOLANA,
                holdings = holdings,
                recentTransactions = transactions
            )
        }
    }

    private suspend fun fetchSolBalance(address: String): Double {
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", "getBalance")
            put("params", buildJsonArray { add(JsonPrimitive(address)) })
        }
        val response = postRpc(payload)
        val lamports = response["result"]
            ?.let { runCatching { it.jsonObject["value"]?.jsonPrimitive?.longOrNull }.getOrNull() }
            ?: 0L
        return lamports.coerceAtLeast(0L).toDouble() / LAMPORTS_PER_SOL
    }

    private suspend fun fetchSplTokens(address: String): List<RawChainHolding> {
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 2)
            put("method", "getTokenAccountsByOwner")
            put(
                "params",
                buildJsonArray {
                    add(JsonPrimitive(address))
                    add(buildJsonObject { put("programId", SPL_TOKEN_PROGRAM_ID) })
                    add(buildJsonObject { put("encoding", "jsonParsed") })
                }
            )
        }
        val response = postRpc(payload)
        val accounts: JsonArray = response["result"]
            ?.let { runCatching { it.jsonObject["value"]?.jsonArray }.getOrNull() }
            ?: return emptyList()

        return accounts.mapNotNull { entry ->
            val info = runCatching {
                entry.jsonObject["account"]?.jsonObject
                    ?.get("data")?.jsonObject
                    ?.get("parsed")?.jsonObject
                    ?.get("info")?.jsonObject
            }.getOrNull() ?: return@mapNotNull null

            val mint = info["mint"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (mint.isEmpty()) return@mapNotNull null

            val uiAmount = runCatching {
                info["tokenAmount"]?.jsonObject?.get("uiAmount")?.jsonPrimitive?.doubleOrNull
            }.getOrNull() ?: 0.0
            if (!uiAmount.isFinite() || uiAmount <= 0.0) return@mapNotNull null

            val meta = KnownOnChainTokenRegistry.resolveSolanaMintMetadata(mint)
            val symbol = meta?.first ?: return@mapNotNull null
            val name = meta.second

            RawChainHolding(
                network = BlockchainNetwork.SOLANA,
                contractAddress = mint,
                symbol = symbol,
                name = name,
                quantity = uiAmount,
                isNative = false
            )
        }
    }

    private suspend fun fetchRecentSignatures(address: String): List<RawChainTransaction> {
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 3)
            put("method", "getSignaturesForAddress")
            put(
                "params",
                buildJsonArray {
                    add(JsonPrimitive(address))
                    add(buildJsonObject { put("limit", MAX_RECENT_TRANSACTIONS) })
                }
            )
        }
        val response = postRpc(payload)
        val signatures = response["result"]
            ?.let { runCatching { it.jsonArray }.getOrNull() }
            ?: return emptyList()

        return signatures.take(MAX_RECENT_TRANSACTIONS).mapNotNull { item ->
            val obj = runCatching { item.jsonObject }.getOrNull() ?: return@mapNotNull null
            val blockTimeSeconds = obj["blockTime"]?.jsonPrimitive?.longOrNull
            RawChainTransaction(
                timestampMillis = blockTimeSeconds?.times(1000L),
                feeNativeAmount = ESTIMATED_BASE_FEE_SOL
            )
        }
    }

    private suspend fun postRpc(payload: JsonObject): JsonObject {
        return try {
            client.post {
                url(SOLANA_MAINNET_RPC_URL)
                contentType(ContentType.Application.Json)
                setBody(payload)
            }.body()
        } catch (e: ClientRequestException) {
            if (e.response.status == HttpStatusCode.TooManyRequests) {
                throw OnChainRateLimitException(BlockchainNetwork.SOLANA)
            }
            throw e
        }
    }

    private companion object {
        const val SOLANA_MAINNET_RPC_URL = "https://api.mainnet-beta.solana.com"
        const val SPL_TOKEN_PROGRAM_ID = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA"
        const val LAMPORTS_PER_SOL = 1_000_000_000.0
        const val ESTIMATED_BASE_FEE_SOL = 0.000005
        const val MAX_RECENT_TRANSACTIONS = 30
    }
}
