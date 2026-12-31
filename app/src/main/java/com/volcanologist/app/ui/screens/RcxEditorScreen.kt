package com.volcanologist.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.volcanologist.app.engine.RecipeExecutionEngine
import com.volcanologist.app.model.BagProfile
import com.volcanologist.app.model.BagScalingEngine
import com.volcanologist.app.model.BlockType
import com.volcanologist.app.model.Recipe
import com.volcanologist.app.model.RecipeBlock
import com.volcanologist.app.model.ScaledRecipeStep
import com.volcanologist.app.ui.EditorDraft
import com.volcanologist.app.ui.components.SaveFavoriteSlotDialog
import com.volcanologist.app.ui.theme.CharcoalText
import com.volcanologist.app.ui.theme.CrispWhite
import com.volcanologist.app.ui.theme.DangerRed
import com.volcanologist.app.ui.theme.HairlineBorder
import com.volcanologist.app.ui.theme.LightSurface
import com.volcanologist.app.ui.theme.MutedLabel
import com.volcanologist.app.ui.theme.SbDeepOrange
import com.volcanologist.app.ui.theme.SbOrange
import com.volcanologist.app.ui.theme.SbOrangeBorder
import com.volcanologist.app.ui.theme.SbOrangeTint
import com.volcanologist.app.ui.theme.TabularNumberStyle
import com.volcanologist.app.ui.theme.WaitSlate
import com.volcanologist.app.ui.theme.WaitSlateBg
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private sealed interface ActiveDrag {
    val type: BlockType
    val value: Int
    val pointerRoot: Offset

    data class FromToolbox(
        override val type: BlockType,
        override val value: Int,
        override val pointerRoot: Offset,
    ) : ActiveDrag

    data class ReorderStack(
        val fromIndex: Int,
        override val type: BlockType,
        override val value: Int,
        override val pointerRoot: Offset,
    ) : ActiveDrag
}

