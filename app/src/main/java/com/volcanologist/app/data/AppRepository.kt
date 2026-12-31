package com.volcanologist.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.volcanologist.app.model.AppSettings
import com.volcanologist.app.model.BagProfile
import com.volcanologist.app.model.BagScalingEngine
import com.volcanologist.app.model.OfficialRecipes
import com.volcanologist.app.model.PersistedAppState
import com.volcanologist.app.model.Recipe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.volcanoDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "volcanologist_prefs"
)

interface AppStateStorage {
    val stateFlow: Flow<PersistedAppState>
    suspend fun save(state: PersistedAppState)
}

class DataStoreAppStateStorage(
    private val context: Context,
) : AppStateStorage {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val stateKey = stringPreferencesKey("persisted_app_state_v1")

    override val stateFlow: Flow<PersistedAppState> = context.volcanoDataStore.data.map { prefs ->
        val raw = prefs[stateKey]
        if (raw.isNullOrBlank()) {
            OfficialRecipes.initialState()
        } else {
            runCatching { json.decodeFromString<PersistedAppState>(raw) }
                .getOrElse { OfficialRecipes.initialState() }
                .let { ensureOfficialPresetsPresent(it) }
        }
    }

    override suspend fun save(state: PersistedAppState) {
        val serialized = json.encodeToString(state)
        context.volcanoDataStore.edit { prefs ->
            prefs[stateKey] = serialized
        }
    }

    companion object {
        fun ensureOfficialPresetsPresent(state: PersistedAppState): PersistedAppState {
            val officialById = OfficialRecipes.defaultRecipes().associateBy { it.id }
            val existingIds = state.recipes.map { it.id }.toSet()
            val missingOfficials = OfficialRecipes.defaultRecipes().filterNot { it.id in existingIds }
            val refreshedRecipes = state.recipes.map { recipe ->
                val official = officialById[recipe.id]
                if (official != null && recipe.isOfficial) {
                    official.copy(favoriteSlot = recipe.favoriteSlot)
                } else {
                    recipe
                }
            }
            val bags = state.bags.ifEmpty { OfficialRecipes.defaultBags() }.map { bag ->
                when {
                    bag.id == OfficialRecipes.BAG_SMALL_ID && bag.name == "小袋" -> bag.copy(name = "Small Bag")
                    bag.id == OfficialRecipes.BAG_LARGE_ID && bag.name == "大袋" -> bag.copy(name = "Large Bag")
                    else -> bag
                }
            }
            val selectedBagId = if (bags.any { it.id == state.selectedBagId }) {
                state.selectedBagId
            } else {
                bags.first().id
            }
            return state.copy(
                bags = bags,
                selectedBagId = selectedBagId,
                recipes = missingOfficials + refreshedRecipes,
            )
        }
    }
}

/**
 * In-memory storage for JUnit unit tests (exercises full JSON round-trip too).
 */
class InMemoryJsonAppStateStorage(
    initial: PersistedAppState = OfficialRecipes.initialState(),
) : AppStateStorage {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private var rawJson: String = json.encodeToString(initial)
    private val _state = MutableStateFlow(decodeCurrent())
    override val stateFlow: StateFlow<PersistedAppState> = _state.asStateFlow()

    private fun decodeCurrent(): PersistedAppState =
        DataStoreAppStateStorage.ensureOfficialPresetsPresent(
            json.decodeFromString(rawJson)
        )

    override suspend fun save(state: PersistedAppState) {
        rawJson = json.encodeToString(state)
        _state.value = decodeCurrent()
    }
}

