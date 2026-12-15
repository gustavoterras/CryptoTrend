package br.com.terras.app.coins.list.domain

import br.com.terras.app.coins.list.data.model.CoinsResponse
import br.com.terras.app.coins.list.data.model.GlobalMarketResponse
import br.com.terras.app.coins.list.data.model.RwaDetailResponse
import br.com.terras.app.coins.list.data.model.RwaMarketResponse
import br.com.terras.app.coins.list.data.model.TrendingCoinsResponse
import br.com.terras.app.coins.list.domain.model.CoinVO
import br.com.terras.app.coins.list.domain.model.FearAndGreedSentiment
import br.com.terras.app.coins.list.domain.model.GlobalMarketVO
import br.com.terras.app.coins.list.domain.model.RwaDetailVO
import br.com.terras.app.coins.list.domain.model.RwaTokenVO
import br.com.terras.app.coins.list.domain.model.RwaVO
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.downsampleSparkline
import br.com.terras.app.common.formatCompactCount
import br.com.terras.app.common.formatCompactMoney
import br.com.terras.app.common.formatDominancePercentage
import br.com.terras.app.common.formatMoney
import br.com.terras.app.common.formatPercentage
import br.com.terras.app.common.formatShortMoney
import br.com.terras.app.common.localeForVsCurrency
import br.com.terras.app.dsm.ui.component.TrendColor
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

data class CurrencyDisplayConfig(
    val vsCurrency: String = "usd",
    val fxRateFromUsd: Double = 1.0,
    val locale: Locale = Locale.US
) {
    companion object {
        val USD = CurrencyDisplayConfig(
            vsCurrency = "usd",
            fxRateFromUsd = 1.0,
            locale = Locale.US
        )
    }
}

interface CoinsMapper {
    fun toCoins(coinsResponse: List<CoinsResponse>): List<CoinVO>
    fun toTrendingCoins(trendingResponse: TrendingCoinsResponse): List<CoinVO>
    fun toTrendingCoins(
        trendingResponse: TrendingCoinsResponse,
        displayConfig: CurrencyDisplayConfig
    ): List<CoinVO> = toTrendingCoins(trendingResponse)
    fun toGlobalMarket(response: GlobalMarketResponse): GlobalMarketVO
    fun toRwas(
        responses: List<RwaMarketResponse>,
        page: Int = 1,
        pageSize: Int = 20
    ): List<RwaVO> = emptyList()
    fun toRwas(
        responses: List<RwaMarketResponse>,
        page: Int = 1,
        pageSize: Int = 20,
        displayConfig: CurrencyDisplayConfig
    ): List<RwaVO> = toRwas(responses = responses, page = page, pageSize = pageSize)
    fun toRwaDetail(
        response: RwaDetailResponse,
        fallback: RwaVO? = null
    ): RwaDetailVO = throw UnsupportedOperationException("RWA detail mapping not implemented")
    fun toRwaDetail(
        response: RwaDetailResponse,
        fallback: RwaVO? = null,
        displayConfig: CurrencyDisplayConfig
    ): RwaDetailVO = toRwaDetail(response = response, fallback = fallback)
}

class CoinsMapperImpl @Inject constructor() : CoinsMapper {
    override fun toCoins(coinsResponse: List<CoinsResponse>): List<CoinVO> {
        return coinsResponse.take(20).map { response ->
            mapMarketCoin(response)
        }
    }

    override fun toTrendingCoins(trendingResponse: TrendingCoinsResponse): List<CoinVO> =
        toTrendingCoins(trendingResponse, CurrencyDisplayConfig.USD)

