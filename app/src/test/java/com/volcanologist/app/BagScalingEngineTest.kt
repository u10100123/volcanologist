package com.volcanologist.app

import com.volcanologist.app.model.BagProfile
import com.volcanologist.app.model.BagScalingEngine
import com.volcanologist.app.model.BlockType
import com.volcanologist.app.model.OfficialRecipes
import com.volcanologist.app.model.Recipe
import com.volcanologist.app.model.RecipeBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BagScalingEngineTest {

    @Test
    fun `proportional scaling for 24s small bag keeps total pump within 0_1s and wait unchanged`() {
        val flowTwo = OfficialRecipes.defaultRecipes().first { it.id == OfficialRecipes.FLOW_TWO_ID }
        // Flow Two raw: 180C, WAIT 5s, PUMP 8s, 190C, PUMP 10s, 200C, PUMP 12s (raw pump = 30s)
        val smallBag = BagProfile(
            id = "small",
            name = "Small Bag",
            calibratedPumpSec = 24.0,
            capacityFactorPercent = 100,
        )

        val plan = BagScalingEngine.buildScaledPlan(flowTwo, smallBag)
        assertTrue(plan.isScaled)

        val pumpSteps = plan.steps.filter { it.block.type == BlockType.PUMP }
        val waitSteps = plan.steps.filter { it.block.type == BlockType.WAIT }
        val tempSteps = plan.steps.filter { it.block.type == BlockType.TEMPERATURE }

        val sumScaledPump = pumpSteps.sumOf { it.effectiveValue }
        assertTrue(
            "Expected sum within ±0.1s of 24.0s, got $sumScaledPump",
            abs(sumScaledPump - 24.0) <= 0.1,
        )
        assertEquals(6.4, pumpSteps[0].effectiveValue, 0.05)
        assertEquals(8.0, pumpSteps[1].effectiveValue, 0.05)
        assertEquals(9.6, pumpSteps[2].effectiveValue, 0.05)

        // WAIT must remain strictly unchanged (5.0s)
        assertEquals(1, waitSteps.size)
        assertEquals(5.0, waitSteps[0].effectiveValue, 0.0001)
        assertFalse(waitSteps[0].wasScaled)

        // TEMPERATURE must remain unchanged
        assertEquals(listOf(180.0, 190.0, 200.0), tempSteps.map { it.effectiveValue })
    }

    @Test
    fun `proportional scaling for 45s large bag with odd ratios keeps sum within 0_1s`() {
        val recipe = Recipe(
            id = "odd_ratios",
            name = "Odd 3-Stage Ratios",
            blocks = listOf(
                RecipeBlock(type = BlockType.TEMPERATURE, value = 175),
                RecipeBlock(type = BlockType.WAIT, value = 7),
                RecipeBlock(type = BlockType.PUMP, value = 7),
                RecipeBlock(type = BlockType.TEMPERATURE, value = 190),
                RecipeBlock(type = BlockType.WAIT, value = 4),
                RecipeBlock(type = BlockType.PUMP, value = 11),
                RecipeBlock(type = BlockType.TEMPERATURE, value = 205),
                RecipeBlock(type = BlockType.PUMP, value = 13),
            ),
        )
        val largeBag = BagProfile(
            id = "large",
            name = "Large Bag",
            calibratedPumpSec = 45.0,
            capacityFactorPercent = 100,
        )

        val plan = BagScalingEngine.buildScaledPlan(recipe, largeBag)
        val pumpSum = plan.steps.filter { it.block.type == BlockType.PUMP }.sumOf { it.effectiveValue }
        assertTrue(
            "Expected sum within ±0.1s of 45.0s, got $pumpSum",
            abs(pumpSum - 45.0) <= 0.1,
        )
        assertEquals(45.0, plan.totalEffectivePumpSec, 0.1)

        // Wait blocks strictly unchanged: 7s and 4s
        val waits = plan.steps.filter { it.block.type == BlockType.WAIT }.map { it.effectiveValue }
        assertEquals(listOf(7.0, 4.0), waits)
    }

    @Test
    fun `capacity factor tuning 90 percent scales target cleanly`() {
        val flowOne = OfficialRecipes.defaultRecipes().first { it.id == OfficialRecipes.FLOW_ONE_ID }
        val bag = BagProfile(
            id = "large",
            name = "Large Bag",
            calibratedPumpSec = 45.0,
            capacityFactorPercent = 90, // 45.0 * 0.9 = 40.5s
        )
        val plan = BagScalingEngine.buildScaledPlan(flowOne, bag)
        val pumpSum = plan.steps.filter { it.block.type == BlockType.PUMP }.sumOf { it.effectiveValue }
        assertTrue(abs(pumpSum - 40.5) <= 0.1)
    }
}
