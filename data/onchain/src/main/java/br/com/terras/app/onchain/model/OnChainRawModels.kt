package br.com.terras.app.onchain.model

import br.com.terras.app.common.onchain.BlockchainNetwork
import java.util.Locale

data class RawChainHolding(
    val network: BlockchainNetwork,
    val contractAddress: String?,
    val symbol: String,
    val name: String,
    val imageUrl: String = "",
    val quantity: Double,
    val isNative: Boolean
)

data class RawChainTransaction(
    val timestampMillis: Long?,
    val feeNativeAmount: Double
)

data class RawChainSnapshot(
    val network: BlockchainNetwork,
    val holdings: List<RawChainHolding>,
    val recentTransactions: List<RawChainTransaction>
)

class OnChainRateLimitException(
    val network: BlockchainNetwork,
    message: String = "Rate limited (HTTP 429) on ${network.displayName}"
) : RuntimeException(message)

/**
 * Curated mapping from well-known ERC-20 / SPL contract addresses and verified ticker symbols
 * to canonical CoinGecko IDs so prices can be verified against CoinGecko without exposing
 * paid indexer API keys.
 */
object KnownOnChainTokenRegistry {

    private val CONTRACT_TO_COINGECKO_ID: Map<String, String> = mapOf(
        // Ethereum Mainnet
        "0xdac17f958d2ee523a2206206994597c13d831ec7" to "tether",
        "0xa0b86991c6218b36c1d19d4a2e9eb0ce3606eb48" to "usd-coin",
        "0x6b175474e89094c44da98b954eedeac495271d0f" to "dai",
        "0x2260fac5e5542a773aa44fbcfedf7c193bc2c599" to "wrapped-bitcoin",
        "0xc02aaa39b223fe8d0a0e5c4f27ead9083c756cc2" to "weth",
        "0x514910771af9ca656af840dff83e8264ecf986ca" to "chainlink",
        "0x1f9840a85d5af5bf1d1762f925bdaddc4201f984" to "uniswap",
        "0x7fc66500c84a76ad7e9c93437bfc5ac33e2ddae9" to "aave",
        "0xae7ab96520de3a18e5e111b5eaab095312d7fe84" to "staked-ether",
        "0x5a98fcbea516cf06857215779fd812ca3bef1b32" to "lido-dao",
        "0x6982508145454ce325ddbe47a25d4ec3d2311933" to "pepe",
        "0x95ad61b0a150d79219dcf64e1e6cc01f0b64c4ce" to "shiba-inu",
        // Arbitrum
        "0xaf88d065e77c8cc2239327c5edb3a432268e5831" to "usd-coin",
        "0xfd086bc7cd5c481dcc9c85ebe478a1c0b69fcbb9" to "tether",
        "0x912ce59144191c1204e64559fe8253a0e49e6548" to "arbitrum",
        "0x82af49447d8a07e3bd95bd0d56f35241523fbab1" to "weth",
        "0x2f2a2543b76a4166549f7aab2e75bef0aefc5b0f" to "wrapped-bitcoin",
        // Optimism
        "0x0b2c639c533813f4aa9d7837caf62653d097ff85" to "usd-coin",
        "0x94b008aa00579c1307b0ef2c499ad98a8ce58e58" to "tether",
        "0x4200000000000000000000000000000000000042" to "optimism",
        "0x4200000000000000000000000000000000000006" to "weth",
        // Polygon
        "0x3c499c542cef5e3811e1192ce70d8cc03d5c3359" to "usd-coin",
        "0xc2132d05d31c914a87c6611c10748aeb04b58e8f" to "tether",
        "0x7ceb23fd6bc0add59e62ac25578270cff1b9f619" to "weth",
        "0x1bfd67037b42cf73acf2047067bd4f2c47d9bfd6" to "wrapped-bitcoin",
        // Base
        "0x833589fcd6edb6e08f4c7c32d4f71b54bda02913" to "usd-coin",
        "0x50c5725949a6f0c72e6c4a641f24049a917db0cb" to "dai",
        "0x940181a94a35a4569e4529a3cdfb74e38fd98631" to "aerodrome-finance",
        // BNB Chain
        "0x55d398326f99059ff775485246999027b3197955" to "tether",
        "0x8ac76a51cc950d9822d68b83fe1ad97b32cd580d" to "usd-coin",
        "0x0e09fabb73bd3ade0a17ecc321fd13a19e81ce82" to "pancakeswap-token",
        // Solana SPL Mints
        "epjfwdd5aufqssqem2qn1xzybapc8g4weggkzwytdt1v" to "usd-coin",
        "es9vmfrzacermjfrf4h2fyd4kconky11mcce8benwnyb" to "tether",
        "jupyiwryjfskupiha7hker8vutaefosybkedznsdvcn" to "jupiter-exchange-solana",
        "4k3dyjzvzp8emzwuxbBCjEvwSkkk59S5iCNLY3QrkX6R".lowercase(Locale.US) to "raydium",
        "dezxaaz8z7prjnqzj4s4y6n1v3r9a3v3z6k4g2z9pump" to "bonk",
        "ekpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm".lowercase(Locale.US) to "dogwifcoin",
        "mSoLzYCxHdYgdzU16g5QSh3i5K3z3KZK7ytfqcJm7So".lowercase(Locale.US) to "msol",
        "j1toso1uCk3RLmjorhTtrVwY9HJ7X8V9yYac6Y7kGCPn".lowercase(Locale.US) to "jito-staked-sol"
    )

