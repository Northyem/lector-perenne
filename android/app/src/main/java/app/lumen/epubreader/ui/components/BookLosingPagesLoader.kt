package app.lumen.epubreader.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import app.lumen.epubreader.ui.theme.LumenMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Symmetrical animated loader for Lector Perenne depicting a centered open book
 * whose loose pages emerge symmetrically from inside the spine outward in a seamless loop.
 *
 * When [pullProgress] is non-null (0f..1.25f), pages emerge symmetrically in direct
 * proportion to the user's pull gesture.
 */
@Composable
fun BookLosingPagesLoader(
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    pullProgress: Float? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val glass = LocalGlassPalette.current
    val coverFill = glass.seedPrimary
    val coverStroke = accentColor
    val pageLight = if (glass.menuIsDark) Color(0xFFF2F9FF) else Color(0xFFFFFFFF)
    val pageMid = if (glass.menuIsDark) Color(0xFFC6E2FC) else Color(0xFFDCEEFF)
    val textLineBase = if (glass.menuIsDark) Color(0xFF5591CD) else coverFill

    val animatedPhase = if (pullProgress == null) {
        val transition = rememberInfiniteTransition(label = "book_losing_pages")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "book_phase",
        )
        value
    } else {
        pullProgress.coerceIn(0f, 1.3f)
    }

    val reusablePath = remember { Path() }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val baseStroke = (w * 0.022f).coerceIn(1.2f, 3.2f)
        val thinStroke = (baseStroke * 0.72f).coerceAtLeast(1.0f)
        val drawLines = w >= 58f

        val sx = 0.50f * w
        val sy = 0.62f * h
        val bobY = if (pullProgress == null) {
            (0.014 * h * sin(animatedPhase * 2.0 * PI)).toFloat()
        } else {
            (-0.015f * h * animatedPhase.coerceIn(0f, 1f))
        }

        fun bookPt(rx: Float, ry: Float): Offset = Offset(sx + rx * w, sy + bobY + ry * h)

        // 1) Symmetrical hardcover base
        reusablePath.reset()
        val cLeftTop = bookPt(-0.27f, -0.06f)
        val cSpineTop = bookPt(0.0f, 0.05f)
        val cRightTop = bookPt(0.27f, -0.06f)
        val cRightBot = bookPt(0.25f, 0.02f)
        val cSpineBot = bookPt(0.0f, 0.11f)
        val cLeftBot = bookPt(-0.25f, 0.02f)
        reusablePath.moveTo(cLeftTop.x, cLeftTop.y)
        val c1 = bookPt(-0.14f, 0.00f)
        reusablePath.quadraticTo(c1.x, c1.y, cSpineTop.x, cSpineTop.y)
        val c2 = bookPt(0.14f, 0.00f)
        reusablePath.quadraticTo(c2.x, c2.y, cRightTop.x, cRightTop.y)
        reusablePath.lineTo(cRightBot.x, cRightBot.y)
        val c3 = bookPt(0.13f, 0.07f)
        reusablePath.quadraticTo(c3.x, c3.y, cSpineBot.x, cSpineBot.y)
        val c4 = bookPt(-0.13f, 0.07f)
        reusablePath.quadraticTo(c4.x, c4.y, cLeftBot.x, cLeftBot.y)
        reusablePath.close()

        drawPath(reusablePath, color = coverFill)
        drawPath(
            reusablePath,
            color = coverStroke,
            style = Stroke(width = baseStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // 2) Left page stack
        reusablePath.reset()
        val lStart = bookPt(0.0f, 0.02f)
        val lC1 = bookPt(-0.07f, -0.10f)
        val lC2 = bookPt(-0.17f, -0.15f)
        val lTop = bookPt(-0.24f, -0.11f)
        val lBot = bookPt(-0.23f, -0.03f)
        val lMid = bookPt(-0.11f, 0.01f)
        val lEnd = bookPt(0.0f, 0.06f)
        reusablePath.moveTo(lStart.x, lStart.y)
        reusablePath.cubicTo(lC1.x, lC1.y, lC2.x, lC2.y, lTop.x, lTop.y)
        reusablePath.lineTo(lBot.x, lBot.y)
        reusablePath.quadraticTo(lMid.x, lMid.y, lEnd.x, lEnd.y)
        reusablePath.close()
        drawPath(reusablePath, color = pageLight)
        drawPath(
            reusablePath,
            color = coverStroke.copy(alpha = 0.85f),
            style = Stroke(width = thinStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // 3) Right page stack (exact mirror)
        reusablePath.reset()
        val rStart = bookPt(0.0f, 0.02f)
        val rC1 = bookPt(0.07f, -0.10f)
        val rC2 = bookPt(0.17f, -0.15f)
        val rTop = bookPt(0.24f, -0.11f)
        val rBot = bookPt(0.23f, -0.03f)
        val rMid = bookPt(0.11f, 0.01f)
        val rEnd = bookPt(0.0f, 0.06f)
        reusablePath.moveTo(rStart.x, rStart.y)
        reusablePath.cubicTo(rC1.x, rC1.y, rC2.x, rC2.y, rTop.x, rTop.y)
        reusablePath.lineTo(rBot.x, rBot.y)
        reusablePath.quadraticTo(rMid.x, rMid.y, rEnd.x, rEnd.y)
        reusablePath.close()
        drawPath(reusablePath, color = pageMid)
        drawPath(
            reusablePath,
            color = coverStroke.copy(alpha = 0.85f),
            style = Stroke(width = thinStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        if (drawLines) {
            for (side in floatArrayOf(-1f, 1f)) {
                drawLine(
                    color = textLineBase.copy(alpha = 0.50f),
                    start = bookPt(side * 0.055f, -0.037f),
                    end = bookPt(side * 0.185f, -0.082f),
                    strokeWidth = thinStroke * 0.82f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = textLineBase.copy(alpha = 0.42f),
                    start = bookPt(side * 0.055f, -0.048f),
                    end = bookPt(side * 0.185f, -0.088f),
                    strokeWidth = thinStroke * 0.82f,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Center spine crease
        drawLine(
            color = coverFill,
            start = bookPt(0.0f, 0.01f),
            end = bookPt(0.0f, 0.095f),
            strokeWidth = baseStroke,
            cap = StrokeCap.Round,
        )

        // 4) Symmetrical loose pages blooming from inside the book outward (mirrored left & right)
        if (pullProgress == null) {
            val offsets = floatArrayOf(0.00f, 0.25f, 0.50f, 0.75f)
            val sides = floatArrayOf(1f, -1f, 1f, -1f)
            val brights = booleanArrayOf(true, false, false, true)
            for (i in 0 until 4) {
                val t = (animatedPhase + offsets[i]) % 1f
                drawSymmetricalPage(
                    path = reusablePath,
                    t = t,
                    side = sides[i],
                    w = w,
                    h = h,
                    pageFill = if (brights[i]) pageLight else pageMid,
                    edgeColor = coverStroke,
                    lineColor = textLineBase,
                    strokeWidth = thinStroke,
                    drawLines = drawLines,
                )
            }
        } else {
            val p = animatedPhase.coerceIn(0f, 1.25f)
            if (p > 0.08f) {
                val tMain = (p * 0.52f).coerceIn(0.05f, 0.68f)
                drawSymmetricalPage(
                    path = reusablePath,
                    t = tMain,
                    side = 1f,
                    w = w,
                    h = h,
                    pageFill = pageLight,
                    edgeColor = coverStroke,
                    lineColor = textLineBase,
                    strokeWidth = thinStroke,
                    drawLines = drawLines,
                )
                drawSymmetricalPage(
                    path = reusablePath,
                    t = tMain,
                    side = -1f,
                    w = w,
                    h = h,
                    pageFill = pageMid,
                    edgeColor = coverStroke,
                    lineColor = textLineBase,
                    strokeWidth = thinStroke,
                    drawLines = drawLines,
                )
            }
        }
    }
}

private fun DrawScope.drawSymmetricalPage(
    path: Path,
    t: Float,
    side: Float,
    w: Float,
    h: Float,
    pageFill: Color,
    edgeColor: Color,
    lineColor: Color,
    strokeWidth: Float,
    drawLines: Boolean,
) {
    val alpha = when {
        t < 0.16f -> (t / 0.16f).coerceIn(0f, 1f)
        t > 0.72f -> ((1f - t) / 0.28f).coerceIn(0f, 1f)
        else -> 1f
    }
    if (alpha <= 0.01f) return

    val u = t.toDouble()
    val px = (0.50 + side * (0.04 + 0.28 * u.pow(0.85))).toFloat()
    val py = (0.54 - 0.34 * sin(min(1.0, u * 1.12) * PI * 0.72) + 0.06 * u.pow(2.2)).toFloat()
    val deg = (side * (8.0 + 36.0 * u + 10.0 * sin(u * 2.5 * PI))).toFloat()
    val tailShrink = if (u > 0.68) ((u - 0.68) / 0.32) else 0.0
    val scale = ((0.55 + 0.52 * sin(min(1.0, u * 1.25) * PI * 0.65)) * (1.0 - 0.22 * tailShrink)).toFloat()

    val pw = 0.135f * w * scale
    val ph = 0.098f * h * scale
    val curl = (side * sin(u * 2.8 * PI) * ph * 0.32).toFloat()

    val center = Offset(px * w, py * h)
    fun pagePt(lx: Float, ly: Float): Offset =
        rotatePoint(Offset(center.x + lx, center.y + ly), center, deg)

    val tl = pagePt(-pw * 0.50f, -ph * 0.46f)
    val tm = pagePt(0f, -ph * 0.46f - curl)
    val tr = pagePt(pw * 0.50f, -ph * 0.46f)
    val br = pagePt(pw * 0.48f, ph * 0.46f)
    val bm = pagePt(0f, ph * 0.46f - curl * 0.85f)
    val bl = pagePt(-pw * 0.48f, ph * 0.46f)

    path.reset()
    path.moveTo(tl.x, tl.y)
    path.quadraticTo(tm.x, tm.y, tr.x, tr.y)
    path.lineTo(br.x, br.y)
    path.quadraticTo(bm.x, bm.y, bl.x, bl.y)
    path.close()

    drawPath(path, color = pageFill.copy(alpha = 0.95f * alpha))
    drawPath(
        path,
        color = edgeColor.copy(alpha = 0.85f * alpha),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )

    if (drawLines) {
        val textCol = lineColor.copy(alpha = 0.58f * alpha)
        val lw = (strokeWidth * 0.82f).coerceAtLeast(0.85f)
        for (row in floatArrayOf(-0.15f, 0.15f)) {
            drawLine(
                color = textCol,
                start = pagePt(-pw * 0.26f, ph * row - curl * 0.30f),
                end = pagePt(pw * 0.26f, ph * row - curl * 0.30f),
                strokeWidth = lw,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun rotatePoint(pt: Offset, pivot: Offset, deg: Float): Offset {
    val rad = deg * (PI / 180.0)
    val c = cos(rad).toFloat()
    val s = sin(rad).toFloat()
    val dx = pt.x - pivot.x
    val dy = pt.y - pivot.y
    return Offset(
        x = pivot.x + dx * c - dy * s,
        y = pivot.y + dx * s + dy * c,
    )
}

/**
 * Consistent circular translucent glass loading orb featuring [BookLosingPagesLoader]
 * with smooth inside-out entrance and zero text labels.
 */
@Composable
fun BookLoadingOrb(
    modifier: Modifier = Modifier,
    orbSize: Dp = 76.dp,
    iconSize: Dp = 54.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val appear = remember { Animatable(0.68f) }
    LaunchedEffect(Unit) {
        appear.animateTo(
            targetValue = 1f,
            animationSpec = LumenMotion.fluidSpec(durationMillis = 390),
        )
    }

    GlassSurface(
        shape = CircleShape,
        strong = true,
        modifier = modifier
            .size(orbSize)
            .graphicsLayer {
                scaleX = appear.value
                scaleY = appear.value
                alpha = ((appear.value - 0.68f) / 0.32f).coerceIn(0f, 1f)
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            BookLosingPagesLoader(
                size = iconSize,
                accentColor = accentColor,
            )
        }
    }
}

/**
 * Top-bar refresh action button that morphs seamlessly into the centered book-losing-pages
 * loading animation while refreshing, matching the in-place pull-to-refresh loader.
 */
@Composable
fun BookRefreshActionButton(
    isRefreshing: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassPalette.current
    IconButton(
        onClick = onClick,
        enabled = !isRefreshing,
        modifier = modifier,
    ) {
        AnimatedContent(
            targetState = isRefreshing,
            transitionSpec = {
                (fadeIn(LumenMotion.fluidSpec(280)) +
                    scaleIn(LumenMotion.fluidSpec(320), initialScale = 0.72f))
                    .togetherWith(
                        fadeOut(LumenMotion.fluidSpec(190)) +
                            scaleOut(LumenMotion.fluidSpec(220), targetScale = 0.72f)
                    )
            },
            contentAlignment = Alignment.Center,
            label = "book_refresh_action",
        ) { refreshing ->
            if (refreshing) {
                BookLosingPagesLoader(size = 28.dp)
            } else {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = contentDescription,
                    tint = glass.menuText,
                )
            }
        }
    }
}

/**
 * In-place pull-to-refresh circular orb that expands strictly from the inside out
 * (scale 0 -> 1, zero top-to-bottom drop) right in the centered slot between sections.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookInPlaceRefreshOrb(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
    orbSize: Dp = 52.dp,
    iconSize: Dp = 38.dp,
) {
    val rawFraction = state.distanceFraction.coerceIn(0f, 1.25f)
    val active = isRefreshing || rawFraction > 0.02f
    val targetScale = when {
        isRefreshing -> 1f
        rawFraction > 0.02f -> rawFraction.coerceIn(0f, 1f)
        else -> 0f
    }
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = LumenMotion.fluidSpring(dampingRatio = 0.90f, stiffness = 280f),
        label = "in_place_orb_scale",
    )
    if (!active && scale <= 0.01f) return

    GlassSurface(
        shape = CircleShape,
        strong = true,
        modifier = modifier
            .size(orbSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = (scale * 1.15f).coerceIn(0f, 1f)
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            BookLosingPagesLoader(
                size = iconSize,
                pullProgress = if (isRefreshing || rawFraction <= 0.02f) null else rawFraction,
            )
        }
    }
}

/**
 * Computes an animated vertical height for a section header row hosting [BookInPlaceRefreshOrb]
 * so the orb expands symmetrically from the center without colliding with surrounding content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberInPlaceRefreshRowHeight(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    collapsedHeight: Dp = 24.dp,
    expandedHeight: Dp = 58.dp,
): Dp {
    val fraction = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1f)
    val target = collapsedHeight + (expandedHeight - collapsedHeight) * fraction
    val animated by animateDpAsState(
        targetValue = target,
        animationSpec = LumenMotion.fluidSpring(dampingRatio = 0.90f, stiffness = 260f),
        label = "in_place_row_height",
    )
    return animated
}

/**
 * Centered inside-out pull-to-refresh indicator (zero top-to-bottom drop) for secondary
 * scrollable screens such as Updates and the extension browse grid.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookPullToRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val rawFraction = state.distanceFraction.coerceIn(0f, 1.25f)
    val active = isRefreshing || rawFraction > 0.02f
    val targetScale = when {
        isRefreshing -> 1f
        rawFraction > 0.02f -> rawFraction.coerceIn(0f, 1f)
        else -> 0f
    }
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = LumenMotion.fluidSpring(dampingRatio = 0.88f, stiffness = 260f),
        label = "pull_orb_scale",
    )
    if (!active && scale <= 0.01f) return

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(top = 12.dp)
            .height(54.dp),
    ) {
        GlassSurface(
            shape = CircleShape,
            strong = true,
            modifier = Modifier
                .size(54.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = (scale * 1.15f).coerceIn(0f, 1f)
                },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                BookLosingPagesLoader(
                    size = 40.dp,
                    pullProgress = if (isRefreshing) null else rawFraction,
                )
            }
        }
    }
}
