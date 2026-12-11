package br.com.terras.app.onchain.client

import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.onchain.di.OnChainClient
import br.com.terras.app.onchain.model.KnownOnChainTokenRegistry
import br.com.terras.app.onchain.model.OnChainRateLimitException
import br.com.terras.app.onchain.model.RawChainHolding
import br.com.terras.app.onchain.model.RawChainSnapshot
import br.com.terras.app.onchain.model.RawChainTransaction
import br.com.terras.app.onchain.model.RawWhaleTransfer
import br.com.terras.app.onchain.model.RawWhaleWalletStatus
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
import kotlinx.coroutines.awaitAll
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

    suspend fun fetchRecentSolWhaleTransfers(
        monitoredAddresses: List<String>,
        minSol: Double
    ): List<RawWhaleTransfer> = emptyList()

    suspend fun fetchAddressSolOrSplStatus(
        address: String,
        mintAddress: String?
    ): RawWhaleWalletStatus = RawWhaleWalletStatus()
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

    override suspend fun fetchRecentSolWhaleTransfers(
        monitoredAddresses: List<String>,
        minSol: Double
    ): List<RawWhaleTransfer> = supervisorScope {
        val targetAddresses = monitoredAddresses.take(2)
        if (targetAddresses.isEmpty()) return@supervisorScope emptyList()

        val candidateSignatures = targetAddresses.map { addr ->
            async {
                runCatching { fetchRecentSignatureHashes(addr, limit = 4) }
                    .onFailure {
                        if (it is CancellationException) throw it
                        if (it is OnChainRateLimitException) throw it
                    }
                    .getOrDefault(emptyList())
            }
        }.awaitAll().flatten().distinct().take(6)

        if (candidateSignatures.isEmpty()) return@supervisorScope emptyList()

        candidateSignatures.map { sig ->
            async {
                runCatching { fetchSolTransferBySignature(sig, minSol) }
                    .onFailure {
                        if (it is CancellationException) throw it
                        if (it is OnChainRateLimitException) throw it
                    }
                    .getOrNull()
            }
        }.awaitAll()
            .filterNotNull()
            .sortedWith(
                compareByDescending<RawWhaleTransfer> { it.timestampMillis ?: Long.MIN_VALUE }
                    .thenByDescending { it.quantity }
            )
    }

    override suspend fun fetchAddressSolOrSplStatus(
        address: String,
        mintAddress: String?
    ): RawWhaleWalletStatus = supervisorScope {
        val balanceDeferred = async {
            runCatching {
                if (mintAddress.isNullOrBlank()) {
                    fetchSolBalance(address)
                } else {
                    fetchSplTokens(address)
                        .firstOrNull { it.contractAddress.equals(mintAddress, ignoreCase = true) }
                        ?.quantity ?: 0.0
                }
            }.onFailure { if (it is CancellationException) throw it }
                .getOrNull()
        }
        val sigDeferred = async {
            runCatching { fetchRecentSignatures(address).firstOrNull() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
        }
        RawWhaleWalletStatus(
            assetBalance = balanceDeferred.await(),
            lastActivityTimestampMillis = sigDeferred.await()?.timestampMillis
        )
    }

    private suspend fun fetchRecentSignatureHashes(address: String, limit: Int): List<String> {
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 4)
            put("method", "getSignaturesForAddress")
            put(
                "params",
                buildJsonArray {
                    add(JsonPrimitive(address))
                    add(buildJsonObject { put("limit", limit) })
                }
            )
        }
        val response = postRpc(payload)
        val arr = response["result"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
        return arr.mapNotNull { item ->
            runCatching { item.jsonObject["signature"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                ?.takeIf { it.isNotBlank() }
        }
    }

    private suspend fun fetchSolTransferBySignature(
        signature: String,
        minSol: Double
    ): RawWhaleTransfer? {
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 5)
            put("method", "getTransaction")
            put(
                "params",
                buildJsonArray {
                    add(JsonPrimitive(signature))
                    add(
                        buildJsonObject {
                            put("encoding", "jsonParsed")
                            put("maxSupportedTransactionVersion", 0)
                        }
                    )
                }
            )
        }
        val response = postRpc(payload)
        val result = response["result"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: return null
        val meta = result["meta"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: return null
        val preBalances = meta["preBalances"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null
        val postBalances = meta["postBalances"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null
        val accountKeys = result["transaction"]
            ?.let { runCatching { it.jsonObject["message"]?.jsonObject?.get("accountKeys")?.jsonArray }.getOrNull() }
            ?: return null

        val count = minOf(preBalances.size, postBalances.size, accountKeys.size)
        var maxOutAddress = ""
        var maxOutLamports = 0L
        var maxInAddress = ""
        var maxInLamports = 0L

        for (i in 0 until count) {
            val pre = preBalances[i].jsonPrimitive.longOrNull ?: continue
            val post = postBalances[i].jsonPrimitive.longOrNull ?: continue
            val delta = post - pre
            val keyEl = accountKeys[i]
            val pubkey = runCatching { keyEl.jsonObject["pubkey"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                ?: runCatching { keyEl.jsonPrimitive.contentOrNull }.getOrNull()
                ?: continue
            if (delta < 0 && -delta > maxOutLamports) {
                maxOutLamports = -delta
                maxOutAddress = pubkey
            } else if (delta > 0 && delta > maxInLamports) {
                maxInLamports = delta
                maxInAddress = pubkey
            }
        }

        val movedLamports = minOf(maxOutLamports, maxInLamports).takeIf { it > 0L }
            ?: maxOf(maxOutLamports, maxInLamports)
        val movedSol = movedLamports.toDouble() / LAMPORTS_PER_SOL
        if (!movedSol.isFinite() || movedSol < minSol) return null

        val blockTimeSeconds = result["blockTime"]?.jsonPrimitive?.longOrNull
        return RawWhaleTransfer(
            txHash = signature,
            network = BlockchainNetwork.SOLANA,
            quantity = movedSol,
            fromAddress = maxOutAddress,
            toAddress = maxInAddress,
            timestampMillis = blockTimeSeconds?.times(1000L),
            isConfirmed = true
        )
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
