package eu.kanade.tachiyomi.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.roundToInt

private val FloatingBarShape = RoundedCornerShape(50)

private class FloatingBarLayoutMetrics(count: Int) {
    var rowCoords: LayoutCoordinates? = null
    val itemCoords = arrayOfNulls<LayoutCoordinates>(count)
    var tick by mutableIntStateOf(0)

    fun onRowPlaced(coords: LayoutCoordinates) {
        rowCoords = coords
        tick++
    }

    fun onItemPlaced(index: Int, coords: LayoutCoordinates) {
        if (index in itemCoords.indices) {
            itemCoords[index] = coords
            tick++
        }
    }

    fun itemBounds(index: Int): Pair<Float, Float>? {
        val rc = rowCoords ?: return null
        val ic = itemCoords.getOrNull(index) ?: return null
        if (!rc.isAttached || !ic.isAttached) return null
        val left = rc.localPositionOf(ic, Offset.Zero).x
        val width = ic.size.width.toFloat()
        return left to width
    }

    fun slotBounds(slot: Float, count: Int): Pair<Float, Float>? {
        if (count <= 0) return null
        val clamped = slot.coerceIn(0f, (count - 1).toFloat())
        val i0 = clamped.toInt().coerceIn(0, count - 1)
        val i1 = (i0 + 1).coerceAtMost(count - 1)
        val frac = (clamped - i0).coerceIn(0f, 1f)
        val b0 = itemBounds(i0) ?: return null
        val b1 = itemBounds(i1) ?: return null
        return lerp(b0.first, b1.first, frac) to lerp(b0.second, b1.second, frac)
    }

    fun slotForX(localX: Float, count: Int): Float? {
        if (count <= 0) return null
        val centers = (0 until count).mapNotNull { idx ->
            itemBounds(idx)?.let { (left, w) -> left + w * 0.5f }
        }
        if (centers.size != count) return null
        if (count == 1) return 0f
        if (localX <= centers.first()) return 0f
        if (localX >= centers.last()) return (count - 1).toFloat()
        for (i in 0 until count - 1) {
            val c0 = centers[i]
            val c1 = centers[i + 1]
            if (localX <= c1) {
                val span = (c1 - c0).coerceAtLeast(1f)
                return i + ((localX - c0) / span).coerceIn(0f, 1f)
            }
        }
        return (count - 1).toFloat()
    }
}

@Composable
fun FloatingNavBar(
    tabs: List<TopLevelRoute>,
    selectedTab: TopLevelRoute,
    onTabSelected: (TopLevelRoute) -> Unit,
    onTabReselected: (TopLevelRoute) -> Unit,
    badgeProvider: @Composable (TopLevelRoute) -> (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val colorScheme = MaterialTheme.colorScheme
    val metrics = remember(tabs) { FloatingBarLayoutMetrics(tabs.size) }

    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val animatedSlot = remember { Animatable(selectedIndex.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var dragSlot by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    var hoveredIndex by remember { mutableIntStateOf(selectedIndex) }

    LaunchedEffect(selectedIndex, isDragging) {
        if (!isDragging) {
            animatedSlot.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.8f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    val pillColor by animateColorAsState(
        targetValue = colorScheme.primaryContainer,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "floatingNavPillColor",
    )
    val dragThresholdPx = with(density) { 10.dp.toPx() }
    val activeSlot = if (isDragging) dragSlot else animatedSlot.value
    val activeIndex = if (isDragging) hoveredIndex else selectedIndex

    Surface(
        modifier = modifier,
        shape = FloatingBarShape,
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        shadowElevation = 8.dp,
        tonalElevation = 4.dp,
        border = BorderStroke(
            width = 1.dp,
            color = colorScheme.outlineVariant.copy(alpha = 0.35f),
        ),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .onPlaced { metrics.onRowPlaced(it) }
                .pointerInput(tabs) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        var dragging = false
                        var currentHover = selectedIndex

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (dragging) {
                                    change.consume()
                                    val targetTab = tabs[currentHover.coerceIn(0, tabs.lastIndex)]
                                    if (targetTab != selectedTab) {
                                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                        onTabSelected(targetTab)
                                    } else {
                                        onTabReselected(targetTab)
                                    }
                                    isDragging = false
                                }
                                break
                            }
                            val dx = abs(change.position.x - startX)
                            if (!dragging && dx > dragThresholdPx) {
                                dragging = true
                                isDragging = true
                            }
                            if (dragging) {
                                change.consume()
                                val projected = metrics.slotForX(change.position.x, tabs.size)
                                if (projected != null) {
                                    dragSlot = projected
                                    val nextHover = projected.roundToInt().coerceIn(0, tabs.lastIndex)
                                    if (nextHover != currentHover) {
                                        currentHover = nextHover
                                        hoveredIndex = nextHover
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }
                        }
                    }
                }
                .drawBehind {
                    // Observe layout tick so pill redraws after item label expansion settles.
                    metrics.tick
                    val bounds = metrics.slotBounds(activeSlot, tabs.size) ?: return@drawBehind
                    val (left, width) = bounds
                    val height = size.height
                    val radius = height * 0.5f
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(left, 0f),
                        size = Size(width, height),
                        cornerRadius = CornerRadius(radius, radius),
                    )
                },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, tab ->
                val isSelected = index == activeIndex
                val options = tab.options(isSelected)
                val badge = badgeProvider(tab)
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        colorScheme.onPrimaryContainer
                    } else {
                        colorScheme.onSurfaceVariant
                    },
                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "floatingNavItemContent",
                )
                val interactionSource = remember { MutableInteractionSource() }

                CompositionLocalProvider(LocalContentColor provides contentColor) {
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(FloatingBarShape)
                            .onPlaced { metrics.onItemPlaced(index, it) }
                            .semantics { selected = isSelected }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    if (tab != selectedTab) {
                                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                        onTabSelected(tab)
                                    } else {
                                        onTabReselected(tab)
                                    }
                                },
                            )
                            .padding(horizontal = if (isSelected) 16.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (badge != null) {
                            BadgedBox(badge = { badge() }) {
                                Icon(
                                    painter = options.icon,
                                    contentDescription = options.title,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        } else {
                            Icon(
                                painter = options.icon,
                                contentDescription = options.title,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        AnimatedVisibility(
                            visible = isSelected,
                            enter = fadeIn() + expandHorizontally(),
                            exit = fadeOut() + shrinkHorizontally(),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = options.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
