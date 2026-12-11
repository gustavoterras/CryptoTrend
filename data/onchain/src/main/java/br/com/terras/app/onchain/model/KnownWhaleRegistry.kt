package br.com.terras.app.onchain.model

import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.CoinPlatformContract
import br.com.terras.app.common.onchain.WalletAddressValidator
import br.com.terras.app.common.onchain.WalletNetworkFamily
import br.com.terras.app.common.onchain.WhaleDirection
import br.com.terras.app.common.onchain.WhaleWalletCategory
import java.util.Locale

data class KnownWhaleEntity(
    val address: String,
    val label: String,
    val network: BlockchainNetwork,
    val category: WhaleWalletCategory
)

data class WhaleTargetNetwork(
    val network: BlockchainNetwork,
    val contractAddress: String?,
    val isNative: Boolean
)

data class ClassifiedWhaleTransfer(
    val direction: WhaleDirection,
    val fromLabel: String?,
    val toLabel: String?
)

/**
 * Curated public registry of well-known exchange cold/hot wallets, protocol treasuries,
 * and automatic CoinGecko platform-to-Blockscout/Mempool/Solana network resolution.
 *
 * Uses strictly public on-chain addresses and explorer metadata tags to classify
 * Exchange Inflows vs. Outflows without any paid API keys.
 */
object KnownWhaleRegistry {

    private val BITCOIN_WHALES: List<KnownWhaleEntity> = listOf(
        KnownWhaleEntity(
            address = "34xp4vRoCGJym3xR7yCVPFHoCNxv4Twseo",
            label = "Binance Cold Wallet",
            network = BlockchainNetwork.BITCOIN,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "bc1qgdjqv0av3q56jvd82tkdjpy7gdp9ut8tlqmgrpmv24sq90ecnvqqjwvw97",
            label = "Bitfinex Cold Wallet",
            network = BlockchainNetwork.BITCOIN,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "bc1ql49ydapnjafl5t2cp9zqpjwe6pdgmxy98859v2",
            label = "Robinhood Cold Wallet",
            network = BlockchainNetwork.BITCOIN,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "3M219KR5vEneNb47ewrPfWyb5jQ2DjxRP6",
            label = "Binance Cold Wallet 2",
            network = BlockchainNetwork.BITCOIN,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "bc1qjasf9z3h7w3jspkhtmpwpyvv6pa6vt4oullm0n",
            label = "OKX Cold Wallet",
            network = BlockchainNetwork.BITCOIN,
            category = WhaleWalletCategory.EXCHANGE
        )
    )

    private val EVM_WHALES: List<KnownWhaleEntity> = listOf(
        KnownWhaleEntity(
            address = "0x28c6c06298d514db089934071355e5743bf21d60",
            label = "Binance 14",
            network = BlockchainNetwork.ETHEREUM,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "0xf977814e90da44bfa03b6295a0616a897441acec",
            label = "Binance 8",
            network = BlockchainNetwork.ETHEREUM,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "0xa9d1e08c7793af67e9d92fe308d5697fb81d3e43",
            label = "Coinbase 10",
            network = BlockchainNetwork.ETHEREUM,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "0x267be1c1d684f78cb4f6a176c4911b741e4ffdc0",
            label = "Kraken 4",
            network = BlockchainNetwork.ETHEREUM,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "0x6cc5f688a315f3dc28a7781717a9a798a59fda7b",
            label = "OKX 1",
            network = BlockchainNetwork.ETHEREUM,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "0xf89d7b9c864f589bbf53a82105107622b35eaa40",
            label = "Bybit Hot Wallet",
            network = BlockchainNetwork.ETHEREUM,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "0xd8da6bf26964af9d7eed9e03e53415d37aa96045",
            label = "vitalik.eth",
            network = BlockchainNetwork.ETHEREUM,
            category = WhaleWalletCategory.TREASURY
        )
    )

