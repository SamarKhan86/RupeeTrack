package com.rupeetrack.app.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize

/**
 * Shared motion tokens for RupeeTrack's Jetpack Compose UI.
 * Prioritizes fast, interruptible, non-bouncy transitions suited for a daily-driver finance app.
 */
object RupeeTrackMotion {
    val EaseOutDecel: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    val ProgressSpring: FiniteAnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    val CardResizeSpring: FiniteAnimationSpec<IntSize> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun expandFadeIn(
        expandMs: Int = 180,
        fadeMs: Int = 150,
        expandFrom: Alignment.Vertical = Alignment.Top
    ): EnterTransition = expandVertically(
        animationSpec = tween(durationMillis = expandMs, easing = EaseOutDecel),
        expandFrom = expandFrom
    ) + fadeIn(animationSpec = tween(durationMillis = fadeMs))

    fun shrinkFadeOut(
        shrinkMs: Int = 140,
        fadeMs: Int = 110,
        shrinkTowards: Alignment.Vertical = Alignment.Top
    ): ExitTransition = shrinkVertically(
        animationSpec = tween(durationMillis = shrinkMs, easing = EaseOutDecel),
        shrinkTowards = shrinkTowards
    ) + fadeOut(animationSpec = tween(durationMillis = fadeMs))

    fun iconSwapTransform(): ContentTransform = ContentTransform(
        targetContentEnter = fadeIn(tween(durationMillis = 150)) +
            scaleIn(tween(durationMillis = 150, easing = EaseOutDecel), initialScale = 0.90f),
        initialContentExit = fadeOut(tween(durationMillis = 120)) +
            scaleOut(tween(durationMillis = 120), targetScale = 0.90f),
        sizeTransform = SizeTransform(clip = false)
    )

    fun colorTween(durationMs: Int = 180): FiniteAnimationSpec<Color> =
        tween(durationMillis = durationMs, easing = EaseOutDecel)
}
