package com.volcanologist.app.model

object OfficialRecipes {

    const val BAG_SMALL_ID = "bag_small_default"
    const val BAG_LARGE_ID = "bag_large_default"

    const val FLOW_ONE_ID = "official_flow_one"
    const val FLOW_TWO_ID = "official_flow_two"
    const val FLOW_THREE_ID = "official_flow_three"
    const val BALLOON_CLASSIC_ID = "official_balloon_classic"

    fun defaultBags(): List<BagProfile> = listOf(
        BagProfile(
            id = BAG_SMALL_ID,
            name = "Small Bag",
            calibratedPumpSec = null,
            capacityFactorPercent = 100,
            lastCalibratedAtMillis = null,
        ),
        BagProfile(
            id = BAG_LARGE_ID,
            name = "Large Bag",
            calibratedPumpSec = null,
            capacityFactorPercent = 100,
            lastCalibratedAtMillis = null,
        ),
    )

    /**
     * Storz & Bickel official default workflows translated into RCX block sequences.
     * Users can run them directly or duplicate/edit and save into Favorite Slots 1-3.
     */
    fun defaultRecipes(): List<Recipe> = listOf(
        Recipe(
            id = FLOW_ONE_ID,
            name = "Flow One",
            description = "Official flavor ladder: starts at 170°C, stepping +5°C per stage for smooth terpene extraction",
            isOfficial = true,
            blocks = listOf(
                RecipeBlock(id = "f1_1", type = BlockType.TEMPERATURE, value = 170),
                RecipeBlock(id = "f1_2", type = BlockType.WAIT, value = 5),
                RecipeBlock(id = "f1_3", type = BlockType.PUMP, value = 5),
                RecipeBlock(id = "f1_4", type = BlockType.TEMPERATURE, value = 175),
                RecipeBlock(id = "f1_5", type = BlockType.PUMP, value = 5),
                RecipeBlock(id = "f1_6", type = BlockType.TEMPERATURE, value = 180),
                RecipeBlock(id = "f1_7", type = BlockType.PUMP, value = 5),
                RecipeBlock(id = "f1_8", type = BlockType.TEMPERATURE, value = 185),
                RecipeBlock(id = "f1_9", type = BlockType.PUMP, value = 5),
                RecipeBlock(id = "f1_10", type = BlockType.TEMPERATURE, value = 190),
                RecipeBlock(id = "f1_11", type = BlockType.PUMP, value = 10),
            ),
        ),
        Recipe(
            id = FLOW_TWO_ID,
            name = "Flow Two",
            description = "Official balanced mid-temp: 180°C → 190°C → 200°C across 3 balanced stages",
            isOfficial = true,
            blocks = listOf(
                RecipeBlock(id = "f2_1", type = BlockType.TEMPERATURE, value = 180),
                RecipeBlock(id = "f2_2", type = BlockType.WAIT, value = 5),
                RecipeBlock(id = "f2_3", type = BlockType.PUMP, value = 8),
                RecipeBlock(id = "f2_4", type = BlockType.TEMPERATURE, value = 190),
                RecipeBlock(id = "f2_5", type = BlockType.PUMP, value = 10),
                RecipeBlock(id = "f2_6", type = BlockType.TEMPERATURE, value = 200),
                RecipeBlock(id = "f2_7", type = BlockType.PUMP, value = 12),
            ),
        ),
        Recipe(
            id = FLOW_THREE_ID,
            name = "Flow Three",
            description = "Official dense high-temp: 190°C → 205°C → 220°C for full deep extraction",
            isOfficial = true,
            blocks = listOf(
                RecipeBlock(id = "f3_1", type = BlockType.TEMPERATURE, value = 190),
                RecipeBlock(id = "f3_2", type = BlockType.WAIT, value = 5),
                RecipeBlock(id = "f3_3", type = BlockType.PUMP, value = 8),
                RecipeBlock(id = "f3_4", type = BlockType.TEMPERATURE, value = 205),
                RecipeBlock(id = "f3_5", type = BlockType.PUMP, value = 10),
                RecipeBlock(id = "f3_6", type = BlockType.TEMPERATURE, value = 220),
                RecipeBlock(id = "f3_7", type = BlockType.PUMP, value = 12),
            ),
        ),
        Recipe(
            id = BALLOON_CLASSIC_ID,
            name = "Balloon Single-Temp",
            description = "Official classic balloon fill: preheat to 185°C, soak 3s, then continuous fill",
            isOfficial = true,
            blocks = listOf(
                RecipeBlock(id = "fb_1", type = BlockType.TEMPERATURE, value = 185),
                RecipeBlock(id = "fb_2", type = BlockType.WAIT, value = 3),
                RecipeBlock(id = "fb_3", type = BlockType.PUMP, value = 35),
            ),
        ),
    )

    fun initialState(): PersistedAppState = PersistedAppState(
        bags = defaultBags(),
        selectedBagId = BAG_LARGE_ID,
        recipes = defaultRecipes(),
        settings = AppSettings(),
    )
}