    override fun toTrendingCoins(
        trendingResponse: TrendingCoinsResponse,
        displayConfig: CurrencyDisplayConfig
    ): List<CoinVO> {
        val safeMultiplier = displayConfig.fxRateFromUsd.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val targetCurrency = displayConfig.vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
        val targetLocale = displayConfig.locale
        val quoteCode = targetCurrency.uppercase(Locale.US)

        return trendingResponse.coins
            .asSequence()
            .map { it.item }
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
            .take(20)
            .map { item ->
                val basePriceUsd = item.data?.price?.takeIf { it.isFinite() }
                val rawPrice = (basePriceUsd ?: 0.0) * safeMultiplier
                val baseVolumeUsd = parseVolumeString(item.data?.totalVolume)
                val rawVolume = if (baseVolumeUsd > 0.0) baseVolumeUsd * safeMultiplier else 0.0
                val resolvedChange = resolveMapDouble(
                    values = item.data?.priceChangePercentage24h.orEmpty(),
                    key = targetCurrency
                ) ?: resolveMapDouble(
                    values = item.data?.priceChangePercentage24h.orEmpty(),
                    key = "usd"
                ) ?: item.data?.priceChangePercentage24h?.values
                    ?.firstOrNull { it != null && it.isFinite() }
                val rawChange = resolvedChange ?: 0.0
                val hasPrice = basePriceUsd != null
                val hasChange = resolvedChange != null
                val formattedVolume = when {
                    rawVolume > 0.0 -> rawVolume.formatShortMoney(targetLocale)
                    !item.data?.totalVolume.isNullOrBlank() -> item.data?.totalVolume.orEmpty()
                    else -> ""
                }

                CoinVO(
                    id = item.id,
                    symbol = item.symbol.uppercase(),
                    name = item.name,
                    image = item.small.ifBlank { item.large.ifBlank { item.thumb } },
                    marketCapRank = item.marketCapRank?.toString().orEmpty(),
                    price = if (hasPrice) rawPrice.formatMoney(targetLocale) else "",
                    priceChangePercentage = if (hasChange) rawChange.formatPercentage(targetLocale) else "",
                    trendColor = if (hasChange) getTrendColor(rawChange) else TrendColor.NONE,
                    volume = formattedVolume,
                    rawVolume = rawVolume,
                    rawPrice = rawPrice,
                    rawPriceChangePercentage = rawChange,
                    sparklinePrices = emptyList(),
                    quoteCurrencyCode = quoteCode
                )
            }
            .toList()
    }

    override fun toGlobalMarket(response: GlobalMarketResponse): GlobalMarketVO {
        val data = response.data
        val contentLocale = defaultContentLocale()
        val isEnglish = !contentLocale.language.equals("pt", ignoreCase = true)
        val preferredCurrency = currentVsCurrency()
        val preferredLocale = localeForVsCurrency(preferredCurrency)

        val marketCapEntry = resolveCurrencyAmount(
            values = data.totalMarketCap,
            preferredCurrency = preferredCurrency,
            preferredLocale = preferredLocale
        )
        val volumeEntry = resolveCurrencyAmount(
            values = data.totalVolume,
            preferredCurrency = preferredCurrency,
            preferredLocale = preferredLocale
        )

        val btcDominanceValue = (resolveMapDouble(data.marketCapPercentage, "btc") ?: 0.0).coerceIn(0.0, 100.0)
        val hasBtcDom = btcDominanceValue > 0.0
        val btcDomScore = if (hasBtcDom) btcDominanceValue.roundToInt().coerceIn(0, 100) else 0
        val altDomScore = if (hasBtcDom) (100 - btcDomScore).coerceIn(0, 100) else 0
        val ethDominanceValue = resolveMapDouble(data.marketCapPercentage, "eth") ?: 0.0
        val changePct = data.marketCapChangePercentage24hUsd
        val rawFngValue = data.fearAndGreedIndex?.value?.coerceIn(0, 100)
        val sentiment = resolveSentiment(
            rawSentiment = data.fearAndGreedIndex?.sentiment,
            value = rawFngValue ?: 50
        )

        return GlobalMarketVO(
            fearAndGreedValue = rawFngValue ?: 0,
            fearAndGreedSentiment = sentiment,
            fearAndGreedLabel = localizedSentimentLabel(sentiment, isEnglish),
            hasFearAndGreed = rawFngValue != null,
            totalMarketCap = if (marketCapEntry.first > 0.0) {
                marketCapEntry.first.formatCompactMoney(marketCapEntry.second)
            } else {
                "--"
            },
            marketCapChangePercentage = changePct.formatPercentage(contentLocale),
            trendColor = getTrendColor(changePct),
            totalVolume24h = if (volumeEntry.first > 0.0) {
                volumeEntry.first.formatCompactMoney(volumeEntry.second)
            } else {
                "--"
            },
            btcDominance = if (hasBtcDom) {
                btcDominanceValue.formatDominancePercentage(contentLocale)
            } else {
                "--"
            },
            ethDominance = if (ethDominanceValue > 0.0) {
                ethDominanceValue.formatDominancePercentage(contentLocale)
            } else {
                "--"
            },
            activeCryptocurrencies = if (data.activeCryptocurrencies > 0) {
                data.activeCryptocurrencies.formatCompactCount(contentLocale)
            } else {
                "--"
            },
            marketsCount = if (data.markets > 0) {
                data.markets.formatCompactCount(contentLocale)
            } else {
                "--"
            },
            btcDominancePercent = btcDominanceValue,
            btcDominanceScore = btcDomScore,
            altcoinsDominanceScore = altDomScore,
            hasBtcDominance = hasBtcDom
        )
    }

