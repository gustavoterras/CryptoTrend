package br.com.terras.app.coins.detail.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class CoinChartDetailVO(
    val chartData: List<DataPoint>
)