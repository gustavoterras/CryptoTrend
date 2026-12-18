package br.com.terras.app.coins.detail.di

import br.com.terras.app.coinbase.di.CoinbaseWsUrl
import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coins.detail.network.ApiServiceDetail
import br.com.terras.app.coins.detail.network.CoinWebSocketService
import br.com.terras.app.coins.detail.network.CoinWebSocketServiceImpl
import br.com.terras.app.coins.detail.network.CoinbaseMarketTradesService
import br.com.terras.app.coins.detail.network.CoinbaseMarketTradesServiceImpl
import br.com.terras.app.coins.detail.network.CoinbaseOrderBookService
import br.com.terras.app.coins.detail.network.CoinbaseOrderBookServiceImpl
import br.com.terras.app.coingecko.di.CoinGeckoBaseUrl
import br.com.terras.app.coingecko.di.CoinGeckoClient
import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.network.di.WebSocketHttpClient
import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ApiModule {

    @Provides
    @Singleton
    fun provideApiService(
        @CoinGeckoBaseUrl baseUrl: String,
        @CoinGeckoClient client: HttpClient
    ): ApiServiceDetail = ApiServiceDetail(baseUrl, client)

    @Provides
    @Singleton
    fun provideCoinWebSocketService(
        @WebSocketHttpClient wsClient: HttpClient,
        simplePriceService: CoinGeckoSimplePriceService,
        json: Json,
        productsService: CoinbaseProductsService,
        cacheStore: ListCacheStore,
        circuitBreaker: NetworkCircuitBreaker,
        @CoinbaseWsUrl coinbaseWsUrl: String,
        fxRateService: UsdFxRateService
    ): CoinWebSocketService = CoinWebSocketServiceImpl(
        wsClient = wsClient,
        simplePriceService = simplePriceService,
        json = json,
        productsService = productsService,
        cacheStore = cacheStore,
        circuitBreaker = circuitBreaker,
        coinbaseWsUrl = coinbaseWsUrl,
        fxRateService = fxRateService
    )

    @Provides
    @Singleton
    fun provideCoinbaseOrderBookService(
        @WebSocketHttpClient wsClient: HttpClient,
        json: Json,
        productsService: CoinbaseProductsService,
        @CoinbaseWsUrl coinbaseWsUrl: String,
        fxRateService: UsdFxRateService
    ): CoinbaseOrderBookService = CoinbaseOrderBookServiceImpl(
        wsClient = wsClient,
        json = json,
        productsService = productsService,
        coinbaseWsUrl = coinbaseWsUrl,
        fxRateService = fxRateService
    )

    @Provides
    @Singleton
    fun provideCoinbaseMarketTradesService(
        @WebSocketHttpClient wsClient: HttpClient,
        json: Json,
        productsService: CoinbaseProductsService,
        @CoinbaseWsUrl coinbaseWsUrl: String,
        fxRateService: UsdFxRateService
    ): CoinbaseMarketTradesService = CoinbaseMarketTradesServiceImpl(
        wsClient = wsClient,
        json = json,
        productsService = productsService,
        coinbaseWsUrl = coinbaseWsUrl,
        fxRateService = fxRateService
    )
}