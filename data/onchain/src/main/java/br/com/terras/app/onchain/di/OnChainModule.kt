package br.com.terras.app.onchain.di

import br.com.terras.app.network.client.HttpClientFactory
import br.com.terras.app.network.client.HttpClientSpec
import br.com.terras.app.onchain.client.BitcoinChainClient
import br.com.terras.app.onchain.client.BlockscoutEvmClient
import br.com.terras.app.onchain.client.EvmChainClient
import br.com.terras.app.onchain.client.MempoolBitcoinClient
import br.com.terras.app.onchain.client.SolanaChainClient
import br.com.terras.app.onchain.client.SolanaRpcClient
import br.com.terras.app.onchain.repository.OnChainPortfolioRepository
import br.com.terras.app.onchain.repository.OnChainPortfolioRepositoryImpl
import br.com.terras.app.onchain.repository.WhaleActivityRepository
import br.com.terras.app.onchain.repository.WhaleActivityRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class OnChainClient

@Module
@InstallIn(SingletonComponent::class)
object OnChainNetworkModule {

    @Provides
    @Singleton
    @OnChainClient
    fun provideOnChainHttpClient(
        httpClientFactory: HttpClientFactory
    ): HttpClient = httpClientFactory.createHttpClient(
        HttpClientSpec(
            connectTimeoutMillis = 8_000L,
            requestTimeoutMillis = 12_000L,
            socketTimeoutMillis = 12_000L,
            defaultHeaders = mapOf("User-Agent" to "CryptoTrend-Android/1.0"),
            logTag = "OnChainHttp"
        )
    )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class OnChainBindingsModule {

    @Binds
    @Singleton
    abstract fun bindEvmChainClient(impl: BlockscoutEvmClient): EvmChainClient

    @Binds
    @Singleton
    abstract fun bindBitcoinChainClient(impl: MempoolBitcoinClient): BitcoinChainClient

    @Binds
    @Singleton
    abstract fun bindSolanaChainClient(impl: SolanaRpcClient): SolanaChainClient

    @Binds
    @Singleton
    abstract fun bindOnChainPortfolioRepository(
        impl: OnChainPortfolioRepositoryImpl
    ): OnChainPortfolioRepository

    @Binds
    @Singleton
    abstract fun bindWhaleActivityRepository(
        impl: WhaleActivityRepositoryImpl
    ): WhaleActivityRepository
}
