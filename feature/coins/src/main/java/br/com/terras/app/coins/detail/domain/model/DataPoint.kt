package br.com.terras.app.coins.detail.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class DataPoint(
    val date: String,
    val y: Double,
    val xLabel: String?,
    val yLabel: String?,
    val hourLabel: String = "",
    val dayLabel: String = "",
    val timestampMillis: Long = 0L,
    val volume: Double = 0.0,
    val open: Double? = null,
    val high: Double? = null,
    val low: Double? = null
)