@Composable
fun RcxEditorScreen(
    draft: EditorDraft,
    selectedBag: BagProfile?,
    allRecipes: List<Recipe>,
    onUpdateName: (String) -> Unit,
    onInsertBlock: (BlockType, Int, Int) -> Unit,
    onMoveBlock: (Int, Int) -> Unit,
    onUpdateBlockValue: (String, Int) -> Unit,
    onRemoveBlock: (String) -> Unit,
    onSaveDraft: (Int?) -> Unit,
    onLoadRecipe: (Recipe) -> Unit,
) {
    val haptic = LocalHapticFeedback.current

    // Toolbox default values (user adjusts with - / + before dragging left)
    var toolboxTemp by remember { mutableIntStateOf(180) }
    var tempStepSize by remember { mutableIntStateOf(1) }
    var toolboxPumpSec by remember { mutableIntStateOf(10) }
    var toolboxWaitSec by remember { mutableIntStateOf(5) }

    var expandedBlockId by remember { mutableStateOf<String?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showLoadMenu by remember { mutableStateOf(false) }

    // Root coordinate tracking for drag shadow overlay and drop-index calculation
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var leftStackBounds by remember { mutableStateOf(Rect.Zero) }
    val itemBoundsMap = remember { mutableStateMapOf<Int, Rect>() }
    var activeDrag by remember { mutableStateOf<ActiveDrag?>(null) }

    val draftRecipe = remember(draft.name, draft.blocks) {
        Recipe(id = "preview", name = draft.name, blocks = draft.blocks)
    }
    val scaledPlan = remember(draftRecipe, selectedBag) {
        BagScalingEngine.buildScaledPlan(draftRecipe, selectedBag, applyScaling = true)
    }

    val favoritesMap = remember(allRecipes) {
        allRecipes.filter { it.favoriteSlot in 1..3 }.associateBy { it.favoriteSlot!! }
    }

    fun computeDropIndex(pointerRoot: Offset, itemCount: Int): Int? {
        if (!leftStackBounds.contains(pointerRoot)) return null
        if (itemCount == 0) return 0
        for (i in 0 until itemCount) {
            val rect = itemBoundsMap[i] ?: continue
            if (pointerRoot.y < rect.center.y) {
                return i
            }
        }
        return itemCount
    }

    val hoveredInsertIndex: Int? = activeDrag?.let { drag ->
        computeDropIndex(drag.pointerRoot, draft.blocks.size)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CrispWhite)
            .onGloballyPositioned { coords ->
                rootOrigin = coords.positionInRoot()
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Editor Action Bar
            Surface(
                color = CrispWhite,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = onUpdateName,
                        placeholder = { Text("Enter recipe name", fontSize = 13.sp) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleSmall.copy(color = CharcoalText),
                        modifier = Modifier.weight(1f),
                    )

                    Box {
                        IconButton(onClick = { showLoadMenu = true }) {
                            Icon(Icons.Default.FolderOpen, contentDescription = "Load recipe", tint = MutedLabel)
                        }
                        DropdownMenu(
                            expanded = showLoadMenu,
                            onDismissRequest = { showLoadMenu = false },
                            containerColor = CrispWhite,
                        ) {
                            allRecipes.forEach { r ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (r.isOfficial) "${r.name} (Official)" else r.name,
                                            color = CharcoalText,
                                        )
                                    },
                                    onClick = {
                                        showLoadMenu = false
                                        onLoadRecipe(r)
                                    },
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { showSaveDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
            }

            HorizontalDivider(color = HairlineBorder)

            // Main Split-Screen Area: Left 56% Stack / Right 44% Parts Toolbox
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                // LEFT 56%: Block Sequence Stack
                Column(
                    modifier = Modifier
                        .weight(0.56f)
                        .fillMaxHeight()
                        .background(LightSurface)
                        .onGloballyPositioned { coords ->
                            leftStackBounds = coords.boundsInRoot()
                        }
                ) {
                    // Summary Strip: Raw Pump Total & Active Bag Scaled Preview
                    Surface(
                        color = CrispWhite,
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Raw Pump Total: ${scaledPlan.totalRawPumpSec}s (Wait ${scaledPlan.totalWaitSec}s)",
                                style = TabularNumberStyle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CharcoalText,
                                ),
                            )
                            val previewText = if (scaledPlan.isScaled && selectedBag != null) {
                                "Scaled for \"${selectedBag.name} (${RecipeExecutionEngine.formatSec(selectedBag.effectiveTargetPumpSec!!)}s)\": ${RecipeExecutionEngine.formatSec(scaledPlan.totalEffectivePumpSec)}s"
                            } else {
                                "Bag \"${selectedBag?.name ?: "--"}\" uncalibrated (showing raw seconds)"
                            }
                            Text(
                                text = previewText,
                                style = TabularNumberStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (scaledPlan.isScaled) SbOrange else MutedLabel,
                                ),
                            )
                        }
                    }

                    // Stacked RCX Blocks List
                    if (draft.blocks.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (hoveredInsertIndex != null) {
                                    InsertionIndicatorLine()
                                    Spacer(Modifier.height(12.dp))
                                }
                                Text(
                                    text = "Long-press a block in Toolbox\nand drag left to stack here",
                                    color = MutedLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            itemsIndexed(
                                items = scaledPlan.steps,
                                key = { _, step -> step.block.id },
                            ) { index, step ->
                                val isBeingDragged = (activeDrag as? ActiveDrag.ReorderStack)?.fromIndex == index

                                if (hoveredInsertIndex == index) {
                                    InsertionIndicatorLine()
                                }

                                StackedRcxBlockItem(
                                    step = step,
                                    stepNumber = index + 1,
                                    isExpanded = expandedBlockId == step.block.id,
                                    isDraggingSelf = isBeingDragged,
                                    showBottomConnector = index < scaledPlan.steps.lastIndex,
                                    onTapToggleExpand = {
                                        expandedBlockId = if (expandedBlockId == step.block.id) null else step.block.id
                                    },
                                    onAdjustValue = { delta ->
                                        onUpdateBlockValue(step.block.id, step.block.value + delta)
                                    },
                                    onDelete = {
                                        if (expandedBlockId == step.block.id) expandedBlockId = null
                                        onRemoveBlock(step.block.id)
                                    },
                                    onBoundsUpdated = { rect -> itemBoundsMap[index] = rect },
                                    onStartReorderDrag = { pointerRoot ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        activeDrag = ActiveDrag.ReorderStack(
                                            fromIndex = index,
                                            type = step.block.type,
                                            value = step.block.value,
                                            pointerRoot = pointerRoot,
                                        )
                                    },
                                    onMoveReorderDrag = { delta ->
                                        val cur = activeDrag
                                        if (cur is ActiveDrag.ReorderStack) {
                                            activeDrag = cur.copy(pointerRoot = cur.pointerRoot + delta)
                                        }
                                    },
                                    onEndReorderDrag = {
                                        val cur = activeDrag
                                        if (cur is ActiveDrag.ReorderStack) {
                                            val targetRaw = computeDropIndex(cur.pointerRoot, draft.blocks.size)
                                            if (targetRaw != null) {
                                                val targetIdx = if (targetRaw > cur.fromIndex) {
                                                    (targetRaw - 1).coerceAtLeast(0)
                                                } else {
                                                    targetRaw.coerceAtMost(draft.blocks.lastIndex)
                                                }
                                                onMoveBlock(cur.fromIndex, targetIdx)
                                            }
                                        }
                                        activeDrag = null
                                    },
                                    onCancelReorderDrag = { activeDrag = null },
                                )
                            }

                            item {
                                if (hoveredInsertIndex == draft.blocks.size) {
                                    InsertionIndicatorLine()
                                }
                                Spacer(Modifier.height(48.dp))
                            }
                        }
                    }
                }

                // Vertical Divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(HairlineBorder)
                )

                // RIGHT 44%: RCX Parts Toolbox
                Column(
                    modifier = Modifier
                        .weight(0.44f)
                        .fillMaxHeight()
                        .background(CrispWhite)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column {
                        Text("Toolbox", style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                        Text(
                            "Set value, then long-press & drag left",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedLabel,
                        )
                    }

                    // Part 1: Temperature Block
                    ToolboxPartCard(
                        title = "Temp",
                        icon = Icons.Default.Thermostat,
                        valueText = "${toolboxTemp}°C",
                        accentBg = SbOrange,
                        accentFg = CrispWhite,
                        borderColor = SbDeepOrange,
                        extraChipLabel = "Step ±${tempStepSize}°C",
                        onExtraChipClick = { tempStepSize = if (tempStepSize == 1) 5 else 1 },
                        onDecrement = { toolboxTemp = (toolboxTemp - tempStepSize).coerceAtLeast(40) },
                        onIncrement = { toolboxTemp = (toolboxTemp + tempStepSize).coerceAtMost(230) },
                        onQuickAppend = {
                            onInsertBlock(BlockType.TEMPERATURE, toolboxTemp, draft.blocks.size)
                        },
                        onDragStart = { pointerRoot ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            activeDrag = ActiveDrag.FromToolbox(BlockType.TEMPERATURE, toolboxTemp, pointerRoot)
                        },
                        onDragMove = { delta ->
                            val cur = activeDrag
                            if (cur is ActiveDrag.FromToolbox) {
                                activeDrag = cur.copy(pointerRoot = cur.pointerRoot + delta)
                            }
                        },
                        onDragEnd = {
                            val cur = activeDrag
                            if (cur is ActiveDrag.FromToolbox) {
                                val dropIdx = computeDropIndex(cur.pointerRoot, draft.blocks.size)
                                if (dropIdx != null) {
                                    onInsertBlock(cur.type, cur.value, dropIdx)
                                }
                            }
                            activeDrag = null
                        },
                        onDragCancel = { activeDrag = null },
                    )

                    // Part 2: Pump / Blow Air Block
                    ToolboxPartCard(
                        title = "Pump Air",
                        icon = Icons.Default.Air,
                        valueText = "${toolboxPumpSec}s",
                        accentBg = SbOrangeTint,
                        accentFg = SbDeepOrange,
                        borderColor = SbOrange,
                        onDecrement = { toolboxPumpSec = (toolboxPumpSec - 1).coerceAtLeast(1) },
                        onIncrement = { toolboxPumpSec = (toolboxPumpSec + 1).coerceAtMost(90) },
                        onQuickAppend = {
                            onInsertBlock(BlockType.PUMP, toolboxPumpSec, draft.blocks.size)
                        },
                        onDragStart = { pointerRoot ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            activeDrag = ActiveDrag.FromToolbox(BlockType.PUMP, toolboxPumpSec, pointerRoot)
                        },
                        onDragMove = { delta ->
                            val cur = activeDrag
                            if (cur is ActiveDrag.FromToolbox) {
                                activeDrag = cur.copy(pointerRoot = cur.pointerRoot + delta)
                            }
                        },
                        onDragEnd = {
                            val cur = activeDrag
                            if (cur is ActiveDrag.FromToolbox) {
                                val dropIdx = computeDropIndex(cur.pointerRoot, draft.blocks.size)
                                if (dropIdx != null) {
                                    onInsertBlock(cur.type, cur.value, dropIdx)
                                }
                            }
                            activeDrag = null
                        },
                        onDragCancel = { activeDrag = null },
                    )

                    // Part 3: Wait / Hold Block
                    ToolboxPartCard(
                        title = "Wait / Soak",
                        icon = Icons.Default.HourglassEmpty,
                        valueText = "${toolboxWaitSec}s",
                        accentBg = WaitSlateBg,
                        accentFg = WaitSlate,
                        borderColor = WaitSlate.copy(alpha = 0.5f),
                        onDecrement = { toolboxWaitSec = (toolboxWaitSec - 1).coerceAtLeast(1) },
                        onIncrement = { toolboxWaitSec = (toolboxWaitSec + 1).coerceAtMost(90) },
                        onQuickAppend = {
                            onInsertBlock(BlockType.WAIT, toolboxWaitSec, draft.blocks.size)
                        },
                        onDragStart = { pointerRoot ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            activeDrag = ActiveDrag.FromToolbox(BlockType.WAIT, toolboxWaitSec, pointerRoot)
                        },
                        onDragMove = { delta ->
                            val cur = activeDrag
                            if (cur is ActiveDrag.FromToolbox) {
                                activeDrag = cur.copy(pointerRoot = cur.pointerRoot + delta)
                            }
                        },
                        onDragEnd = {
                            val cur = activeDrag
                            if (cur is ActiveDrag.FromToolbox) {
                                val dropIdx = computeDropIndex(cur.pointerRoot, draft.blocks.size)
                                if (dropIdx != null) {
                                    onInsertBlock(cur.type, cur.value, dropIdx)
                                }
                            }
                            activeDrag = null
                        },
                        onDragCancel = { activeDrag = null },
                    )
                }
            }
        }

        // Floating Drag Shadow Overlay rendered above the entire screen
        activeDrag?.let { drag ->
            val localOffset = drag.pointerRoot - rootOrigin
            FloatingDragBlockOverlay(
                type = drag.type,
                value = drag.value,
                offset = IntOffset(
                    x = (localOffset.x - 90f).roundToInt(),
                    y = (localOffset.y - 38f).roundToInt(),
                ),
            )
        }
    }

    if (showSaveDialog) {
        SaveFavoriteSlotDialog(
            recipeName = draft.name.ifBlank { "Custom Flow" },
            currentSlot = draft.favoriteSlot,
            existingFavorites = favoritesMap,
            onSave = { slot -> onSaveDraft(slot) },
            onDismiss = { showSaveDialog = false },
        )
    }
}