    private fun resolveSentiment(rawSentiment: String?, value: Int): FearAndGreedSentiment {
        return when (rawSentiment?.trim()?.lowercase()?.replace(" ", "_")) {
            "extreme_fear" -> FearAndGreedSentiment.EXTREME_FEAR
            "fear" -> FearAndGreedSentiment.FEAR
            "neutral" -> FearAndGreedSentiment.NEUTRAL
            "greed" -> FearAndGreedSentiment.GREED
            "extreme_greed" -> FearAndGreedSentiment.EXTREME_GREED
            else -> when {
                value <= 30 -> FearAndGreedSentiment.EXTREME_FEAR
                value <= 45 -> FearAndGreedSentiment.FEAR
                value <= 55 -> FearAndGreedSentiment.NEUTRAL
                value <= 70 -> FearAndGreedSentiment.GREED
                else -> FearAndGreedSentiment.EXTREME_GREED
            }
        }
    }

    private fun localizedSentimentLabel(
        sentiment: FearAndGreedSentiment,
        isEnglish: Boolean
    ): String = if (isEnglish) {
        when (sentiment) {
            FearAndGreedSentiment.EXTREME_FEAR -> "Extreme Fear"
            FearAndGreedSentiment.FEAR -> "Fear"
            FearAndGreedSentiment.NEUTRAL -> "Neutral"
            FearAndGreedSentiment.GREED -> "Greed"
            FearAndGreedSentiment.EXTREME_GREED -> "Extreme Greed"
        }
    } else {
        when (sentiment) {
            FearAndGreedSentiment.EXTREME_FEAR -> "Medo Extremo"
            FearAndGreedSentiment.FEAR -> "Medo"
            FearAndGreedSentiment.NEUTRAL -> "Neutro"
            FearAndGreedSentiment.GREED -> "Ganância"
            FearAndGreedSentiment.EXTREME_GREED -> "Ganância Extrema"
        }
    }

    private fun resolveCurrencyAmount(
        values: Map<String, Double?>,
        preferredCurrency: String,
        preferredLocale: Locale
    ): Pair<Double, Locale> {
        val preferred = resolveMapDouble(values, preferredCurrency)
        if (preferred != null && preferred > 0.0) {
            return preferred to preferredLocale
        }
        val usdFallback = resolveMapDouble(values, "usd")
            ?: resolveMapDouble(values, "usdt")
            ?: resolveMapDouble(values, "usdc")
        if (usdFallback != null && usdFallback > 0.0) {
            return usdFallback to Locale.US
        }
        return 0.0 to preferredLocale
    }

    private fun resolveMapDouble(
        values: Map<String, Double?>,
        key: String
    ): Double? {
        val direct = values[key]
        if (direct != null && direct.isFinite()) return direct
        return values.entries
            .firstOrNull { (k, v) -> k.equals(key, ignoreCase = true) && v != null && v.isFinite() }
            ?.value
    }

    private fun mapMarketCoin(response: CoinsResponse): CoinVO {
        val rawVolume = response.totalVolume ?: 0.0
        val formattedVolume = rawVolume.takeIf { it > 0.0 }?.formatShortMoney().orEmpty()
        return CoinVO(
            id = response.id,
            symbol = response.symbol.uppercase(),
            name = response.name,
            image = response.image,
            marketCapRank = if (response.marketCapRank > 0) response.marketCapRank.toString() else "",
            price = response.price.formatMoney(),
            priceChangePercentage = response.priceChangePercentage.formatPercentage(),
            trendColor = getTrendColor(response.priceChangePercentage),
            volume = formattedVolume,
            rawVolume = rawVolume,
            rawPrice = response.price,
            rawPriceChangePercentage = response.priceChangePercentage,
            sparklinePrices = response.sparklineIn7d?.price.orEmpty().downsampleSparkline()
        )
    }

    private fun parseVolumeString(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val cleaned = raw.replace(Regex("[^0-9.]"), "")
        return cleaned.toDoubleOrNull() ?: 0.0
    }

