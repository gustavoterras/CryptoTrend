package br.com.terras.app.coins.detail.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class CoinInsightVO(
    val title: String,
    val description: String,
    val relatedCoinIds: List<String> = emptyList(),
    val postedAt: String = ""
)
