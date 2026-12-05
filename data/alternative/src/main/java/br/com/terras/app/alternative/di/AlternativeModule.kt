package br.com.terras.app.alternative.di

import br.com.terras.app.cryptotrend.data.alternative.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AlternativeModule {

    @Provides
    @Singleton
    @AlternativeBaseUrl
    fun provideAlternativeBaseUrl(): String = BuildConfig.BASE_API_URL
}