    private val SOLANA_WHALES: List<KnownWhaleEntity> = listOf(
        KnownWhaleEntity(
            address = "5tzFkiKscXHK5ZXCGbXZxdw7gTjjD1mBwuoFbhUvuAi9",
            label = "Binance Hot Wallet",
            network = BlockchainNetwork.SOLANA,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "9WzDXwBbmkg8ZTbNMqUxvQRAyrZzDsGYdLVL9zYtAWWM",
            label = "Binance Cold 2",
            network = BlockchainNetwork.SOLANA,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "H8sMJSCQxfKiFTCfDR3DUMLPwcRbM61LGFJ8N4dK3WjS",
            label = "Coinbase Prime",
            network = BlockchainNetwork.SOLANA,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "FWznbcNXWQuHTawe9RxvQ2LdCENssh12dsznf4RiouN5",
            label = "Kraken Hot Wallet",
            network = BlockchainNetwork.SOLANA,
            category = WhaleWalletCategory.EXCHANGE
        ),
        KnownWhaleEntity(
            address = "5VCwKtCXgCJ6kit5FybXjvriW3xELsFDhYrPSqtJNmcD",
            label = "OKX Hot Wallet",
            network = BlockchainNetwork.SOLANA,
            category = WhaleWalletCategory.EXCHANGE
        )
    )

    private val ALL_KNOWN_BY_KEY: Map<String, KnownWhaleEntity> = buildMap {
        (BITCOIN_WHALES + EVM_WHALES + SOLANA_WHALES).forEach { entity ->
            put(normalizeLookupKey(entity.address, entity.network.family), entity)
        }
    }

    private val EXCHANGE_KEYWORDS = listOf(
        "binance", "coinbase", "kraken", "okx", "okex", "bybit", "bitfinex",
        "kucoin", "gate.io", "gateio", "huobi", "htx", "gemini", "bitstamp",
        "robinhood", "crypto.com", "upbit", "bithumb", "mexc", "bitget",
        "deribit", "cex", "exchange"
    )

    private val COINGECKO_NATIVE_MAP: Map<String, BlockchainNetwork> = mapOf(
        "bitcoin" to BlockchainNetwork.BITCOIN,
        "ethereum" to BlockchainNetwork.ETHEREUM,
        "solana" to BlockchainNetwork.SOLANA,
        "binancecoin" to BlockchainNetwork.BNB_CHAIN,
        "polygon-ecosystem-token" to BlockchainNetwork.POLYGON,
        "matic-network" to BlockchainNetwork.POLYGON
    )

