package br.com.terras.app.database.indicators

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class SavedChartIndicatorSetup(
    val activeOverlay: String = "NONE",
    val isVwapEnabled: Boolean = false,
    val isVolumeEnabled: Boolean = false,
    val isRsiEnabled: Boolean = false,
    val isWallsEnabled: Boolean = false,
    val isKeltnerEnabled: Boolean = false,
    val isFibonacciEnabled: Boolean = false,
    val configJson: String = ""
)

data class ChartIndicatorProfileRecord(
    val id: Long,
    val name: String,
    val setup: SavedChartIndicatorSetup,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

data class PersistedChartIndicatorState(
    val setup: SavedChartIndicatorSetup,
    val activeProfileId: Long? = null
)

sealed interface SaveChartIndicatorProfileResult {
    data class Success(val profile: ChartIndicatorProfileRecord) : SaveChartIndicatorProfileResult
    data object EmptyName : SaveChartIndicatorProfileResult
    data object DuplicateName : SaveChartIndicatorProfileResult
}

interface ChartIndicatorLocalRepository {
    fun observeProfiles(): Flow<List<ChartIndicatorProfileRecord>>
    suspend fun getActiveState(): PersistedChartIndicatorState?
    suspend fun saveActiveState(state: PersistedChartIndicatorState)
    suspend fun saveNewProfile(
        name: String,
        setup: SavedChartIndicatorSetup
    ): SaveChartIndicatorProfileResult
    suspend fun updateProfile(
        profileId: Long,
        setup: SavedChartIndicatorSetup
    ): ChartIndicatorProfileRecord?
    suspend fun selectProfile(profileId: Long): ChartIndicatorProfileRecord?
    suspend fun deleteProfile(profileId: Long)
}

object NoOpChartIndicatorLocalRepository : ChartIndicatorLocalRepository {
    override fun observeProfiles(): Flow<List<ChartIndicatorProfileRecord>> = flowOf(emptyList())
    override suspend fun getActiveState(): PersistedChartIndicatorState? = null
    override suspend fun saveActiveState(state: PersistedChartIndicatorState) = Unit
    override suspend fun saveNewProfile(
        name: String,
        setup: SavedChartIndicatorSetup
    ): SaveChartIndicatorProfileResult = SaveChartIndicatorProfileResult.EmptyName
    override suspend fun updateProfile(
        profileId: Long,
        setup: SavedChartIndicatorSetup
    ): ChartIndicatorProfileRecord? = null
    override suspend fun selectProfile(profileId: Long): ChartIndicatorProfileRecord? = null
    override suspend fun deleteProfile(profileId: Long) = Unit
}

@Singleton
class RoomChartIndicatorLocalRepository @Inject constructor(
    private val dao: ChartIndicatorDao
) : ChartIndicatorLocalRepository {

    override fun observeProfiles(): Flow<List<ChartIndicatorProfileRecord>> =
        dao.observeProfiles().map { entities -> entities.map { it.toRecord() } }

    override suspend fun getActiveState(): PersistedChartIndicatorState? {
        val entity = dao.getActiveState() ?: return null
        return PersistedChartIndicatorState(
            setup = SavedChartIndicatorSetup(
                activeOverlay = entity.activeOverlay,
                isVwapEnabled = entity.isVwapEnabled,
                isVolumeEnabled = entity.isVolumeEnabled,
                isRsiEnabled = entity.isRsiEnabled,
                isWallsEnabled = entity.isWallsEnabled,
                isKeltnerEnabled = entity.isKeltnerEnabled,
                isFibonacciEnabled = entity.isFibonacciEnabled,
                configJson = entity.configJson
            ),
            activeProfileId = entity.activeProfileId
        )
    }

    override suspend fun saveActiveState(state: PersistedChartIndicatorState) {
        dao.upsertActiveState(
            ChartIndicatorActiveStateEntity(
                id = ChartIndicatorActiveStateEntity.SINGLETON_ID,
                activeOverlay = state.setup.activeOverlay,
                isVwapEnabled = state.setup.isVwapEnabled,
                isVolumeEnabled = state.setup.isVolumeEnabled,
                isRsiEnabled = state.setup.isRsiEnabled,
                isWallsEnabled = state.setup.isWallsEnabled,
                isKeltnerEnabled = state.setup.isKeltnerEnabled,
                isFibonacciEnabled = state.setup.isFibonacciEnabled,
                configJson = state.setup.configJson,
                activeProfileId = state.activeProfileId,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    override suspend fun saveNewProfile(
        name: String,
        setup: SavedChartIndicatorSetup
    ): SaveChartIndicatorProfileResult {
        val cleanName = name.trim().replace(Regex("\\s+"), " ").take(MAX_PROFILE_NAME_LENGTH)
        if (cleanName.isEmpty()) return SaveChartIndicatorProfileResult.EmptyName
        val existing = dao.getProfiles()
        if (existing.any { it.name.equals(cleanName, ignoreCase = true) }) {
            return SaveChartIndicatorProfileResult.DuplicateName
        }
        val now = System.currentTimeMillis()
        val newId = dao.insertProfile(
            ChartIndicatorProfileEntity(
                name = cleanName,
                activeOverlay = setup.activeOverlay,
                isVwapEnabled = setup.isVwapEnabled,
                isVolumeEnabled = setup.isVolumeEnabled,
                isRsiEnabled = setup.isRsiEnabled,
                isWallsEnabled = setup.isWallsEnabled,
                isKeltnerEnabled = setup.isKeltnerEnabled,
                isFibonacciEnabled = setup.isFibonacciEnabled,
                configJson = setup.configJson,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        saveActiveState(
            PersistedChartIndicatorState(
                setup = setup,
                activeProfileId = newId
            )
        )
        return SaveChartIndicatorProfileResult.Success(
            ChartIndicatorProfileRecord(
                id = newId,
                name = cleanName,
                setup = setup,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
    }

    override suspend fun updateProfile(
        profileId: Long,
        setup: SavedChartIndicatorSetup
    ): ChartIndicatorProfileRecord? {
        val existing = dao.getProfileById(profileId) ?: return null
        val now = System.currentTimeMillis()
        val updatedEntity = existing.copy(
            activeOverlay = setup.activeOverlay,
            isVwapEnabled = setup.isVwapEnabled,
            isVolumeEnabled = setup.isVolumeEnabled,
            isRsiEnabled = setup.isRsiEnabled,
            isWallsEnabled = setup.isWallsEnabled,
            isKeltnerEnabled = setup.isKeltnerEnabled,
            isFibonacciEnabled = setup.isFibonacciEnabled,
            configJson = setup.configJson,
            updatedAtMillis = now
        )
        dao.updateProfile(updatedEntity)
        saveActiveState(
            PersistedChartIndicatorState(
                setup = setup,
                activeProfileId = profileId
            )
        )
        return updatedEntity.toRecord()
    }

    override suspend fun selectProfile(profileId: Long): ChartIndicatorProfileRecord? {
        val entity = dao.getProfileById(profileId) ?: return null
        val record = entity.toRecord()
        saveActiveState(
            PersistedChartIndicatorState(
                setup = record.setup,
                activeProfileId = record.id
            )
        )
        return record
    }

    override suspend fun deleteProfile(profileId: Long) {
        dao.deleteProfileById(profileId)
        dao.clearActiveProfileIdIfMatches(profileId)
    }

    private fun ChartIndicatorProfileEntity.toRecord(): ChartIndicatorProfileRecord {
        return ChartIndicatorProfileRecord(
            id = id,
            name = name,
            setup = SavedChartIndicatorSetup(
                activeOverlay = activeOverlay,
                isVwapEnabled = isVwapEnabled,
                isVolumeEnabled = isVolumeEnabled,
                isRsiEnabled = isRsiEnabled,
                isWallsEnabled = isWallsEnabled,
                isKeltnerEnabled = isKeltnerEnabled,
                isFibonacciEnabled = isFibonacciEnabled,
                configJson = configJson
            ),
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis
        )
    }

    companion object {
        const val MAX_PROFILE_NAME_LENGTH = 32
    }
}
