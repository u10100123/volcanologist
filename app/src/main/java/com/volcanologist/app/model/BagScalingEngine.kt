package com.volcanologist.app.model

import kotlin.math.max
import kotlin.math.round

/**
 * Represents a single executable block after bag proportional scaling has been computed.
 */
data class ScaledRecipeStep(
    val block: RecipeBlock,
    val rawValue: Int,
    /**
     * For TEMPERATURE: target Celsius as Double.
     * For WAIT: unchanged raw seconds as Double.
     * For PUMP: proportionally scaled seconds (1 decimal place) when bag is calibrated,
     *           otherwise raw seconds.
     */
    val effectiveValue: Double,
    val wasScaled: Boolean,
)

data class ScaledRecipePlan(
    val recipe: Recipe,
    val bag: BagProfile?,
    val steps: List<ScaledRecipeStep>,
    val totalRawPumpSec: Int,
    val totalEffectivePumpSec: Double,
    val totalWaitSec: Int,
    val isScaled: Boolean,
)

/**
 * Pure proportional scaling engine for Volcano Hybrid bags.
 *
 * Formula for each PUMP block i:
 *   t_actual_i = T_eff * (t_recipe_i / sum_k(t_recipe_k))
 * where T_eff = calibratedPumpSec * (capacityFactorPercent / 100.0).
 *
 * TEMPERATURE and WAIT blocks are never scaled.
 * Rounding residual on the last PUMP block is compensated so total sum stays within ±0.1s of T_eff.
 */
object BagScalingEngine {

    fun roundToTenth(value: Double): Double = round(value * 10.0) / 10.0

    fun buildScaledPlan(
        recipe: Recipe,
        bag: BagProfile?,
        applyScaling: Boolean = true,
    ): ScaledRecipePlan {
        val rawPumpTotal = recipe.totalRawPumpSeconds
        val totalWait = recipe.totalWaitSeconds
        val targetPumpSec = if (applyScaling) bag?.effectiveTargetPumpSec else null

        if (targetPumpSec == null || rawPumpTotal <= 0) {
            val unscaledSteps = recipe.blocks.map { block ->
                val clamped = block.clampedValue()
                ScaledRecipeStep(
                    block = block,
                    rawValue = clamped,
                    effectiveValue = clamped.toDouble(),
                    wasScaled = false,
                )
            }
            return ScaledRecipePlan(
                recipe = recipe,
                bag = bag,
                steps = unscaledSteps,
                totalRawPumpSec = rawPumpTotal,
                totalEffectivePumpSec = rawPumpTotal.toDouble(),
                totalWaitSec = totalWait,
                isScaled = false,
            )
        }

        val pumpIndices = recipe.blocks.mapIndexedNotNull { index, block ->
            if (block.type == BlockType.PUMP) index else null
        }
        val lastPumpIndex = pumpIndices.last()

        var accumulatedScaledPump = 0.0
        val scaledSteps = recipe.blocks.mapIndexed { index, block ->
            val clamped = block.clampedValue()
            when (block.type) {
                BlockType.TEMPERATURE -> ScaledRecipeStep(
                    block = block,
                    rawValue = clamped,
                    effectiveValue = clamped.toDouble(),
                    wasScaled = false,
                )

                BlockType.WAIT -> ScaledRecipeStep(
                    block = block,
                    rawValue = clamped,
                    effectiveValue = clamped.toDouble(),
                    wasScaled = false,
                )

                BlockType.PUMP -> {
                    val scaledSec = if (index == lastPumpIndex) {
                        max(0.1, roundToTenth(targetPumpSec - accumulatedScaledPump))
                    } else {
                        val exact = targetPumpSec * (clamped.toDouble() / rawPumpTotal.toDouble())
                        max(0.1, roundToTenth(exact))
                    }
                    accumulatedScaledPump = roundToTenth(accumulatedScaledPump + scaledSec)
                    ScaledRecipeStep(
                        block = block,
                        rawValue = clamped,
                        effectiveValue = scaledSec,
                        wasScaled = true,
                    )
                }
            }
        }

        return ScaledRecipePlan(
            recipe = recipe,
            bag = bag,
            steps = scaledSteps,
            totalRawPumpSec = rawPumpTotal,
            totalEffectivePumpSec = roundToTenth(accumulatedScaledPump),
            totalWaitSec = totalWait,
            isScaled = true,
        )
    }
}
