package app.lumen.epubreader.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.Alignment

/**
 * Centralized fluid motion system for Lector Perenne.
 *
 * Uses emphasized accelerated-deceleration curves ("lentitud acelerada"):
 * immediate brisk onset with a silky, unhurried settling glide and zero harsh snaps.
 */
object LumenMotion {
    /** Quintic-inspired fast onset + velvety long settle. */
    val FluidEasing: Easing = CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f)

    /** Balanced fluid expansion/collapse curve (neither sluggish nor twitchy). */
    val EmphasizedEasing: Easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

    /** Graceful accelerated exit with cushioned ending. */
    val SoftExitEasing: Easing = CubicBezierEasing(0.40f, 0.0f, 0.20f, 1.0f)

    fun <T> fluidSpec(durationMillis: Int = 380): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = FluidEasing)

    fun <T> expandSpec(durationMillis: Int = 380): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = EmphasizedEasing)

    fun <T> pressSpec(durationMillis: Int = 220): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = FluidEasing)

    fun <T> fluidSpring(
        dampingRatio: Float = 0.88f,
        stiffness: Float = 260f,
    ): SpringSpec<T> = spring(
        dampingRatio = dampingRatio,
        stiffness = stiffness,
    )

    val pageTurnSpec: FiniteAnimationSpec<Float> =
        tween(durationMillis = 360, easing = FluidEasing)

    val ambientHudEnter: EnterTransition =
        fadeIn(tween(340, easing = FluidEasing)) +
            slideInVertically(tween(360, easing = FluidEasing)) { -it / 4 }

    val ambientHudExit: ExitTransition =
        fadeOut(tween(220, easing = SoftExitEasing)) +
            slideOutVertically(tween(240, easing = SoftExitEasing)) { -it / 4 }

    val topBarEnter: EnterTransition =
        fadeIn(tween(340, easing = FluidEasing)) +
            slideInVertically(tween(380, easing = FluidEasing)) { -it / 2 }

    val topBarExit: ExitTransition =
        fadeOut(tween(220, easing = SoftExitEasing)) +
            slideOutVertically(tween(260, easing = SoftExitEasing)) { -it / 2 }

    val bottomBarEnter: EnterTransition =
        fadeIn(tween(350, easing = FluidEasing)) +
            slideInVertically(tween(400, easing = FluidEasing)) { it / 2 }

    val bottomBarExit: ExitTransition =
        fadeOut(tween(230, easing = SoftExitEasing)) +
            slideOutVertically(tween(270, easing = SoftExitEasing)) { it / 2 }

    val collapsibleEnter: EnterTransition =
        fadeIn(tween(340, easing = FluidEasing)) +
            expandVertically(
                animationSpec = tween(400, easing = FluidEasing),
                expandFrom = Alignment.Top,
            )

    val collapsibleExit: ExitTransition =
        fadeOut(tween(220, easing = SoftExitEasing)) +
            shrinkVertically(
                animationSpec = tween(300, easing = SoftExitEasing),
                shrinkTowards = Alignment.Top,
            )

    val orbEnter: EnterTransition =
        fadeIn(tween(320, easing = FluidEasing)) +
            scaleIn(tween(380, easing = FluidEasing), initialScale = 0.78f)

    val orbExit: ExitTransition =
        fadeOut(tween(210, easing = SoftExitEasing)) +
            scaleOut(tween(260, easing = SoftExitEasing), targetScale = 0.84f)

    fun screenTransition(): ContentTransform =
        (fadeIn(tween(380, easing = FluidEasing)) +
            scaleIn(tween(420, easing = FluidEasing), initialScale = 0.975f))
            .togetherWith(
                fadeOut(tween(230, easing = SoftExitEasing)) +
                    scaleOut(tween(260, easing = SoftExitEasing), targetScale = 1.015f)
            )

    fun tabTransition(forward: Boolean): ContentTransform {
        val dir = if (forward) 1 else -1
        return (fadeIn(tween(320, easing = FluidEasing)) +
            slideInHorizontally(tween(360, easing = FluidEasing)) { (it * 0.08f * dir).toInt() })
            .togetherWith(
                fadeOut(tween(200, easing = SoftExitEasing)) +
                    slideOutHorizontally(tween(240, easing = SoftExitEasing)) { (-it * 0.06f * dir).toInt() }
            )
    }
}
