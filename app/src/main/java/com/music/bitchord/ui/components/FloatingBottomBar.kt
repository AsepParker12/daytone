package com.music.bitchord.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sqrt
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.PI
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

data class BottomTab(
    val label: String,
    val icon: ImageVector,
)

/**
 * The gap between the pill's glass edge and the tabs inside it.
 *
 * Apple's selection sits about 4pt in from its tab bar's edge, measured off
 * the WWDC Liquid Glass frames; it was 8 here, then 6.
 *
 * Shared with [GlassNavBar], which is meant to measure the same as this bar
 * rather than merely near it.
 */
internal val PILL_INSET = 4.dp

/**
 * The tab bar's margin at either side of the screen: Apple's is 19pt, wider
 * than the page's own [BAR_GUTTER].
 */
internal val NAV_BAR_GUTTER = 19.dp

/**
 * How far above [floatingBarInsets] the bar sits: on a gesture inset of 15dp
 * this puts its foot 21dp off the screen's edge, where Apple's is.
 */
internal val NAV_BAR_LIFT = 6.dp

/**
 * How far the floating bars stand off the bottom edge: the system navigation
 * bar's inset, but never less than a gesture bar's.
 *
 * With the gesture hint (or the navigation bar itself) switched off that inset
 * is zero, and the tab bar dropped onto the screen's very edge. It keeps the
 * height it has with the hint showing instead. Three-button navigation is
 * taller than the floor, so it still wins there.
 */
internal val floatingBarInsets: WindowInsets
    @Composable get() = WindowInsets.navigationBars.union(WindowInsets(bottom = GESTURE_BAR_FLOOR))

/** A gesture bar's inset — 45px at the test phone's 3x density. */
private val GESTURE_BAR_FLOOR = 15.dp

/**
 * Each tab's own vertical padding, and the counterweight to [PILL_INSET].
 *
 * The pill has no height of its own — it is whatever its contents come to — so
 * taking 2dp off the inset above would have shortened the whole bar by 4. The
 * same 2dp is added back here instead, which leaves the bar's outer height
 * exactly where it was and moves the boundary rather than the bar. The two
 * numbers are a pair: change one and the bar's height moves unless the other
 * moves against it.
 */
internal val TAB_VERTICAL_PADDING = 6.5.dp

/** The gap between a tab's glyph and its label, in both bars. */
internal val TAB_ICON_LABEL_GAP = 1.dp

/**
 * A tab's glyph box. Apple's glyphs stand 21 to 24pt in a bar 61pt tall, a
 * larger share of it than these had at 25dp in 70; at 28 they come out at
 * Apple's sizes, and with the padding above the bar is 62dp.
 */
internal val TAB_ICON_SIZE = 28.dp

/** A tab's label: Apple's 10pt, letter-spaced as SF Pro Text sets it. */
@Composable
internal fun tabLabelStyle(): TextStyle =
    MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.5.sp)

/**
 * The spring the selection indicator and the tab glyphs both travel on.
 *
 * Damping 0.72 rather than the 0.5 it was: half-damped overshoots two or three
 * times, and a run of diminishing bounces is what makes a control read as a
 * spring rather than as a material. This settles on the second approach — one
 * soft pass beyond the mark and done — which is the difference between bouncy
 * and alive.
 *
 * Stiffness 320 puts the whole movement at roughly a third of a second, quick
 * enough that the tap and the arrival feel like one event.
 */
internal val GlassSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 320f)

/**
 * How far the indicator elongates along its travel, at full stride.
 *
 * This is the part that reads as liquid rather than as a sliding rectangle. A
 * shape crossing a gap under its own momentum does not stay the shape it was:
 * it draws out along the direction it is going and gathers itself back at the
 * end. Driven off how far there is still to go, so it is widest in the middle
 * of the trip and exactly itself once it arrives — no state to keep, and it
 * falls out of a drag for free, since dragging is nothing but a long way still
 * to go.
 *
 * Sixteen percent is enough to be felt and not enough to be caught at: past
 * about a fifth the pill starts reading as a stretched image of itself.
 */
internal const val STRETCH = 0.16f

