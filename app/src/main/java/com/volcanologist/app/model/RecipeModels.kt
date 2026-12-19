package com.volcanologist.app.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class BlockType {
    TEMPERATURE,
    PUMP,
    WAIT,
}

@Serializable
data class RecipeBlock(
    val id: String = UUID.randomUUID().toString(),
    val type: BlockType,
    /**
     * For TEMPERATURE: degrees Celsius (40..230).
     * For PUMP / WAIT: duration in seconds (1..90).
     */
    val value: Int,
) {
    fun clampedValue(): Int = when (type) {
        BlockType.TEMPERATURE -> value.coerceIn(MIN_TEMP_C, MAX_TEMP_C)
        BlockType.PUMP -> value.coerceIn(MIN_DURATION_SEC, MAX_DURATION_SEC)
        BlockType.WAIT -> value.coerceIn(MIN_DURATION_SEC, MAX_DURATION_SEC)
    }

    companion object {
        const val MIN_TEMP_C = 40
        const val MAX_TEMP_C = 230
        const val MIN_DURATION_SEC = 1
        const val MAX_DURATION_SEC = 90
    }
}

@Serializable
data class Recipe(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val isOfficial: Boolean = false,
    val blocks: List<RecipeBlock>,
    /** 1, 2, or 3 if pinned to one of the 3 favorite quick-launch slots; null otherwise. */
    val favoriteSlot: Int? = null,
) {
    val totalRawPumpSeconds: Int
        get() = blocks.filter { it.type == BlockType.PUMP }.sumOf { it.clampedValue() }

    val totalWaitSeconds: Int
        get() = blocks.filter { it.type == BlockType.WAIT }.sumOf { it.clampedValue() }

    val tempRangeLabel: String
        get() {
            val temps = blocks.filter { it.type == BlockType.TEMPERATURE }.map { it.clampedValue() }
            return when {
                temps.isEmpty() -> "--°C"
                temps.min() == temps.max() -> "${temps.first()}°C"
                else -> "${temps.min()}°C → ${temps.max()}°C"
            }
        }
}

@Serializable
data class BagProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    /** Calibrated total pump-ON seconds (1 decimal precision) for filling this bag. Null if uncalibrated. */
    val calibratedPumpSec: Double? = null,
    /** Global capacity tuning multiplier in percent (85..105, default 100). */
    val capacityFactorPercent: Int = 100,
    val lastCalibratedAtMillis: Long? = null,
) {
    val isCalibrated: Boolean
        get() = calibratedPumpSec != null && calibratedPumpSec > 0.0

    /** Effective target pump duration in seconds after applying capacity factor. */
    val effectiveTargetPumpSec: Double?
        get() = calibratedPumpSec
            ?.takeIf { it > 0.0 }
            ?.let { raw ->
                val factor = capacityFactorPercent.coerceIn(MIN_CAPACITY_FACTOR, MAX_CAPACITY_FACTOR) / 100.0
                BagScalingEngine.roundToTenth(raw * factor)
            }

    companion object {
        const val MIN_CAPACITY_FACTOR = 85
        const val MAX_CAPACITY_FACTOR = 105
    }
}

@Serializable
data class AppSettings(
    val useMockMode: Boolean = false,
    val keepScreenOn: Boolean = true,
    val turnOffHeaterAfterFinish: Boolean = false,
    val lastDeviceAddress: String? = null,
    val lastDeviceName: String? = null,
)

@Serializable
data class PersistedAppState(
    val bags: List<BagProfile>,
    val selectedBagId: String,
    val recipes: List<Recipe>,
    val settings: AppSettings = AppSettings(),
)