    private val VERIFIED_SYMBOL_TO_COINGECKO_ID: Map<String, String> = mapOf(
        "BTC" to "bitcoin",
        "WBTC" to "wrapped-bitcoin",
        "ETH" to "ethereum",
        "WETH" to "weth",
        "STETH" to "staked-ether",
        "WSTETH" to "wrapped-steth",
        "SOL" to "solana",
        "BNB" to "binancecoin",
        "WBNB" to "binancecoin",
        "POL" to "polygon-ecosystem-token",
        "MATIC" to "polygon-ecosystem-token",
        "ARB" to "arbitrum",
        "OP" to "optimism",
        "USDT" to "tether",
        "USDC" to "usd-coin",
        "USDC.E" to "usd-coin",
        "DAI" to "dai",
        "FDUSD" to "first-digital-usd",
        "PYUSD" to "paypal-usd",
        "USDE" to "ethena-usde",
        "LINK" to "chainlink",
        "UNI" to "uniswap",
        "AAVE" to "aave",
        "LDO" to "lido-dao",
        "MKR" to "maker",
        "PENDLE" to "pendle",
        "GMX" to "gmx",
        "CAKE" to "pancakeswap-token",
        "AERO" to "aerodrome-finance",
        "JUP" to "jupiter-exchange-solana",
        "RAY" to "raydium",
        "PEPE" to "pepe",
        "SHIB" to "shiba-inu",
        "DOGE" to "dogecoin",
        "BONK" to "bonk",
        "WIF" to "dogwifcoin"
    )

    private val SOLANA_MINT_METADATA: Map<String, Pair<String, String>> = mapOf(
        "epjfwdd5aufqssqem2qn1xzybapc8g4weggkzwytdt1v" to ("USDC" to "USD Coin"),
        "es9vmfrzacermjfrf4h2fyd4kconky11mcce8benwnyb" to ("USDT" to "Tether"),
        "jupyiwryjfskupiha7hker8vutaefosybkedznsdvcn" to ("JUP" to "Jupiter"),
        "4k3dyjzvzp8emzwuxbbcjevwskkk59s5icnly3qrkx6r" to ("RAY" to "Raydium"),
        "ekpqgsjtjmfqkz9kqansqyxrcf8fbopzlhyxdm65zcjm" to ("WIF" to "dogwifhat"),
        "msolzycxHdygdzu16g5qsh3i5k3z3kzk7ytfqcjm7so".lowercase(Locale.US) to ("mSOL" to "Marinade Staked SOL"),
        "j1toso1uck3rlmjorhttrvwy9hj7x8v9yyac6y7kgcpn" to ("JitoSOL" to "Jito Staked SOL")
    )

    fun resolveCoinGeckoId(
        network: BlockchainNetwork,
        contractAddress: String?,
        symbol: String,
        isNative: Boolean
    ): String? {
        if (isNative) return network.nativeCoinGeckoId
        val contractKey = contractAddress?.trim()?.lowercase(Locale.US)
        if (!contractKey.isNullOrEmpty()) {
            CONTRACT_TO_COINGECKO_ID[contractKey]?.let { return it }
        }
        val cleanSymbol = symbol.trim().uppercase(Locale.US)
        return VERIFIED_SYMBOL_TO_COINGECKO_ID[cleanSymbol]
    }

    fun resolveSolanaMintMetadata(mint: String): Pair<String, String>? =
        SOLANA_MINT_METADATA[mint.trim().lowercase(Locale.US)]
}
