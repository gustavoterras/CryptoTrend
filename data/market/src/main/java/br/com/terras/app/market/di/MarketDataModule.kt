package br.com.terras.app.market.di

import br.com.terras.app.coinbase.di.CoinbaseProductsUrl
import br.com.terras.app.coinbase.di.CoinbaseWsUrl
import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coingecko.di.CoinGeckoBaseUrl
import br.com.terras.app.coingecko.di.CoinGeckoClient
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.market.hub.MarketStreamHub
import br.com.terras.app.market.hub.MarketStreamHubImpl
import br.com.terras.app.market.network.CoinWebSocketService
import br.com.terras.app.market.network.CoinWebSocketServiceImpl
import br.com.terras.app.market.network.CoinbaseHistoricalCandlesService
import br.com.terras.app.market.network.CoinbaseHistoricalCandlesServiceImpl
import br.com.terras.app.market.network.CoinbaseMarketTradesService
import br.com.terras.app.market.network.CoinbaseMarketTradesServiceImpl
import br.com.terras.app.market.network.CoinbaseOrderBookService
import br.com.terras.app.market.network.CoinbaseOrderBookServiceImpl
import br.com.terras.app.market.network.MarketCoinCatalogService
import br.com.terras.app.market.network.MarketCoinCatalogServiceImpl
import br.com.terras.app.market.network.MarketCoinMetadataService
import br.com.terras.app.market.network.MarketCoinMetadataServiceImpl
import br.com.terras.app.network.di.DefaultHttpClient
import br.com.terras.app.network.di.WebSocketHttpClient
import br.com.terras.app.onchain.repository.WhaleActivityRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object MarketDataModule {

    @Provides
    @Singleton
    fun provideCoinWebSocketService(
        @WebSocketHttpClient wsClient: HttpClient,
        json: Json,
        productsService: CoinbaseProductsService,
        cacheStore: ListCacheStore,
        @CoinbaseWsUrl coinbaseWsUrl: String
    ): CoinWebSocketService = CoinWebSocketServiceImpl(
        wsClient = wsClient,
        json = json,
        productsService = productsService,
        cacheStore = cacheStore,
        coinbaseWsUrl = coinbaseWsUrl
    )

    @Provides
    @Singleton
    fun provideCoinbaseOrderBookService(
        @WebSocketHttpClient wsClient: HttpClient,
        json: Json,
        productsService: CoinbaseProductsService,
        @CoinbaseWsUrl coinbaseWsUrl: String,
        @DefaultHttpClient restClient: HttpClient,
        @CoinbaseProductsUrl productsUrl: String
    ): CoinbaseOrderBookService = CoinbaseOrderBookServiceImpl(
        wsClient = wsClient,
        json = json,
        productsService = productsService,
        coinbaseWsUrl = coinbaseWsUrl,
        restClient = restClient,
        productsUrl = productsUrl
    )

    @Provides
    @Singleton
    fun provideCoinbaseMarketTradesService(
        @WebSocketHttpClient wsClient: HttpClient,
        json: Json,
        productsService: CoinbaseProductsService,
        @CoinbaseWsUrl coinbaseWsUrl: String,
        @DefaultHttpClient restClient: HttpClient,
        @CoinbaseProductsUrl productsUrl: String
    ): CoinbaseMarketTradesService = CoinbaseMarketTradesServiceImpl(
        wsClient = wsClient,
        json = json,
        productsService = productsService,
        coinbaseWsUrl = coinbaseWsUrl,
        restClient = restClient,
        productsUrl = productsUrl
    )

    @Provides
    @Singleton
    fun provideCoinbaseHistoricalCandlesService(
        @DefaultHttpClient restClient: HttpClient,
        json: Json,
        productsService: CoinbaseProductsService,
        @CoinbaseProductsUrl productsUrl: String
    ): CoinbaseHistoricalCandlesService = CoinbaseHistoricalCandlesServiceImpl(
        client = restClient,
        json = json,
        productsService = productsService,
        productsUrl = productsUrl
    )

    @Provides
    @Singleton
    fun provideMarketCoinMetadataService(
        @CoinGeckoBaseUrl baseUrl: String,
        @CoinGeckoClient client: HttpClient,
        json: Json
    ): MarketCoinMetadataService = MarketCoinMetadataServiceImpl(
        baseUrl = baseUrl,
        client = client,
        json = json
    )

    @Provides
    @Singleton
    fun provideMarketCoinCatalogService(
        @CoinGeckoBaseUrl baseUrl: String,
        @CoinGeckoClient client: HttpClient,
        productsService: CoinbaseProductsService,
        json: Json
    ): MarketCoinCatalogService = MarketCoinCatalogServiceImpl(
        baseUrl = baseUrl,
        client = client,
        productsService = productsService,
        json = json
    )

    @Provides
    @Singleton
    fun provideMarketStreamHub(
        coinWebSocketService: CoinWebSocketService,
        orderBookService: CoinbaseOrderBookService,
        marketTradesService: CoinbaseMarketTradesService,
        historicalCandlesService: CoinbaseHistoricalCandlesService,
        metadataService: MarketCoinMetadataService,
        whaleActivityRepository: WhaleActivityRepository
    ): MarketStreamHub = MarketStreamHubImpl(
        coinWebSocketService = coinWebSocketService,
        orderBookService = orderBookService,
        marketTradesService = marketTradesService,
        historicalCandlesService = historicalCandlesService,
        metadataService = metadataService,
        whaleActivityRepository = whaleActivityRepository
    )
}
