package br.com.terras.app.kraken.di

import br.com.terras.app.cryptotrend.data.kraken.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object KrakenModule {

    @Provides
    @Singleton
    @KrakenWsUrl
    fun provideKrakenWsUrl(): String = BuildConfig.BASE_WS_URL
}
