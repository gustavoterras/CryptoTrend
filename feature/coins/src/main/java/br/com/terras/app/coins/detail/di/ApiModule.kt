package br.com.terras.app.coins.detail.di

import br.com.terras.app.coinbase.di.CoinbaseProductsUrl
import br.com.terras.app.coinbase.di.CoinbaseWsUrl
import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coins.detail.network.ApiServiceDetail
import br.com.terras.app.coins.detail.network.CoinWebSocketService
import br.com.terras.app.coins.detail.network.CoinWebSocketServiceImpl
import br.com.terras.app.coins.detail.network.CoinbaseHistoricalCandlesService
import br.com.terras.app.coins.detail.network.CoinbaseHistoricalCandlesServiceImpl
import br.com.terras.app.coins.detail.network.CoinbaseMarketTradesService
import br.com.terras.app.coins.detail.network.CoinbaseMarketTradesServiceImpl
import br.com.terras.app.coins.detail.network.CoinbaseOrderBookService
import br.com.terras.app.coins.detail.network.CoinbaseOrderBookServiceImpl
import br.com.terras.app.coingecko.di.CoinGeckoBaseUrl
import br.com.terras.app.coingecko.di.CoinGeckoClient
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.network.di.DefaultHttpClient
import br.com.terras.app.network.di.WebSocketHttpClient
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
}