package br.com.terras.app.rssfeeds.di

import br.com.terras.app.network.client.HttpClientFactory
import br.com.terras.app.network.client.HttpClientSpec
import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import br.com.terras.app.rssfeeds.CryptoRssFeedsService
import br.com.terras.app.rssfeeds.CryptoRssFeedsServiceImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RssFeedsModule {

    @Provides
    @Singleton
    @RssFeedsClient
    fun provideRssFeedsHttpClient(factory: HttpClientFactory): HttpClient {
        return factory.createHttpClient(
            HttpClientSpec(
                connectTimeoutMillis = 10_000L,
                requestTimeoutMillis = 15_000L,
                socketTimeoutMillis = 15_000L,
                defaultHeaders = mapOf(
                    "Accept" to "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9, */*;q=0.8",
                    "User-Agent" to "CryptoTrendAndroid/1.0 (RSS Reader)"
                ),
                logTag = "RssFeedsHttp"
            )
        )
    }

    @Provides
    @Singleton
    fun provideCryptoRssFeedsService(
        @RssFeedsClient client: HttpClient,
        circuitBreaker: NetworkCircuitBreaker
    ): CryptoRssFeedsService = CryptoRssFeedsServiceImpl(
        client = client,
        circuitBreaker = circuitBreaker
    )
}