@Composable
private fun InsertionIndicatorLine() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(SbOrange, RoundedCornerShape(5.dp))
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(3.dp)
                .background(SbOrange)
        )
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(SbOrange, RoundedCornerShape(5.dp))
        )
    }
}

@Composable
private fun StackedRcxBlockItem(
    step: ScaledRecipeStep,
    stepNumber: Int,
    isExpanded: Boolean,
    isDraggingSelf: Boolean,
    showBottomConnector: Boolean,
    onTapToggleExpand: () -> Unit,
    onAdjustValue: (Int) -> Unit,
    onDelete: () -> Unit,
    onBoundsUpdated: (Rect) -> Unit,
    onStartReorderDrag: (Offset) -> Unit,
    onMoveReorderDrag: (Offset) -> Unit,
    onEndReorderDrag: () -> Unit,
    onCancelReorderDrag: () -> Unit,
) {
    var itemOriginRoot by remember { mutableStateOf(Offset.Zero) }
    val currentOnStart by rememberUpdatedState(onStartReorderDrag)
    val currentOnMove by rememberUpdatedState(onMoveReorderDrag)
    val currentOnEnd by rememberUpdatedState(onEndReorderDrag)
    val currentOnCancel by rememberUpdatedState(onCancelReorderDrag)

    val (bgColor, fgColor, borderColor, icon, title) = blockStyle(step.block.type)
    val mainValueText = when (step.block.type) {
        BlockType.TEMPERATURE -> "${step.rawValue}°C"
        BlockType.PUMP -> "${step.rawValue}s"
        BlockType.WAIT -> "${step.rawValue}s"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isDraggingSelf) 0.35f else 1f)
            .onGloballyPositioned { coords ->
                itemOriginRoot = coords.positionInRoot()
                onBoundsUpdated(coords.boundsInRoot())
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // LEGO top interlocking stud
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(5.dp)
                .background(
                    color = borderColor.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
                )
        )

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = bgColor,
            border = BorderStroke(1.5.dp, borderColor),
            shadowElevation = if (isExpanded) 3.dp else 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(step.block.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { localOffset ->
                            currentOnStart(itemOriginRoot + localOffset)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            currentOnMove(dragAmount)
                        },
                        onDragEnd = { currentOnEnd() },
                        onDragCancel = { currentOnCancel() },
                    )
                }
                .clickable { onTapToggleExpand() },
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            Icons.Default.DragIndicator,
                            contentDescription = "Long-press to reorder",
                            tint = fgColor.copy(alpha = 0.6f),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(icon, contentDescription = null, tint = fgColor, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "$stepNumber. $title",
                                style = MaterialTheme.typography.labelLarge,
                                color = fgColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (step.block.type == BlockType.PUMP && step.wasScaled) {
                                Text(
                                    text = "${step.rawValue}s → ${RecipeExecutionEngine.formatSec(step.effectiveValue)}s",
                                    style = TabularNumberStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SbOrange,
                                    ),
                                )
                            }
                        }
                    }

                    Text(
                        text = mainValueText,
                        style = TabularNumberStyle.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = fgColor,
                        ),
                    )
                }

                // Inline quick adjust & delete when tapped
                AnimatedVisibility(visible = isExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RepeatableStepButton(
                                label = "−",
                                onStep = { onAdjustValue(-1) },
                                modifier = Modifier.size(44.dp),
                            )
                            RepeatableStepButton(
                                label = "+",
                                onStep = { onAdjustValue(1) },
                                modifier = Modifier.size(44.dp),
                            )
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete block", tint = DangerRed)
                        }
                    }
                }
            }
        }

        // Vertical interlocking flow stem between stacked blocks
        if (showBottomConnector) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(6.dp)
                    .background(HairlineBorder)
            )
        }
    }
}

