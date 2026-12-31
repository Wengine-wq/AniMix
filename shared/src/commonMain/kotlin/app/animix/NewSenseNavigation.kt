package app.animix

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow as TextShadow
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.animix.ui.components.focusOutline
import app.animix.ui.components.navigationGlass
import app.animix.ui.components.navigationSelection
import app.animix.ui.components.navigationGlyphRefraction
import app.animix.ui.components.rememberHaptics
import app.animix.ui.navigation.Tab
import app.animix.ui.theme.AniMixTheme
import app.animix.ui.theme.LocalUiPerformance
import app.animix.ui.theme.animateMotionColorAsState
import app.animix.ui.theme.animateMotionFloatAsState
import kotlin.math.abs
import kotlin.math.roundToInt

/** Fixed tab positions let the glass lift and travel independently from their labels. */
@Composable
fun NewSenseNavigation(
    selectedTab: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AniMixTheme.colors
    val shape = AniMixTheme.shapes.pill
    val performance = LocalUiPerformance.current
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    val tabs = remember { Tab.entries.filterNot { it == Tab.Profile } }
    val profileSelected = selectedTab == Tab.Profile
    var lastRailTab by remember { mutableStateOf(Tab.Home) }
    SideEffect { if (!profileSelected) lastRailTab = selectedTab }
    val lastCenter = tabs.size - 0.5f
    val selected by rememberUpdatedState(selectedTab)
    val select by rememberUpdatedState(onSelect)
    var grabbed by remember { mutableStateOf(false) }
    var dragCenter by remember { mutableFloatStateOf(Float.NaN) }
    var releaseCenter by remember { mutableFloatStateOf(Float.NaN) }
    val hoveredTab by remember(tabs) {
        derivedStateOf { dragCenter.takeIf(Float::isFinite)?.toInt()?.let(tabs::getOrNull) }
    }
    val target = (if (profileSelected) lastRailTab else selectedTab).ordinal + 0.5f
    val position = remember { Animatable(target) }
    val dragging = dragCenter.isFinite()
    LaunchedEffect(target, dragging, performance.animations) {
        if (dragging) return@LaunchedEffect
        if (releaseCenter.isFinite()) {
            position.snapTo(releaseCenter)
            releaseCenter = Float.NaN
        }
        if (performance.animations) position.animateTo(target, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 850f))
        else position.snapTo(target)
    }
    fun lensCenter() = (dragCenter.takeIf(Float::isFinite) ?: releaseCenter.takeIf(Float::isFinite) ?: position.value)
        .coerceIn(0.5f, lastCenter)
    val lift = animateMotionFloatAsState(if (grabbed && performance.animations && performance.liquid) 1f else 0f,
        spring(dampingRatio = 0.76f, stiffness = 440f))
    val fontExtra = with(LocalDensity.current) { (11.sp.toDp() - 11.dp).coerceAtLeast(0.dp) }
    val slotHeight = 54.dp + fontExtra
    val barHeight = slotHeight + 6.dp
    val labelStyle = AniMixTheme.type.micro.copy(
        fontSize = 11.sp, lineHeight = 13.sp, textAlign = TextAlign.Center,
        shadow = TextShadow(colors.background.copy(alpha = 0.62f), Offset(0f, 1f), 2f),
    )
    fun lensSize(width: Int, height: Int, density: Density): Pair<Int, Int> = with(density) {
        val margin = 4.dp.toPx()
        val slot = (width - 2 * margin).coerceAtLeast(1f) / tabs.size
        val raised = lift.value.coerceIn(0f, 1.08f)
        val lensWidth = ((slot - 3.dp.toPx()) * (1f - 0.045f * raised))
            .roundToInt().coerceIn(1, width)
        val lensHeight = (height - 10.dp.toPx() + 18.dp.toPx() * raised).roundToInt().coerceAtLeast(1)
        lensWidth to lensHeight
    }
    fun lensLeft(width: Int, lensWidth: Int, density: Density): Float = with(density) {
        val margin = 4.dp.toPx()
        val slot = (width - 2 * margin).coerceAtLeast(1f) / tabs.size
        val center = margin + lensCenter() * slot
        (center - lensWidth / 2f).coerceIn(0f, (width - lensWidth).toFloat())
    }
    fun lensBounds(width: Int, height: Int, density: Density): Rect {
        if (width <= 0 || height <= 0 || profileSelected) return Rect.Zero
        val (lensWidth, lensHeight) = lensSize(width, height, density)
        val x = lensLeft(width, lensWidth, density)
        val y = (height - lensHeight) / 2f
        return Rect(x, y, x + lensWidth, y + lensHeight)
    }

    val drag = Modifier.pointerInput(focus) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (selected == Tab.Profile) return@awaitEachGesture
            val width = size.width / tabs.size.toFloat()
            if (width <= 0f) return@awaitEachGesture
            val grab = down.position.x / width
            val original = lensCenter()
            if (abs(grab - original) >= 0.5f) return@awaitEachGesture

            grabbed = true
            var moving = false
            try {
                // Observe the press before the tab's own click handler. A child can consume a tap
                // or cancel its click without affecting the held lens.
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (moving && change.changedToUpIgnoreConsumed()) {
                            change.consume()
                            val next = tabs[dragCenter.toInt().coerceIn(tabs.indices)]
                            if (next != selected) {
                                haptics.tick()
                                select(next)
                            }
                        }
                        break
                    }
                    val delta = change.position - down.position
                    if (!moving) {
                        val slop = viewConfiguration.touchSlop
                        if (abs(delta.y) > slop && abs(delta.y) > abs(delta.x)) break
                        if (abs(delta.x) < slop) continue
                        moving = true
                        focus.clearFocus()
                    }
                    dragCenter = (original + change.position.x / width - grab).coerceIn(0.5f, lastCenter)
                    change.consume()
                }
            } finally {
                if (dragCenter.isFinite()) releaseCenter = dragCenter
                dragCenter = Float.NaN
                grabbed = false
            }
        }
    }

    val railShadow = Shadow(radius = 15.dp, color = Color.Black.copy(alpha = if (colors.isDark) 0.23f else 0.09f),
        offset = DpOffset(0.dp, 4.dp))
    Row(modifier.padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 428.dp).fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).pointerInput(Unit) {
            // The track owns hits in its rim even though the optical surface shares hits with siblings.
            awaitPointerEventScope { while (true) awaitPointerEvent() }
        }) {
            Box(Modifier.matchParentSize().dropShadow(shape, railShadow).navigationGlass())
            if (!profileSelected) Box(Modifier.matchParentSize().layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                if (width == 0 || height == 0) return@layout layout(width, height) {}
                val (lensWidth, lensHeight) = lensSize(width, height, this)
                val lens = measurable.measure(Constraints.fixed(lensWidth, lensHeight))
                val top = (height - lensHeight) / 2f
                val density = this
                layout(width, height) {
                    val left = lensLeft(width, lensWidth, density)
                    val x = left.roundToInt()
                    val y = top.roundToInt()
                    lens.placeWithLayer(x, y) {
                        translationX = left - x
                        translationY = top - y
                    }
                }
            }.dropShadow(shape, Shadow(radius = 9.dp, color = Color.Black.copy(alpha = 0.16f * lift.value.coerceIn(0f, 1f))))
                .navigationSelection(lift = { lift.value }))
            val glyphs = if (performance.liquid && performance.animations && !profileSelected) {
                Modifier.navigationGlyphRefraction(::lensBounds) { lift.value.coerceIn(0f, 1f) }
            } else Modifier
            Row(Modifier.fillMaxWidth().then(glyphs).padding(horizontal = 4.dp, vertical = 3.dp).height(slotHeight)
                .then(drag)) {
                for (tab in tabs) {
                    NavigationTab(tab, tab == selectedTab, labelStyle, Modifier.weight(1f).fillMaxHeight(),
                        tinted = if (performance.liquid) (hoveredTab ?: selectedTab) == tab else tab == selectedTab) { onSelect(tab) }
                }
            }
        }
        Box(Modifier.size(barHeight.coerceAtMost(68.dp)), contentAlignment = Alignment.Center) {
            val surface = Modifier.matchParentSize().dropShadow(CircleShape, railShadow)
            Box(surface.navigationGlass(CircleShape))
            if (profileSelected) Box(Modifier.matchParentSize().navigationSelection(CircleShape))
            NavigationTab(Tab.Profile, profileSelected, labelStyle, Modifier.matchParentSize(), CircleShape, showLabel = false) { onSelect(Tab.Profile) }
        }
    }
}

@Composable
private fun NavigationTab(tab: Tab, selected: Boolean, labelStyle: androidx.compose.ui.text.TextStyle,
    modifier: Modifier, shape: androidx.compose.ui.graphics.Shape = AniMixTheme.shapes.pill,
    showLabel: Boolean = true, tinted: Boolean = selected, onSelect: () -> Unit) {
    val colors = AniMixTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    val tint by animateMotionColorAsState(if (tinted) colors.accent else colors.textPrimary.copy(alpha = 0.90f))
    Column(modifier.selectable(selected, interaction, indication = null, role = Role.Tab) {
        if (!selected) haptics.tick()
        onSelect()
    }.focusOutline(interaction, shape).padding(horizontal = 3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(tab.icon, if (showLabel) null else tab.label, Modifier.size(if (showLabel) 21.dp else 24.dp), tint = tint)
        if (showLabel) BasicText(tab.label, style = labelStyle.copy(color = tint), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
