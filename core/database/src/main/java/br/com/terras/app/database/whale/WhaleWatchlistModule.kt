package br.com.terras.app.database.whale

import br.com.terras.app.common.onchain.WhaleWatchlistRepository
import br.com.terras.app.database.CryptoTrendDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class WhaleWatchlistModule {

    @Binds
    @Singleton
    abstract fun bindWhaleWatchlistRepository(
        impl: WhaleWatchlistRepositoryImpl
    ): WhaleWatchlistRepository

    companion object {
        @Provides
        fun provideWhaleWatchlistDao(
            database: CryptoTrendDatabase
        ): WhaleWatchlistDao = database.whaleWatchlistDao()
    }
}
