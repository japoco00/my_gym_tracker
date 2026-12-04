package com.jacopo.mygymtracker.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/** Which way along the dock the user moved: [FORWARD] to a later tab, toward the right. */
enum class TabDirection(val sign: Int) { FORWARD(1), BACKWARD(-1) }

/**
 * A tab screen arriving from another tab, [direction] along the dock. Like pages, its elements come in from
 * the side the user moved toward with [tabCascade], tied to [visibilityScope], the screen's nav transition,
 * so predictive back scrubs them and the transition lasts until they land.
 */
class TabEntrance(val direction: TabDirection, val visibilityScope: AnimatedVisibilityScope) {
    private var elements = 0

    /**
     * Whether the user has scrolled the screen. Elements composed after that were scrolled in, so they just
     * appear: joining the cascade would keep the entrance running, and a fling would slide every row in.
     */
    var isScrolled = false
        private set

    /** Attach above the screen's scrollables to set [isScrolled]. */
    val scrollListener: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            isScrolled = true
            return Offset.Zero
        }
    }

    /**
     * Each element's place on screen, counted in composition order, so screens compose their [tabCascade]
     * elements in reading order (a Scaffold's top bar before its content, list items top to bottom). Counting
     * in composition is deliberate: an abandoned composition can skip a place, which costs one extra step.
     */
    fun nextPlace(): Int = elements++
}

/** Set on a tab screen entered from another tab; null otherwise, which turns [tabCascade] and [tabSpinIn] off. */
val LocalTabEntrance = staticCompositionLocalOf<TabEntrance?> { null }

/** Whether this tab screen was entered from another tab, so its elements cascade in. */
@Composable
@ReadOnlyComposable
fun isEnteredFromTab(): Boolean = LocalTabEntrance.current != null

/**
 * The container color of every tab screen's Scaffold. On a tab switch the new tab stays still on top while
 * the old one slides out beneath it, so an opaque container would hide that exit; the app shell paints the
 * background and sets the content color instead.
 */
val TabScreenContainerColor = Color.Transparent

private const val CascadeStepMillis = 28
private const val CascadeMaxSteps = 8
private val CascadeDistance = 90.dp

/**
 * Slides this element in from the side the user moved toward in the dock, fading in, a beat after the
 * element above it. Elements that compose once the entrance has landed or the user has scrolled just appear.
 */
@Composable
fun Modifier.tabCascade(): Modifier {
    val entrance = LocalTabEntrance.current ?: return this
    val distance = with(LocalDensity.current) { CascadeDistance.roundToPx() } * entrance.direction.sign
    val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    // Decided once per element, so one already sliding in finishes when the user starts scrolling.
    val enter = remember(entrance) {
        if (entrance.isScrolled) {
            null
        } else {
            val delay = entrance.nextPlace().coerceAtMost(CascadeMaxSteps) * CascadeStepMillis
            fadeIn(fade.delayed(delay)) + slideInHorizontally(slide.delayed(delay)) { distance }
        }
    } ?: return this
    return then(with(entrance.visibilityScope) { Modifier.animateEnterExit(enter, ExitTransition.None) })
}

/** Grows and unwinds this decoration into place on the slow spring when the tab is entered from another tab. */
@Composable
fun Modifier.tabSpinIn(): Modifier {
    val entrance = LocalTabEntrance.current ?: return this
    val progress by entrance.visibilityScope.transition.animateFloat(
        transitionSpec = { MaterialTheme.motionScheme.slowSpatialSpec() },
        label = "tabSpinIn",
    ) { if (it == EnterExitState.PreEnter) 0f else 1f }
    return graphicsLayer {
        alpha = progress.coerceIn(0f, 1f)
        scaleX = lerp(0.4f, 1f, progress)
        scaleY = scaleX
        rotationZ = lerp(-60f, 0f, progress)
    }
}

/** This spec, started [delayMillis] later. Compose only offers delays on tweens, not on springs. */
private fun <T> FiniteAnimationSpec<T>.delayed(delayMillis: Int): FiniteAnimationSpec<T> =
    if (delayMillis == 0) this else DelayedSpec(this, delayMillis * 1_000_000L)

private class DelayedSpec<T>(val spec: FiniteAnimationSpec<T>, val delayNanos: Long) : FiniteAnimationSpec<T> {
    override fun <V : AnimationVector> vectorize(converter: TwoWayConverter<T, V>): VectorizedFiniteAnimationSpec<V> =
        DelayedVectorizedSpec(spec.vectorize(converter), delayNanos)
}

private class DelayedVectorizedSpec<V : AnimationVector>(
    val spec: VectorizedFiniteAnimationSpec<V>,
    val delayNanos: Long,
) : VectorizedFiniteAnimationSpec<V> {
    override fun getValueFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V =
        if (playTimeNanos < delayNanos) {
            initialValue
        } else {
            spec.getValueFromNanos(playTimeNanos - delayNanos, initialValue, targetValue, initialVelocity)
        }

    override fun getVelocityFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V =
        if (playTimeNanos < delayNanos) {
            initialVelocity
        } else {
            spec.getVelocityFromNanos(playTimeNanos - delayNanos, initialValue, targetValue, initialVelocity)
        }

    override fun getDurationNanos(initialValue: V, targetValue: V, initialVelocity: V): Long =
        delayNanos + spec.getDurationNanos(initialValue, targetValue, initialVelocity)
}