class AppRepository(
    private val storage: AppStateStorage,
) {
    val appState: Flow<PersistedAppState> = storage.stateFlow

    suspend fun selectBag(current: PersistedAppState, bagId: String): PersistedAppState {
        if (current.bags.none { it.id == bagId }) return current
        val updated = current.copy(selectedBagId = bagId)
        storage.save(updated)
        return updated
    }

    suspend fun addBag(current: PersistedAppState, name: String): PersistedAppState {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return current
        val newBag = BagProfile(id = UUID.randomUUID().toString(), name = trimmed)
        val updated = current.copy(
            bags = current.bags + newBag,
            selectedBagId = newBag.id,
        )
        storage.save(updated)
        return updated
    }

    suspend fun renameBag(current: PersistedAppState, bagId: String, newName: String): PersistedAppState {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return current
        val updated = current.copy(
            bags = current.bags.map { if (it.id == bagId) it.copy(name = trimmed) else it }
        )
        storage.save(updated)
        return updated
    }

    suspend fun deleteBag(current: PersistedAppState, bagId: String): PersistedAppState {
        if (current.bags.size <= 1) return current
        val remaining = current.bags.filterNot { it.id == bagId }
        val newSelected = if (current.selectedBagId == bagId) remaining.first().id else current.selectedBagId
        val updated = current.copy(bags = remaining, selectedBagId = newSelected)
        storage.save(updated)
        return updated
    }

    suspend fun updateBagCalibration(
        current: PersistedAppState,
        bagId: String,
        calibratedPumpSec: Double?,
        timestampMillis: Long? = System.currentTimeMillis(),
    ): PersistedAppState {
        val rounded = calibratedPumpSec?.takeIf { it > 0.0 }?.let { BagScalingEngine.roundToTenth(it) }
        val updated = current.copy(
            bags = current.bags.map { bag ->
                if (bag.id == bagId) {
                    bag.copy(
                        calibratedPumpSec = rounded,
                        lastCalibratedAtMillis = if (rounded != null) timestampMillis else null,
                    )
                } else {
                    bag
                }
            }
        )
        storage.save(updated)
        return updated
    }

    suspend fun updateBagCapacityFactor(
        current: PersistedAppState,
        bagId: String,
        factorPercent: Int,
    ): PersistedAppState {
        val clamped = factorPercent.coerceIn(
            BagProfile.MIN_CAPACITY_FACTOR,
            BagProfile.MAX_CAPACITY_FACTOR,
        )
        val updated = current.copy(
            bags = current.bags.map { bag ->
                if (bag.id == bagId) bag.copy(capacityFactorPercent = clamped) else bag
            }
        )
        storage.save(updated)
        return updated
    }

    /**
     * Saves or updates a user recipe. If [favoriteSlot] is 1..3, any other recipe previously
     * holding that slot is unassigned so each favorite slot maps uniquely to 1 recipe.
     * Official recipes are never overwritten in place; saving an edited copy creates a new custom recipe.
     */
    suspend fun saveRecipe(
        current: PersistedAppState,
        recipe: Recipe,
        favoriteSlot: Int?,
    ): PersistedAppState {
        val normalizedSlot = favoriteSlot?.takeIf { it in 1..3 }
        val targetRecipe = if (recipe.isOfficial) {
            recipe.copy(
                id = UUID.randomUUID().toString(),
                isOfficial = false,
                favoriteSlot = normalizedSlot,
            )
        } else {
            recipe.copy(favoriteSlot = normalizedSlot)
        }

        val cleanedExisting = current.recipes.map { existing ->
            if (normalizedSlot != null && existing.favoriteSlot == normalizedSlot && existing.id != targetRecipe.id) {
                existing.copy(favoriteSlot = null)
            } else {
                existing
            }
        }

        val exists = cleanedExisting.any { it.id == targetRecipe.id }
        val newList = if (exists) {
            cleanedExisting.map { if (it.id == targetRecipe.id) targetRecipe else it }
        } else {
            cleanedExisting + targetRecipe
        }

        val updated = current.copy(recipes = newList)
        storage.save(updated)
        return updated
    }

    suspend fun deleteRecipe(current: PersistedAppState, recipeId: String): PersistedAppState {
        val target = current.recipes.find { it.id == recipeId } ?: return current
        if (target.isOfficial) return current
        val updated = current.copy(recipes = current.recipes.filterNot { it.id == recipeId })
        storage.save(updated)
        return updated
    }

    suspend fun updateSettings(
        current: PersistedAppState,
        transform: (AppSettings) -> AppSettings,
    ): PersistedAppState {
        val updated = current.copy(settings = transform(current.settings))
        storage.save(updated)
        return updated
    }
}
