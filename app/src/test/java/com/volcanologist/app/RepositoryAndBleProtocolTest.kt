package com.volcanologist.app

import com.volcanologist.app.ble.VolcanoBleConstants
import com.volcanologist.app.data.AppRepository
import com.volcanologist.app.data.InMemoryJsonAppStateStorage
import com.volcanologist.app.model.BlockType
import com.volcanologist.app.model.OfficialRecipes
import com.volcanologist.app.model.Recipe
import com.volcanologist.app.model.RecipeBlock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryAndBleProtocolTest {

    @Test
    fun `official Flow One Two Three initialize by default and 3 favorite slots persist cleanly`() = runTest {
        val storage = InMemoryJsonAppStateStorage()
        val repo = AppRepository(storage)

        val initial = repo.appState.first()
        val names = initial.recipes.map { it.name }
        assertTrue(names.contains("Flow One"))
        assertTrue(names.contains("Flow Two"))
        assertTrue(names.contains("Flow Three"))
        assertTrue(initial.recipes.filter { it.isOfficial }.size >= 3)
        assertEquals(listOf("Small Bag", "Large Bag"), initial.bags.map { it.name })

        // Save 3 custom recipes into Favorite Slots 1, 2, 3
        var state = initial
        for (slot in 1..3) {
            val custom = Recipe(
                name = "My Favorite $slot",
                blocks = listOf(
                    RecipeBlock(type = BlockType.TEMPERATURE, value = 175 + slot * 5),
                    RecipeBlock(type = BlockType.PUMP, value = 10 + slot * 5),
                ),
            )
            state = repo.saveRecipe(state, custom, favoriteSlot = slot)
        }

        val persisted = repo.appState.first()
        val favMap = persisted.recipes.filter { it.favoriteSlot != null }.associateBy { it.favoriteSlot!! }
        assertEquals(3, favMap.size)
        assertEquals("My Favorite 1", favMap[1]?.name)
        assertEquals("My Favorite 2", favMap[2]?.name)
        assertEquals("My Favorite 3", favMap[3]?.name)

        // Overwrite Slot 2 with a copied Official Flow One -> official Flow One remains untouched
        val flowOne = persisted.recipes.first { it.id == OfficialRecipes.FLOW_ONE_ID }
        val updated = repo.saveRecipe(persisted, flowOne.copy(name = "Flow One Custom"), favoriteSlot = 2)
        val reloaded = repo.appState.first()

        val slot2Recipes = reloaded.recipes.filter { it.favoriteSlot == 2 }
        assertEquals(1, slot2Recipes.size)
        assertEquals("Flow One Custom", slot2Recipes.single().name)
        assertFalse(slot2Recipes.single().isOfficial)

        // Official Flow One still intact
        assertTrue(reloaded.recipes.any { it.id == OfficialRecipes.FLOW_ONE_ID && it.isOfficial })
        assertEquals(updated.recipes.size, reloaded.recipes.size)
    }

    @Test
    fun `BLE temperature encoding and PRJ1V register decoding match Volcano Hybrid spec`() {
        // 180.0°C = 1800 = 0x0708 -> Little-Endian uint32: [0x08, 0x07, 0x00, 0x00]
        val encoded180 = VolcanoBleConstants.encodeTargetTemperature(180)
        assertArrayEquals(byteArrayOf(0x08, 0x07, 0x00, 0x00), encoded180)

        // Decode 180.0°C from 2-byte LE uint16
        assertEquals(180.0, VolcanoBleConstants.decodeTemperature(byteArrayOf(0x08, 0x07))!!, 0.01)

        // Invalid startup sentinel (0xFFFF = 65535 -> 6553.5°C) must return null
        assertNull(VolcanoBleConstants.decodeTemperature(byteArrayOf(0xFF.toByte(), 0xFF.toByte())))

        // PRJ1V status register: Heater ON (0x0020) + Pump ON (0x2000) + Temp Reached (0x0400) = 0x2420
        val regBytes = byteArrayOf(0x20, 0x24)
        val status = VolcanoBleConstants.decodePrj1Status(regBytes)
        assertTrue(status.heaterOn)
        assertTrue(status.pumpOn)
        assertTrue(status.atTemperature)
        assertFalse(status.actuatorFault)
    }
}
