package br.com.terras.app.database.alerts

import br.com.terras.app.database.CryptoTrendDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AlertsStorageModule {

    @Provides
    fun providePriceAlertDao(
        database: CryptoTrendDatabase
    ): PriceAlertDao = database.priceAlertDao()

    @Provides
    fun provideConfluenceAlertDao(
        database: CryptoTrendDatabase
    ): ConfluenceAlertDao = database.confluenceAlertDao()

    @Provides
    @Singleton
    fun providePriceAlertLocalRepository(
        priceAlertDao: PriceAlertDao,
        confluenceAlertDao: ConfluenceAlertDao,
        scheduler: PriceAlertScheduler
    ): PriceAlertLocalRepository = RoomPriceAlertLocalRepository(
        dao = priceAlertDao,
        scheduler = scheduler,
        otherActiveAlertsCount = { confluenceAlertDao.countActiveAlerts() }
    )

    @Provides
    @Singleton
    fun provideConfluenceAlertLocalRepository(
        confluenceAlertDao: ConfluenceAlertDao,
        priceAlertDao: PriceAlertDao,
        scheduler: PriceAlertScheduler
    ): ConfluenceAlertLocalRepository = RoomConfluenceAlertLocalRepository(
        dao = confluenceAlertDao,
        scheduler = scheduler,
        otherActiveAlertsCount = { priceAlertDao.countActiveAlerts() }
    )
}
