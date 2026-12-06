package br.com.terras.app.coingecko.di

import br.com.terras.app.coingecko.fx.CoinGeckoUsdFxRateService
import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceServiceImpl
import br.com.terras.app.cryptotrend.data.coingecko.BuildConfig
import br.com.terras.app.network.client.HttpClientFactory
import br.com.terras.app.network.client.HttpClientSpec
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.plugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.takeFrom
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CoinGeckoModule {

    @Binds
    @Singleton
    abstract fun bindCoinGeckoSimplePriceService(
        impl: CoinGeckoSimplePriceServiceImpl
    ): CoinGeckoSimplePriceService

    @Binds
    @Singleton
    abstract fun bindUsdFxRateService(
        impl: CoinGeckoUsdFxRateService
    ): UsdFxRateService

    companion object {
        private const val DEMO_HOST = "api.coingecko.com"
        private const val PRO_HOST = "pro-api.coingecko.com"
        private const val DEMO_API_KEY_HEADER = "x-cg-demo-api-key"
        private const val PRO_API_KEY_HEADER = "x-cg-pro-api-key"

        @Provides
        @Singleton
        @CoinGeckoBaseUrl
        fun provideCoinGeckoBaseUrl(): String = BuildConfig.BASE_API_URL

        @Provides
        @Singleton
        @CoinGeckoClient
        fun provideCoinGeckoHttpClient(
            factory: HttpClientFactory,
            @CoinGeckoBaseUrl baseUrl: String
        ): HttpClient {
            val trimmedToken = BuildConfig.API_TOKEN.trim()
            val isInitiallyPro = baseUrl.contains(PRO_HOST, ignoreCase = true)
            val defaultHeaders = if (trimmedToken.isNotEmpty()) {
                val authHeader = if (isInitiallyPro) PRO_API_KEY_HEADER else DEMO_API_KEY_HEADER
                mapOf(authHeader to trimmedToken)
            } else {
                emptyMap()
            }

            val client = factory.createHttpClient(
                HttpClientSpec(
                    defaultHeaders = defaultHeaders,
                    logTag = "CoinGeckoHttp"
                )
            )

            if (trimmedToken.isNotEmpty()) {
                val useProEndpoint = AtomicBoolean(isInitiallyPro)
                val dropInvalidDemoKey = AtomicBoolean(false)

                client.plugin(HttpSend).intercept { request ->
                    if (useProEndpoint.get()) {
                        request.url.host = PRO_HOST
                        request.headers.remove(DEMO_API_KEY_HEADER)
                        request.headers.remove(PRO_API_KEY_HEADER)
                        request.header(PRO_API_KEY_HEADER, trimmedToken)
                    } else if (dropInvalidDemoKey.get()) {
                        request.headers.remove(DEMO_API_KEY_HEADER)
                        request.headers.remove(PRO_API_KEY_HEADER)
                    }

                    val call = execute(request)
                    if (call.response.status != HttpStatusCode.Unauthorized) {
                        return@intercept call
                    }

                    val hadDemoHeader = request.headers.contains(DEMO_API_KEY_HEADER)
                    if (!hadDemoHeader) {
                        return@intercept call
                    }

                    val errorBody = runCatching { call.response.bodyAsText() }.getOrDefault("")
                    val isProKeyOnDemoHost = !useProEndpoint.get() &&
                        request.url.host.equals(DEMO_HOST, ignoreCase = true) &&
                        (errorBody.contains("10010") || errorBody.contains(PRO_HOST, ignoreCase = true))

                    if (isProKeyOnDemoHost) {
                        val proRequest = HttpRequestBuilder().apply {
                            takeFrom(request)
                            url.host = PRO_HOST
                            headers.remove(DEMO_API_KEY_HEADER)
                            headers.remove(PRO_API_KEY_HEADER)
                            header(PRO_API_KEY_HEADER, trimmedToken)
                        }
                        val proCall = execute(proRequest)
                        if (proCall.response.status.value in 200..299) {
                            useProEndpoint.set(true)
                        }
                        return@intercept proCall
                    }

                    if (!dropInvalidDemoKey.get()) {
                        val keylessRequest = HttpRequestBuilder().apply {
                            takeFrom(request)
                            headers.remove(DEMO_API_KEY_HEADER)
                            headers.remove(PRO_API_KEY_HEADER)
                        }
                        val keylessCall = execute(keylessRequest)
                        if (keylessCall.response.status.value in 200..299) {
                            dropInvalidDemoKey.set(true)
                        }
                        return@intercept keylessCall
                    }

                    call
                }
            }

            return client
        }
    }
}