/**
 * How much of the stretch is taken back out of the indicator's height.
 *
 * Half, not all. Conserving area exactly is what a drop of water does, and it
 * is too much here — the indicator sits behind a glyph that is not deforming
 * with it, and a full counter-squash reads as the pill being crushed rather
 * than drawn. Half keeps the sense of something with a volume to redistribute
 * while leaving the glyph its ground.
 */
internal const val SQUASH = 0.5f

/** One colour per tab; the droplet blends from the old one into the new one. */
private val TAB_COLORS = listOf(
    Color(0xFFA78BFA),
    Color(0xFF29B6F6),
    Color(0xFFFB7185),
    Color(0xFFFBB418),
    Color(0xFF22C59A),
)

private fun tabColor(index: Int): Color = TAB_COLORS[index.coerceAtLeast(0) % TAB_COLORS.size]

private const val DROP_DURATION_MS = 900
private const val TAKEOFF = 0.12f
private const val LAND = 0.66f
private val DROP_BAR_HEIGHT = 64.dp
private val DROP_PEAK = 78.dp

/** How far [t] has got through the slice [from]..[to], in 0..1. */
private fun phase(from: Float, to: Float, t: Float): Float =
    ((t - from) / (to - from)).coerceIn(0f, 1f)

/**
 * Icons only: the colour of the old tab leaves it as a droplet, jumps out of the
 * bar and dives into the tapped icon over a halftone dot field, and the bar gives
 * a small jolt as it lands.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun FloatingBottomBar(
    tabs: List<BottomTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(percent = 50)
    val container = MaterialTheme.colorScheme.surface
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val idleTint = if (useGlass) {
        glassContentColor().copy(alpha = 0.75f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    var fromIndex by remember { mutableIntStateOf(selectedIndex) }
    var toIndex by remember { mutableIntStateOf(selectedIndex) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex == toIndex) return@LaunchedEffect
        fromIndex = toIndex
        toIndex = selectedIndex
        if (reduceAnimation) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(DROP_DURATION_MS, easing = LinearEasing))
        }
    }

    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentLastIndex by rememberUpdatedState(tabs.lastIndex)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    var rowWidth by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .windowInsetsPadding(floatingBarInsets)
            .padding(horizontal = NAV_BAR_GUTTER)
            .padding(bottom = NAV_BAR_LIFT)
            .fillMaxWidth()
            .height(DROP_BAR_HEIGHT)
            .graphicsLayer {
                val hit = phase(LAND, 1f, progress.value)
                val wave = sin(hit * PI.toFloat() * 2f) * (1f - hit)
                translationY = wave * 6.dp.toPx()
                rotationZ = wave * 1.6f * if (toIndex < tabs.size / 2) -1f else 1f
            },
    ) {
        // The glass is its own layer so its clip does not cut off the droplet.
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(pillShape)
                .then(
                    if (reduceDynamicBlur) {
                        Modifier.background(container)
                    } else if (useGlass) {
                        Modifier.liquidGlass(shape = pillShape)
                    } else {
                        Modifier.optimizedHazeEffect(
                            state = hazeState,
                            style = HazeMaterials.regular(container),
                        )
                    },
                )
                .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, pillShape),
        )

        // Dots behind the icons; it may draw outside the bar.
        Canvas(Modifier.matchParentSize()) {
            if (tabs.isEmpty()) return@Canvas
            val t = progress.value
            val step = size.width / tabs.size
            val moving = t < 1f
            if (moving) {
                drawHalftone(step * (fromIndex + 0.5f), tabColor(fromIndex), 1f - phase(0f, 0.25f, t))
            }
            val spread = if (moving) phase(LAND - 0.06f, 0.92f, t) else 1f
            drawHalftone(step * (toIndex + 0.5f), tabColor(toIndex), spread)
        }

        Row(
            modifier = Modifier
                .matchParentSize()
                .onSizeChanged { rowWidth = it.width }
                .pointerInput(Unit) {
                    var x = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { x = it.x },
                        onDragEnd = {
                            if (rowWidth > 0 && currentLastIndex >= 0) {
                                val index = (x / rowWidth * (currentLastIndex + 1)).toInt()
                                    .coerceIn(0, currentLastIndex)
                                if (index != currentSelectedIndex) currentOnTabSelected(index)
                            }
                        },
                        onHorizontalDrag = { change, _ -> x = change.position.x },
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(DROP_BAR_HEIGHT)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (!selected) haptics.play(Haptic.Select)
                            onTabSelected(index)
                        },
                ) {
                    val t = progress.value
                    val fill = when (index) {
                        toIndex -> phase(LAND - 0.04f, LAND + 0.1f, t)
                        fromIndex -> 1f - phase(0f, 0.2f, t)
                        else -> 0f
                    }
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = lerp(idleTint, tabColor(index), fill),
                        modifier = Modifier
                            .size(TAB_ICON_SIZE)
                            .graphicsLayer {
                                // Squash on impact, then spring back.
                                val hit = if (index == toIndex) {
                                    phase(LAND, 1f, progress.value)
                                } else {
                                    0f
                                }
                                val squash = sin(hit * PI.toFloat() * 3f) * (1f - hit) * 0.28f
                                val grow = 1f + 0.12f * fill
                                scaleX = grow * (1f + squash)
                                scaleY = grow * (1f - squash)
                            },
                    )
                }
            }
        }

        // The droplet and its splash fly above everything.
        Canvas(Modifier.matchParentSize()) {
            val t = progress.value
            if (tabs.isEmpty() || t >= 1f) return@Canvas
            val step = size.width / tabs.size
            drawDroplet(
                t = t,
                startX = step * (fromIndex + 0.5f),
                endX = step * (toIndex + 0.5f),
                from = tabColor(fromIndex),
                to = tabColor(toIndex),
            )
        }
    }
}

private fun DrawScope.drawHalftone(cx: Float, color: Color, strength: Float) {
    if (strength <= 0f) return
    val cy = size.height / 2f
    val halfW = 31.dp.toPx()
    val halfH = 30.dp.toPx()
    val spacing = 5.2.dp.toPx()
    for (i in -6..6) {
        for (j in -5..5) {
            val dx = i * spacing / halfW
            val dy = j * spacing / halfH
            val dist = sqrt(dx * dx + dy * dy)
            if (dist < 1f) {
                drawCircle(
                    color = color,
                    radius = (1.9f - dist).dp.toPx(),
                    center = Offset(cx + i * spacing, cy + j * spacing),
                    alpha = 0.75f * (1f - dist * dist) * strength,
                )
            }
        }
    }
}

private fun DrawScope.drawDroplet(t: Float, startX: Float, endX: Float, from: Color, to: Color) {
    val cy = size.height / 2f
    val startY = cy - 8.dp.toPx()
    val endY = cy - 4.dp.toPx()
    val peakY = cy - DROP_PEAK.toPx()

    // Cubic curve: straight up out of the old icon, straight down into the new one.
    fun point(s: Float): Offset {
        val u = 1f - s
        val x = u * u * u * startX + 3 * u * u * s * startX +
            3 * u * s * s * endX + s * s * s * endX
        val y = u * u * u * startY + 3 * u * u * s * peakY +
            3 * u * s * s * peakY + s * s * s * endY
        return Offset(x, y)
    }

    val s = phase(TAKEOFF, LAND, t)
    val grow = minOf(phase(0f, TAKEOFF + 0.06f, t), 1f - phase(LAND, LAND + 0.06f, t))
    if (grow > 0f) {
        val color = lerp(from, to, s)
        val radius = 6.5.dp.toPx() * grow
        drawCircle(color, radius, point(s))
        for (k in 1..7) {
            val back = s - k * 0.022f
            if (back <= 0f) break
            drawCircle(color, radius * (0.85f - k * 0.1f), point(back))
        }
    }

    val splash = phase(LAND, LAND + 0.22f, t)
    if (splash > 0f && splash < 1f) {
        for (k in 0 until 6) {
            val angle = PI * (1.12 + k * 0.152)
            val reach = (12f + 20f * splash).dp.toPx()
            drawCircle(
                color = to,
                radius = 2.2.dp.toPx() * (1f - splash),
                center = Offset(
                    endX + (cos(angle) * reach).toFloat(),
                    cy + (sin(angle) * reach).toFloat() + 10.dp.toPx() * splash * splash,
                ),
            )
        }
    }
}
