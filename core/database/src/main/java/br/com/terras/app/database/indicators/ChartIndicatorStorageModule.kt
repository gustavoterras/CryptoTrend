package br.com.terras.app.database.indicators

import br.com.terras.app.database.CryptoTrendDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ChartIndicatorStorageModule {

    @Binds
    @Singleton
    abstract fun bindChartIndicatorLocalRepository(
        impl: RoomChartIndicatorLocalRepository
    ): ChartIndicatorLocalRepository

    companion object {
        @Provides
        fun provideChartIndicatorDao(
            database: CryptoTrendDatabase
        ): ChartIndicatorDao = database.chartIndicatorDao()
    }
}
