package br.com.terras.app.cryptotrend.di

import br.com.terras.app.common.ads.RewardedAdController
import br.com.terras.app.cryptotrend.ads.AdMobRewardedAdController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AdsModule {

    @Binds
    @Singleton
    abstract fun bindRewardedAdController(
        impl: AdMobRewardedAdController
    ): RewardedAdController
}
