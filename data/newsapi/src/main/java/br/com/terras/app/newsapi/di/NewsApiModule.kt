package br.com.terras.app.newsapi.di

import br.com.terras.app.cryptotrend.data.newsapi.BuildConfig
import br.com.terras.app.network.client.HttpClientFactory
import br.com.terras.app.network.client.HttpClientSpec
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NewsApiModule {

    @Provides
    @Singleton
    @NewsApiBaseUrl
    fun provideNewsApiBaseUrl(): String = BuildConfig.BASE_API_URL

    @Provides
    @Singleton
    @NewsApiClient
    fun provideNewsApiHttpClient(factory: HttpClientFactory): HttpClient {
        val trimmedToken = BuildConfig.API_TOKEN.trim()
        val headers = if (trimmedToken.isNotEmpty()) {
            mapOf("x-api-key" to trimmedToken)
        } else {
            emptyMap()
        }
        return factory.createHttpClient(
            HttpClientSpec(
                defaultHeaders = headers,
                logTag = "NewsApiHttp"
            )
        )
    }
}
