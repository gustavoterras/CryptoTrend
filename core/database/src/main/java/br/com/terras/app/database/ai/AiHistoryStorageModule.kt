package br.com.terras.app.database.ai

import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.database.CryptoTrendDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AiHistoryStorageModule {

    @Binds
    @Singleton
    abstract fun bindAiAnalysisHistoryRepository(
        impl: AiAnalysisHistoryRepositoryImpl
    ): AiAnalysisHistoryRepository

    companion object {
        @Provides
        fun provideAiAnalysisHistoryDao(
            database: CryptoTrendDatabase
        ): AiAnalysisHistoryDao = database.aiAnalysisHistoryDao()
    }
}
