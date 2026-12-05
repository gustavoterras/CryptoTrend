package br.com.terras.app.coins.detail.domain

import br.com.terras.app.coins.detail.data.DetailRepository
import br.com.terras.app.coins.detail.domain.model.CoinChartDetailVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.coins.detail.domain.model.CoinInsightVO
import javax.inject.Inject

interface DetailUseCase {
    fun latestStaleSnapshotTimestampMillis(): Long? = null

    suspend fun getDetailById(id: String): Result<CoinDetailVO>
    suspend fun getChartDetailById(id: String, days: Int): Result<CoinChartDetailVO>
    suspend fun getInsightsByCoinId(coinId: String): Result<List<CoinInsightVO>>
}

class DetailUseCaseImpl @Inject constructor(
    private val repository: DetailRepository,
    private val mapper: DetailMapper
) : DetailUseCase {

    override fun latestStaleSnapshotTimestampMillis(): Long? =
        repository.latestStaleSnapshotTimestampMillis()

    override suspend fun getDetailById(id: String): Result<CoinDetailVO> {
        return repository.getDetailById(id).map { result ->
            mapper.toCoin(result)
        }
    }

    override suspend fun getChartDetailById(id: String, days: Int): Result<CoinChartDetailVO> {
        return repository.getChartDetailById(id, days).map { result ->
            br.com.terras.app.coins.detail.presentation.DaysOfChart.applyTimeframeWindow(
                chart = mapper.toChart(result),
                value = days
            )
        }
    }

    override suspend fun getInsightsByCoinId(coinId: String): Result<List<CoinInsightVO>> {
        return repository.getInsightsByCoinId(coinId).map { result ->
            mapper.toInsights(result)
        }
    }
}