@Composable
private fun ToolboxPartCard(
    title: String,
    icon: ImageVector,
    valueText: String,
    accentBg: Color,
    accentFg: Color,
    borderColor: Color,
    extraChipLabel: String? = null,
    onExtraChipClick: (() -> Unit)? = null,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onQuickAppend: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    var cardOriginRoot by remember { mutableStateOf(Offset.Zero) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CrispWhite,
        border = BorderStroke(1.5.dp, borderColor),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                cardOriginRoot = coords.positionInRoot()
            },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Draggable RCX Block Header (press & drag left to stack!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accentBg)
                    .pointerInput(title) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { localOffset ->
                                currentOnDragStart(cardOriginRoot + localOffset)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                currentOnDragMove(dragAmount)
                            },
                            onDragEnd = { currentOnDragEnd() },
                            onDragCancel = { currentOnDragCancel() },
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, contentDescription = null, tint = accentFg, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = accentFg,
                        )
                    }
                    Text(
                        text = valueText,
                        style = TabularNumberStyle.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentFg,
                        ),
                    )
                }
            }

            // Large 46dp - / + controls + optional step toggle + quick add
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RepeatableStepButton(
                        label = "−",
                        onStep = onDecrement,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                    )
                    RepeatableStepButton(
                        label = "+",
                        onStep = onIncrement,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (extraChipLabel != null && onExtraChipClick != null) {
                        Surface(
                            onClick = onExtraChipClick,
                            shape = RoundedCornerShape(6.dp),
                            color = LightSurface,
                            border = BorderStroke(1.dp, HairlineBorder),
                        ) {
                            Text(
                                text = extraChipLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = CharcoalText,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                    } else {
                        Text(
                            text = "Hold header & drag left",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedLabel,
                        )
                    }

                    Surface(
                        onClick = onQuickAppend,
                        shape = RoundedCornerShape(6.dp),
                        color = SbOrangeTint,
                        border = BorderStroke(1.dp, SbOrangeBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add", tint = SbOrange, modifier = Modifier.size(14.dp))
                            Text("Add", style = MaterialTheme.typography.labelSmall, color = SbDeepOrange)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tactile 44dp+ button supporting single tap and accelerated continuous adjustment on long press.
 */
@Composable
private fun RepeatableStepButton(
    label: String,
    onStep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnStep by rememberUpdatedState(onStep)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = LightSurface,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier.pointerInput(Unit) {
            coroutineScope {
                while (true) {
                    awaitPointerEventScope {
                        awaitFirstDown(requireUnconsumed = false)
                        currentOnStep()
                        val holdJob = launch {
                            delay(380L)
                            var interval = 130L
                            while (true) {
                                currentOnStep()
                                delay(interval)
                                interval = (interval - 10L).coerceAtLeast(45L)
                            }
                        }
                        waitForUpOrCancellation()
                        holdJob.cancel()
                    }
                }
            }
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = CharcoalText,
            )
        }
    }
}

@Composable
private fun FloatingDragBlockOverlay(
    type: BlockType,
    value: Int,
    offset: IntOffset,
) {
    val (bgColor, fgColor, borderColor, icon, title) = blockStyle(type)
    val valueStr = if (type == BlockType.TEMPERATURE) "${value}°C" else "${value}s"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(2.dp, SbOrange),
        modifier = Modifier
            .offset { offset }
            .zIndex(50f)
            .shadow(10.dp, RoundedCornerShape(12.dp))
            .width(180.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = fgColor, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, color = fgColor)
            }
            Text(
                text = valueStr,
                style = TabularNumberStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = fgColor),
            )
        }
    }
}

private data class BlockVisualStyle(
    val bg: Color,
    val fg: Color,
    val border: Color,
    val icon: ImageVector,
    val label: String,
)

private fun blockStyle(type: BlockType): BlockVisualStyle = when (type) {
    BlockType.TEMPERATURE -> BlockVisualStyle(
        bg = SbOrange,
        fg = CrispWhite,
        border = SbDeepOrange,
        icon = Icons.Default.Thermostat,
        label = "Temp",
    )

    BlockType.PUMP -> BlockVisualStyle(
        bg = CrispWhite,
        fg = CharcoalText,
        border = SbOrange,
        icon = Icons.Default.Air,
        label = "Pump Air",
    )

    BlockType.WAIT -> BlockVisualStyle(
        bg = WaitSlateBg,
        fg = WaitSlate,
        border = WaitSlate.copy(alpha = 0.45f),
        icon = Icons.Default.HourglassEmpty,
        label = "Wait / Soak",
    )
}