    override fun toRwas(
        responses: List<RwaMarketResponse>,
        page: Int,
        pageSize: Int
    ): List<RwaVO> = toRwas(
        responses = responses,
        page = page,
        pageSize = pageSize,
        displayConfig = CurrencyDisplayConfig.USD
    )

    override fun toRwas(
        responses: List<RwaMarketResponse>,
        page: Int,
        pageSize: Int,
        displayConfig: CurrencyDisplayConfig
    ): List<RwaVO> {
        val safeMultiplier = displayConfig.fxRateFromUsd.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val targetLocale = displayConfig.locale
        val quoteCode = displayConfig.vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }.uppercase(Locale.US)
        val rankOffset = ((page.coerceAtLeast(1) - 1) * pageSize).coerceAtLeast(0)
        return responses
            .filter { it.id.isNotBlank() }
            .mapIndexed { index, response ->
                val data = response.tokenizedMarketData
                val rawPrice = (data?.currentPrice ?: response.flatCurrentPrice ?: 0.0) * safeMultiplier
                val rawVolume = (data?.totalVolume ?: response.flatTotalVolume ?: 0.0) * safeMultiplier
                val rawMarketCap = (data?.marketCap ?: response.flatMarketCap ?: 0.0) * safeMultiplier
                val rawHigh24h = (data?.high24h ?: 0.0) * safeMultiplier
                val rawLow24h = (data?.low24h ?: 0.0) * safeMultiplier
                val change24h = data?.priceChangePercentage24h
                    ?: data?.priceChangePercentage24hInCurrency
                    ?: response.flatPriceChangePercentage24h
                val change7d = data?.priceChangePercentage7d
                val change30d = data?.priceChangePercentage30d
                val rawSparkline = data?.sparklineIn7d?.price.orEmpty().downsampleSparkline()
                val convertedSparkline = if (safeMultiplier == 1.0) {
                    rawSparkline
                } else {
                    rawSparkline.map { it * safeMultiplier }
                }

                RwaVO(
                    id = response.id,
                    symbol = response.symbol.uppercase(),
                    name = response.name,
                    assetType = response.assetType.trim().lowercase(),
                    image = response.resolveImageUrl(),
                    rank = (rankOffset + index + 1).toString(),
                    price = if (rawPrice > 0.0) rawPrice.formatMoney(targetLocale) else "",
                    priceChangePercentage = change24h?.formatPercentage(targetLocale).orEmpty(),
                    trendColor = if (change24h != null) getTrendColor(change24h) else TrendColor.NONE,
                    volume = rawVolume.takeIf { it > 0.0 }?.formatShortMoney(targetLocale).orEmpty(),
                    marketCap = rawMarketCap.takeIf { it > 0.0 }?.formatCompactMoney(targetLocale).orEmpty(),
                    high24h = rawHigh24h.takeIf { it > 0.0 }?.formatMoney(targetLocale).orEmpty(),
                    low24h = rawLow24h.takeIf { it > 0.0 }?.formatMoney(targetLocale).orEmpty(),
                    change7d = change7d?.formatPercentage(targetLocale).orEmpty(),
                    change7dTrend = if (change7d != null) getTrendColor(change7d) else TrendColor.NONE,
                    change30d = change30d?.formatPercentage(targetLocale).orEmpty(),
                    change30dTrend = if (change30d != null) getTrendColor(change30d) else TrendColor.NONE,
                    rawVolume = rawVolume,
                    rawPrice = rawPrice,
                    rawMarketCap = rawMarketCap,
                    rawPriceChangePercentage = change24h ?: 0.0,
                    sparklinePrices = convertedSparkline,
                    quoteCurrencyCode = quoteCode
                )
            }
    }

    override fun toRwaDetail(
        response: RwaDetailResponse,
        fallback: RwaVO?
    ): RwaDetailVO = toRwaDetail(
        response = response,
        fallback = fallback,
        displayConfig = CurrencyDisplayConfig.USD
    )

    override fun toRwaDetail(
        response: RwaDetailResponse,
        fallback: RwaVO?,
        displayConfig: CurrencyDisplayConfig
    ): RwaDetailVO {
        val safeMultiplier = displayConfig.fxRateFromUsd.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val targetLocale = displayConfig.locale
        val quoteCode = displayConfig.vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }.uppercase(Locale.US)
        val data = response.tokenizedMarketData

        val apiPrice = data?.currentPrice?.takeIf { it > 0.0 }?.let { it * safeMultiplier }
        val apiVolume = data?.totalVolume?.takeIf { it > 0.0 }?.let { it * safeMultiplier }
        val apiMarketCap = data?.marketCap?.takeIf { it > 0.0 }?.let { it * safeMultiplier }
        val apiHigh24h = data?.high24h?.takeIf { it > 0.0 }?.let { it * safeMultiplier }
        val apiLow24h = data?.low24h?.takeIf { it > 0.0 }?.let { it * safeMultiplier }

        val rawPrice = apiPrice ?: fallback?.rawPrice ?: 0.0
        val rawVolume = apiVolume ?: fallback?.rawVolume ?: 0.0
        val rawMarketCap = apiMarketCap ?: fallback?.rawMarketCap ?: 0.0
        val change24h = data?.priceChangePercentage24h
            ?: data?.priceChangePercentage24hInCurrency
            ?: fallback?.rawPriceChangePercentage
        val change7d = data?.priceChangePercentage7d
        val change30d = data?.priceChangePercentage30d

        val apiSparkline = data?.sparklineIn7d?.price.orEmpty().downsampleSparkline()
            .let { points ->
                if (safeMultiplier == 1.0) points else points.map { it * safeMultiplier }
            }

        val resolvedQuoteCode = if (apiPrice != null || apiVolume != null || apiMarketCap != null) {
            quoteCode
        } else {
            fallback?.quoteCurrencyCode?.ifBlank { quoteCode } ?: quoteCode
        }

        val overview = RwaVO(
            id = response.id.ifBlank { fallback?.id.orEmpty() },
            symbol = response.symbol.ifBlank { fallback?.symbol.orEmpty() }.uppercase(),
            name = response.name.ifBlank { fallback?.name.orEmpty() },
            assetType = response.assetType.ifBlank { fallback?.assetType.orEmpty() }.trim().lowercase(),
            image = response.resolveImageUrl().ifBlank { fallback?.image.orEmpty() },
            rank = fallback?.rank.orEmpty(),
            price = apiPrice?.formatMoney(targetLocale) ?: fallback?.price.orEmpty(),
            priceChangePercentage = change24h?.formatPercentage(targetLocale) ?: fallback?.priceChangePercentage.orEmpty(),
            trendColor = if (change24h != null) getTrendColor(change24h) else (fallback?.trendColor ?: TrendColor.NONE),
            volume = apiVolume?.formatCompactMoney(targetLocale) ?: fallback?.volume.orEmpty(),
            marketCap = apiMarketCap?.formatCompactMoney(targetLocale) ?: fallback?.marketCap.orEmpty(),
            high24h = apiHigh24h?.formatMoney(targetLocale) ?: fallback?.high24h.orEmpty(),
            low24h = apiLow24h?.formatMoney(targetLocale) ?: fallback?.low24h.orEmpty(),
            change7d = change7d?.formatPercentage(targetLocale) ?: fallback?.change7d.orEmpty(),
            change7dTrend = if (change7d != null) getTrendColor(change7d) else (fallback?.change7dTrend ?: TrendColor.NONE),
            change30d = change30d?.formatPercentage(targetLocale) ?: fallback?.change30d.orEmpty(),
            change30dTrend = if (change30d != null) getTrendColor(change30d) else (fallback?.change30dTrend ?: TrendColor.NONE),
            rawVolume = rawVolume,
            rawPrice = rawPrice,
            rawMarketCap = rawMarketCap,
            rawPriceChangePercentage = change24h ?: 0.0,
            sparklinePrices = apiSparkline.ifEmpty { fallback?.sparklinePrices.orEmpty() },
            quoteCurrencyCode = resolvedQuoteCode
        )

        val mappedTokens = response.tokens
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
            .map { token ->
                val perpsVol = token.perpsMarketData?.volume24h
                    ?.takeIf { it > 0.0 }
                    ?.let { (it * safeMultiplier).formatCompactMoney(targetLocale) }
                    .orEmpty()
                RwaTokenVO(
                    id = token.id,
                    symbol = token.symbol.uppercase(),
                    name = token.name,
                    issuerName = token.issuerDetails?.name.orEmpty(),
                    perpsVolume24h = perpsVol
                )
            }

        return RwaDetailVO(
            overview = overview,
            tokens = mappedTokens
        )
    }

    private fun getTrendColor(priceChangePercentage: Double): TrendColor {
        return when {
            priceChangePercentage > 0.0 -> TrendColor.UP
            priceChangePercentage < 0.0 -> TrendColor.DOWN
            else -> TrendColor.FLAT
        }
    }
}