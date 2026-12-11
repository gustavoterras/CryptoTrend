package br.com.terras.app.onchain.model

import br.com.terras.app.common.onchain.BlockchainNetwork

data class RawWhaleTransfer(
    val txHash: String,
    val network: BlockchainNetwork,
    val quantity: Double,
    val fromAddress: String,
    val fromExplorerName: String? = null,
    val fromExplorerTags: List<String> = emptyList(),
    val toAddress: String,
    val toExplorerName: String? = null,
    val toExplorerTags: List<String> = emptyList(),
    val timestampMillis: Long? = null,
    val isConfirmed: Boolean = true
)

data class RawWhaleWalletStatus(
    val assetBalance: Double? = null,
    val lastActivityTimestampMillis: Long? = null,
    val lastActivityQuantity: Double? = null,
    val isLastActivityIncoming: Boolean? = null
)