    // Curated fallback contracts when CoinGecko platforms metadata is omitted
    private val KNOWN_COINGECKO_CONTRACTS: Map<String, List<WhaleTargetNetwork>> = mapOf(
        "tether" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.ETHEREUM, "0xdac17f958d2ee523a2206206994597c13d831ec7", false),
            WhaleTargetNetwork(BlockchainNetwork.ARBITRUM, "0xfd086bc7cd5c481dcc9c85ebe478a1c0b69fcbb9", false)
        ),
        "usd-coin" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.ETHEREUM, "0xa0b86991c6218b36c1d19d4a2e9eb0ce3606eb48", false),
            WhaleTargetNetwork(BlockchainNetwork.BASE, "0x833589fcd6edb6e08f4c7c32d4f71b54bda02913", false)
        ),
        "wrapped-bitcoin" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.ETHEREUM, "0x2260fac5e5542a773aa44fbcfedf7c193bc2c599", false)
        ),
        "chainlink" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.ETHEREUM, "0x514910771af9ca656af840dff83e8264ecf986ca", false)
        ),
        "uniswap" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.ETHEREUM, "0x1f9840a85d5af5bf1d1762f925bdaddc4201f984", false)
        ),
        "aave" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.ETHEREUM, "0x7fc66500c84a76ad7e9c93437bfc5ac33e2ddae9", false)
        ),
        "pepe" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.ETHEREUM, "0x6982508145454ce325ddbe47a25d4ec3d2311933", false)
        ),
        "shiba-inu" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.ETHEREUM, "0x95ad61b0a150d79219dcf64e1e6cc01f0b64c4ce", false)
        ),
        "arbitrum" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.ARBITRUM, "0x912ce59144191c1204e64559fe8253a0e49e6548", false),
            WhaleTargetNetwork(BlockchainNetwork.ETHEREUM, "0xb50721bcf8d664c30412cfbc6cf7a15145234ad1", false)
        ),
        "optimism" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.OPTIMISM, "0x4200000000000000000000000000000000000042", false)
        ),
        "lido-dao" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.ETHEREUM, "0x5a98fcbea516cf06857215779fd812ca3bef1b32", false)
        ),
        "staked-ether" to listOf(
            WhaleTargetNetwork(BlockchainNetwork.ETHEREUM, "0xae7ab96520de3a18e5e111b5eaab095312d7fe84", false)
        )
    )

    fun resolveTargets(
        coinId: String,
        coinSymbol: String,
        platforms: List<CoinPlatformContract>
    ): List<WhaleTargetNetwork> {
        val cleanId = coinId.trim().lowercase(Locale.US)
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        val resolved = LinkedHashMap<BlockchainNetwork, WhaleTargetNetwork>()

        // 1. Direct native asset match
        val nativeNetwork = COINGECKO_NATIVE_MAP[cleanId] ?: when (cleanSymbol) {
            "BTC" -> BlockchainNetwork.BITCOIN
            "ETH" -> BlockchainNetwork.ETHEREUM
            "SOL" -> BlockchainNetwork.SOLANA
            "BNB" -> BlockchainNetwork.BNB_CHAIN
            "POL", "MATIC" -> BlockchainNetwork.POLYGON
            else -> null
        }
        if (nativeNetwork != null) {
            resolved[nativeNetwork] = WhaleTargetNetwork(
                network = nativeNetwork,
                contractAddress = null,
                isNative = true
            )
            // For ETH, also monitor Arbitrum & Base L2s for native ETH whale moves
            if (nativeNetwork == BlockchainNetwork.ETHEREUM) {
                resolved[BlockchainNetwork.ARBITRUM] = WhaleTargetNetwork(
                    network = BlockchainNetwork.ARBITRUM,
                    contractAddress = null,
                    isNative = true
                )
                resolved[BlockchainNetwork.BASE] = WhaleTargetNetwork(
                    network = BlockchainNetwork.BASE,
                    contractAddress = null,
                    isNative = true
                )
            }
        }

        // 2. Map CoinGecko platform contract metadata to supported networks
        for (platform in platforms) {
            val contract = platform.contractAddress.trim()
            if (contract.isEmpty()) continue
            val mappedNetwork = mapPlatformNameToNetwork(platform.networkName) ?: continue
            if (!resolved.containsKey(mappedNetwork)) {
                resolved[mappedNetwork] = WhaleTargetNetwork(
                    network = mappedNetwork,
                    contractAddress = contract,
                    isNative = false
                )
            }
        }

        // 3. Fallback to curated contracts if still empty
        if (resolved.isEmpty()) {
            KNOWN_COINGECKO_CONTRACTS[cleanId].orEmpty().forEach { target ->
                resolved.putIfAbsent(target.network, target)
            }
        }

        // Prioritize Ethereum/Bitcoin/Solana first and cap to 3 networks to respect public rate limits
        val priorityOrder = listOf(
            BlockchainNetwork.BITCOIN,
            BlockchainNetwork.ETHEREUM,
            BlockchainNetwork.SOLANA,
            BlockchainNetwork.ARBITRUM,
            BlockchainNetwork.BASE,
            BlockchainNetwork.OPTIMISM,
            BlockchainNetwork.POLYGON,
            BlockchainNetwork.BNB_CHAIN
        )
        return resolved.values
            .sortedBy { target -> priorityOrder.indexOf(target.network).let { if (it < 0) 99 else it } }
            .take(3)
    }

    fun mapPlatformNameToNetwork(rawName: String): BlockchainNetwork? {
        val normalized = rawName.trim().lowercase(Locale.US)
        return when {
            normalized == "ethereum" || normalized.startsWith("ethereum ") -> BlockchainNetwork.ETHEREUM
            normalized.contains("arbitrum") -> BlockchainNetwork.ARBITRUM
            normalized.contains("optimis") -> BlockchainNetwork.OPTIMISM
            normalized.contains("polygon") || normalized == "matic" -> BlockchainNetwork.POLYGON
            normalized == "base" || normalized.startsWith("base ") -> BlockchainNetwork.BASE
            normalized.contains("binance") || normalized == "bsc" || normalized.contains("bnb") ->
                BlockchainNetwork.BNB_CHAIN
            normalized.contains("solana") -> BlockchainNetwork.SOLANA
            normalized == "bitcoin" -> BlockchainNetwork.BITCOIN
            else -> null
        }
    }

    fun predefinedWalletsFor(
        supportedNetworks: List<BlockchainNetwork>
    ): List<KnownWhaleEntity> {
        val result = mutableListOf<KnownWhaleEntity>()
        val families = supportedNetworks.map { it.family }.distinct()
        if (WalletNetworkFamily.BITCOIN in families) {
            result.addAll(BITCOIN_WHALES.take(4))
        }
        if (WalletNetworkFamily.EVM in families) {
            val primaryEvm = supportedNetworks.firstOrNull { it.family == WalletNetworkFamily.EVM }
                ?: BlockchainNetwork.ETHEREUM
            result.addAll(
                EVM_WHALES.take(4).map { entity ->
                    if (entity.network == primaryEvm) entity else entity.copy(network = primaryEvm)
                }
            )
        }
        if (WalletNetworkFamily.SOLANA in families) {
            result.addAll(SOLANA_WHALES.take(4))
        }
        return result.distinctBy { "${it.network.name}:${it.address.lowercase(Locale.US)}" }.take(5)
    }

    fun monitoredExchangeAddressesFor(network: BlockchainNetwork): List<String> = when (network.family) {
        WalletNetworkFamily.BITCOIN -> BITCOIN_WHALES.filter { it.category == WhaleWalletCategory.EXCHANGE }.map { it.address }
        WalletNetworkFamily.EVM -> EVM_WHALES.filter { it.category == WhaleWalletCategory.EXCHANGE }.map { it.address }
        WalletNetworkFamily.SOLANA -> SOLANA_WHALES.filter { it.category == WhaleWalletCategory.EXCHANGE }.map { it.address }
    }

    fun lookupKnownEntity(address: String, network: BlockchainNetwork): KnownWhaleEntity? {
        if (address.isBlank()) return null
        return ALL_KNOWN_BY_KEY[normalizeLookupKey(address, network.family)]
    }

    fun classifyTransfer(
        network: BlockchainNetwork,
        fromAddress: String,
        fromExplorerName: String?,
        fromExplorerTags: List<String>,
        toAddress: String,
        toExplorerName: String?,
        toExplorerTags: List<String>
    ): ClassifiedWhaleTransfer {
        val fromKnown = lookupKnownEntity(fromAddress, network)
        val toKnown = lookupKnownEntity(toAddress, network)

        val fromIsExchange = (fromKnown?.category == WhaleWalletCategory.EXCHANGE) ||
            matchesExchangeMetadata(fromExplorerName, fromExplorerTags)
        val toIsExchange = (toKnown?.category == WhaleWalletCategory.EXCHANGE) ||
            matchesExchangeMetadata(toExplorerName, toExplorerTags)

        val resolvedFromLabel = fromKnown?.label
            ?: fromExplorerTags.firstOrNull { it.isNotBlank() }
            ?: fromExplorerName?.trim()?.takeIf { it.isNotBlank() }

        val resolvedToLabel = toKnown?.label
            ?: toExplorerTags.firstOrNull { it.isNotBlank() }
            ?: toExplorerName?.trim()?.takeIf { it.isNotBlank() }

        val direction = when {
            toIsExchange && !fromIsExchange -> WhaleDirection.EXCHANGE_INFLOW
            fromIsExchange && !toIsExchange -> WhaleDirection.EXCHANGE_OUTFLOW
            fromAddress.isNotBlank() && toAddress.isNotBlank() -> WhaleDirection.WHALE_TO_WHALE
            else -> WhaleDirection.UNKNOWN
        }

        return ClassifiedWhaleTransfer(
            direction = direction,
            fromLabel = resolvedFromLabel,
            toLabel = resolvedToLabel
        )
    }

    fun displayAddressOrLabel(address: String, label: String?): String {
        val cleanLabel = label?.trim().orEmpty()
        if (cleanLabel.isNotEmpty()) return cleanLabel
        return if (address.isNotBlank()) WalletAddressValidator.maskAddress(address) else "Unknown"
    }

    private fun matchesExchangeMetadata(name: String?, tags: List<String>): Boolean {
        val combined = buildString {
            if (!name.isNullOrBlank()) append(name.lowercase(Locale.US)).append(' ')
            tags.forEach { append(it.lowercase(Locale.US)).append(' ') }
        }
        if (combined.isBlank()) return false
        return EXCHANGE_KEYWORDS.any { keyword -> combined.contains(keyword) }
    }

    private fun normalizeLookupKey(address: String, family: WalletNetworkFamily): String {
        val clean = address.trim()
        return when (family) {
            WalletNetworkFamily.EVM -> "EVM:${clean.lowercase(Locale.US)}"
            WalletNetworkFamily.BITCOIN -> "BTC:${if (clean.startsWith("BC1", ignoreCase = true)) clean.lowercase(Locale.US) else clean}"
            WalletNetworkFamily.SOLANA -> "SOL:$clean"
        }
    }
}
