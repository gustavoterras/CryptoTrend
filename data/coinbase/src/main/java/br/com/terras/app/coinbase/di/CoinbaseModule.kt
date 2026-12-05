package br.com.terras.app.coinbase.di

import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coinbase.products.CoinbaseProductsServiceImpl
import br.com.terras.app.cryptotrend.data.coinbase.BuildConfig
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CoinbaseModule {

    @Binds
    @Singleton
    abstract fun bindCoinbaseProductsService(
        impl: CoinbaseProductsServiceImpl
    ): CoinbaseProductsService

    companion object {
        @Provides
        @Singleton
        @CoinbaseWsUrl
        fun provideCoinbaseWsUrl(): String = BuildConfig.BASE_WS_URL

        @Provides
        @Singleton
        @CoinbaseProductsUrl
        fun provideCoinbaseProductsUrl(): String = BuildConfig.BASE_REST_PRODUCTS_URL
    }
}
