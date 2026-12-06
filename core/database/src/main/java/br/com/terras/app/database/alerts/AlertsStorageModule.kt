package br.com.terras.app.database.alerts

import br.com.terras.app.database.CryptoTrendDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AlertsStorageModule {

    @Binds
    @Singleton
    abstract fun bindPriceAlertLocalRepository(
        impl: RoomPriceAlertLocalRepository
    ): PriceAlertLocalRepository

    companion object {
        @Provides
        fun providePriceAlertDao(
            database: CryptoTrendDatabase
        ): PriceAlertDao = database.priceAlertDao()
    }
}
