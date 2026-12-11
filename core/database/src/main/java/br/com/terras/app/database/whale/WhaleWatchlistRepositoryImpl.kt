package br.com.terras.app.database.whale

import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.WhaleWatchlistRecord
import br.com.terras.app.common.onchain.WhaleWatchlistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WhaleWatchlistRepositoryImpl @Inject constructor(
    private val dao: WhaleWatchlistDao
) : WhaleWatchlistRepository {

    override fun observeCustomWallets(coinId: String): Flow<List<WhaleWatchlistRecord>> {
        val normalizedCoinId = coinId.trim().lowercase(Locale.US)
        return dao.observeForCoin(normalizedCoinId).map { entities ->
            entities.mapNotNull { it.toDomainOrNull() }
        }
    }

    override suspend fun getCustomWallets(coinId: String): List<WhaleWatchlistRecord> {
        val normalizedCoinId = coinId.trim().lowercase(Locale.US)
        return dao.getForCoin(normalizedCoinId).mapNotNull { it.toDomainOrNull() }
    }

    override suspend fun addCustomWallet(
        address: String,
        maskedAddress: String,
        label: String,
        network: BlockchainNetwork,
        coinId: String?
    ): WhaleWatchlistRecord {
        val now = System.currentTimeMillis()
        val normalizedCoinId = coinId?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }
        val cleanLabel = label.trim().ifEmpty { maskedAddress }
        val entity = WhaleWatchlistEntity(
            address = address.trim(),
            maskedAddress = maskedAddress.trim(),
            label = cleanLabel,
            network = network.name,
            coinId = normalizedCoinId,
            createdAtMillis = now
        )
        val id = dao.insert(entity)
        return WhaleWatchlistRecord(
            id = id,
            address = entity.address,
            maskedAddress = entity.maskedAddress,
            label = entity.label,
            network = network,
            coinId = normalizedCoinId,
            createdAtMillis = now
        )
    }

    override suspend fun deleteCustomWallet(id: Long) {
        dao.deleteById(id)
    }

    private fun WhaleWatchlistEntity.toDomainOrNull(): WhaleWatchlistRecord? {
        val resolvedNetwork = BlockchainNetwork.entries.firstOrNull {
            it.name.equals(network, ignoreCase = true) || it.id.equals(network, ignoreCase = true)
        } ?: return null
        return WhaleWatchlistRecord(
            id = id,
            address = address,
            maskedAddress = maskedAddress,
            label = label,
            network = resolvedNetwork,
            coinId = coinId,
            createdAtMillis = createdAtMillis
        )
    }
}
