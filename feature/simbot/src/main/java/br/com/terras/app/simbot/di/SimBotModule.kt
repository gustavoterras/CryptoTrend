package br.com.terras.app.simbot.di

import android.content.Context
import androidx.room.Room
import br.com.terras.app.simbot.binance.execution.BinanceLiveExecutionPort
import br.com.terras.app.simbot.binance.execution.BinanceSpotLiveExecutionPort
import br.com.terras.app.simbot.binance.vault.AndroidKeystoreSecretCipher
import br.com.terras.app.simbot.binance.vault.BinanceVaultStore
import br.com.terras.app.simbot.binance.vault.DataStoreBinanceVaultStore
import br.com.terras.app.simbot.binance.vault.SecretCipher
import br.com.terras.app.simbot.data.SimBotDao
import br.com.terras.app.simbot.data.SimBotDatabase
import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.data.SimBotRepositoryImpl
import br.com.terras.app.simbot.domain.ExchangeExecutionGateway
import br.com.terras.app.simbot.domain.SimulatedExchangeExecutionGateway
import br.com.terras.app.simbot.session.SharedPrefsSimBotTrackedCoinsStore
import br.com.terras.app.simbot.session.SimBotTrackedCoinsStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SimBotDatabaseModule {

    @Provides
    @Singleton
    fun provideSimBotDatabase(
        @ApplicationContext context: Context
    ): SimBotDatabase = Room.databaseBuilder(
        context,
        SimBotDatabase::class.java,
        "simbot_isolated.db"
    )
        .addMigrations(
            SimBotDatabase.MIGRATION_1_2,
            SimBotDatabase.MIGRATION_2_3,
            SimBotDatabase.MIGRATION_3_4,
            SimBotDatabase.MIGRATION_4_5
        )
        .build()

    @Provides
    @Singleton
    fun provideSimBotDao(database: SimBotDatabase): SimBotDao =
        database.simBotDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SimBotBindingModule {

    @Binds
    @Singleton
    abstract fun bindSimBotRepository(
        impl: SimBotRepositoryImpl
    ): SimBotRepository

    @Binds
    @Singleton
    abstract fun bindSimBotTrackedCoinsStore(
        impl: SharedPrefsSimBotTrackedCoinsStore
    ): SimBotTrackedCoinsStore

    @Binds
    @Singleton
    abstract fun bindExchangeExecutionGateway(
        impl: SimulatedExchangeExecutionGateway
    ): ExchangeExecutionGateway

    @Binds
    @Singleton
    abstract fun bindSecretCipher(
        impl: AndroidKeystoreSecretCipher
    ): SecretCipher

    @Binds
    @Singleton
    abstract fun bindBinanceVaultStore(
        impl: DataStoreBinanceVaultStore
    ): BinanceVaultStore

    @Binds
    @Singleton
    abstract fun bindBinanceLiveExecutionPort(
        impl: BinanceSpotLiveExecutionPort
    ): BinanceLiveExecutionPort
}
