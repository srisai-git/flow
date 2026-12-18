package com.simats.focusflow.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Park
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simats.focusflow.data.session.ActivitySessionLog
import com.simats.focusflow.data.session.FocusStatsStore
import com.simats.focusflow.data.session.TreePartCounts
import com.simats.focusflow.service.TreeCelebrationEvent
import com.simats.focusflow.ui.theme.FocusFlowTheme
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.sin

internal fun DrawScope.drawAdditiveVectorTree(
    base: Offset,
    scale: Float,
    stemsCount: Int,
    branchesCount: Int,
    leavesCount: Int,
    fruitsCount: Int,
    witheredCount: Int,
    growthProgress: Float = 1f,
    blossomPulse: Float = 0f,
    isWitheredOnly: Boolean = false,
    maxHeadroomPx: Float = 0f
) {
    val anim = growthProgress.coerceIn(0.45f, 1f)
    val hasHealthyParts = stemsCount > 0 || branchesCount > 0 || leavesCount > 0 || fruitsCount > 0
    val renderWitheredTree = isWitheredOnly || (!hasHealthyParts && witheredCount > 0)

    val safeStems = if ((fruitsCount > 0 || branchesCount > 0 || leavesCount > 0) && stemsCount <= 0) 1 else stemsCount
    val stemCurve = ln(1f + minOf(safeStems, 6).toFloat()) / ln(7f)
    val rawMaxHeight = scale * (0.48f + stemCurve * 0.62f + 0.44f) * anim
    val fitScale = if (maxHeadroomPx > 0f && rawMaxHeight > maxHeadroomPx) {
        (maxHeadroomPx / rawMaxHeight).coerceIn(0.45f, 1f)
    } else 1f
    val s = scale * fitScale

    drawOval(
        color = Color.Black.copy(alpha = 0.18f),
        topLeft = Offset(base.x - s * 0.44f, base.y - s * 0.08f),
        size = Size(s * 0.88f, s * 0.22f)
    )

    drawOval(
        color = if (renderWitheredTree) Color(0xFF574434) else Color(0xFF6B4F3B),
        topLeft = Offset(base.x - s * 0.36f, base.y - s * 0.12f),
        size = Size(s * 0.72f, s * 0.20f)
    )

    if (renderWitheredTree) {
        val h = s * 0.92f * anim
        drawLine(
            color = Color(0xFF78350F),
            start = Offset(base.x, base.y - s * 0.04f),
            end = Offset(base.x, base.y - h * 0.80f),
            strokeWidth = (s * 0.15f).coerceAtLeast(3f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFF92400E),
            start = Offset(base.x, base.y - h * 0.42f),
            end = Offset(base.x - s * 0.30f, base.y - h * 0.64f),
            strokeWidth = (s * 0.09f).coerceAtLeast(2f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFF92400E),
            start = Offset(base.x, base.y - h * 0.56f),
            end = Offset(base.x + s * 0.32f, base.y - h * 0.76f),
            strokeWidth = (s * 0.09f).coerceAtLeast(2f),
            cap = StrokeCap.Round
        )
        drawVectorLeaf(base.x - s * 0.24f, base.y - h * 0.58f, -1f, s * 0.18f, Color(0xFFB45309))
        drawVectorLeaf(base.x + s * 0.26f, base.y - h * 0.70f, 1f, s * 0.18f, Color(0xFF92400E))
        return
    }

    if (!hasHealthyParts) {
        drawOval(
            color = Color(0xFFD97706),
            topLeft = Offset(base.x - s * 0.10f, base.y - s * 0.24f),
            size = Size(s * 0.20f, s * 0.19f)
        )
        drawOval(
            color = Color(0xFFFBBF24).copy(alpha = 0.75f),
            topLeft = Offset(base.x - s * 0.05f, base.y - s * 0.21f),
            size = Size(s * 0.07f, s * 0.06f)
        )
        return
    }

    val safeBranches = if (fruitsCount > 0 && branchesCount <= 0) 1 else branchesCount
    val safeLeaves = if ((fruitsCount > 0 || safeBranches > 0) && leavesCount <= 0 && fruitsCount > 0) 1 else leavesCount

    val stemH = s * (0.45f + stemCurve * 0.85f) * anim
    val baseHalfW = (s * (0.065f + minOf(safeStems, 5) * 0.015f)).coerceAtLeast(2.4f)
    val topHalfW = (baseHalfW * 0.30f).coerceAtLeast(0.8f)
    val trunkBottomY = base.y - s * 0.04f
    val trunkTopY = base.y - stemH
    val isEarlySproutOnly = stemsCount == 0 && safeBranches == 0 && leavesCount > 0 && fruitsCount == 0

    if (isEarlySproutOnly) {
        val sproutPath = Path().apply {
            moveTo(base.x, trunkBottomY)
            quadraticTo(base.x - s * 0.04f, (trunkBottomY + trunkTopY) * 0.5f, base.x, trunkTopY)
        }
        drawPath(
            path = sproutPath,
            color = Color(0xFF3E9C72),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = (s * 0.055f).coerceAtLeast(2f), cap = StrokeCap.Round)
        )
    } else {
        val trunkPath = Path().apply {
            moveTo(base.x - baseHalfW, trunkBottomY)
            quadraticTo(
                base.x - baseHalfW * 0.55f - s * 0.02f,
                (trunkBottomY + trunkTopY) * 0.52f,
                base.x - topHalfW,
                trunkTopY
            )
            lineTo(base.x + topHalfW, trunkTopY)
            quadraticTo(
                base.x + baseHalfW * 0.55f - s * 0.01f,
                (trunkBottomY + trunkTopY) * 0.52f,
                base.x + baseHalfW,
                trunkBottomY
            )
            close()
        }
        drawPath(path = trunkPath, color = Color(0xFF5D4037))
    }

    val branchAnchors = mutableListOf<Offset>()
    val drawnBranches = minOf(safeBranches, 8)
    for (b in 0 until drawnBranches) {
        val dir = if (b % 2 == 0) -1f else 1f
        val levelFraction = 0.44f + (b / 2) * 0.14f
        val attachY = base.y - (stemH * levelFraction.coerceAtMost(0.92f))
        val span = s * (0.38f + (b % 3) * 0.08f) * anim
        val tipX = base.x + dir * span
        val tipY = attachY - s * (0.24f + (b % 2) * 0.07f) * anim
        val ctrlX = base.x + dir * span * 0.48f
        val ctrlY = attachY - s * 0.08f * anim
        val branchPath = Path().apply {
            moveTo(base.x, attachY)
            quadraticTo(ctrlX, ctrlY, tipX, tipY)
        }
        drawPath(
            path = branchPath,
            color = Color(0xFF6D4C41),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = (baseHalfW * 0.65f).coerceAtLeast(2.0f), cap = StrokeCap.Round)
        )
        branchAnchors.add(Offset(tipX, tipY))
    }

    val leafPalette = listOf(Color(0xFF2E7D5B), Color(0xFF3E9C72), Color(0xFF68B684))
    val fruitTargets = mutableListOf<Offset>()

    if (drawnBranches > 0) {
        val leavesPerBranch = maxOf(2, minOf(3 + safeLeaves / maxOf(1, drawnBranches), 5))
        for ((idx, anchor) in branchAnchors.withIndex()) {
            val dir = if (idx % 2 == 0) -1f else 1f
            for (l in 0 until leavesPerBranch) {
                val leafDir = if (l % 2 == 0) dir else -dir
                val offsetX = (l - leavesPerBranch / 2f) * s * 0.06f
                val offsetY = -l * s * 0.035f
                val leafLen = s * (0.26f + (l % 2) * 0.06f) * anim
                drawVectorLeaf(
                    originX = anchor.x + offsetX,
                    originY = anchor.y + offsetY,
                    dir = leafDir,
                    length = leafLen,
                    color = leafPalette[(idx + l) % leafPalette.size]
                )
            }
            fruitTargets.add(Offset(anchor.x, anchor.y - s * 0.04f))
        }
        drawVectorLeaf(base.x, trunkTopY, -1f, s * 0.22f * anim, leafPalette[1])
        drawVectorLeaf(base.x, trunkTopY, 1f, s * 0.22f * anim, leafPalette[2])
        fruitTargets.add(Offset(base.x, trunkTopY - s * 0.06f))
    } else if (safeLeaves > 0) {
        val blades = minOf(safeLeaves + 1, 8)
        for (l in 0 until blades) {
            val frac = 0.42f + (l % 4) * 0.16f
            val anchorY = base.y - stemH * frac.coerceAtMost(0.98f)
            val dir = if (l % 2 == 0) 1f else -1f
            val leafLen = s * 0.24f * anim
            drawVectorLeaf(
                originX = base.x,
                originY = anchorY,
                dir = dir,
                length = leafLen,
                color = leafPalette[l % leafPalette.size]
            )
            fruitTargets.add(Offset(base.x + dir * leafLen * 0.5f, anchorY - leafLen * 0.15f))
        }
    }

    if (fruitsCount > 0 && fruitTargets.isNotEmpty()) {
        val pulseBoost = 1f + 0.12f * sin(blossomPulse)
        val fruitR = (s * 0.082f * pulseBoost).coerceAtLeast(2.4f)
        val glowAlpha = if (fruitsCount > 8) 0.48f else 0.36f
        val fruitPalette = listOf(
            Color(0xFFFBBF24),
            Color(0xFF8B5CF6),
            Color(0xFFC4B5FD),
            Color(0xFFFDE68A)
        )
        val shownFruits = minOf(fruitsCount, 10)
        for (f in 0 until shownFruits) {
            val target = fruitTargets[(f * maxOf(1, fruitTargets.size / shownFruits)) % fruitTargets.size]
            val fc = fruitPalette[f % fruitPalette.size]
            drawCircle(color = fc.copy(alpha = glowAlpha), radius = fruitR * 1.65f, center = target)
            drawCircle(color = fc, radius = fruitR, center = target)
        }
    }

    if (witheredCount > 0 && hasHealthyParts) {
        val wShown = minOf(witheredCount, 6)
        val witherAnchors = branchAnchors.ifEmpty { listOf(Offset(base.x, trunkTopY)) }
        for (wIdx in 0 until wShown) {
            val anchor = witherAnchors[wIdx % witherAnchors.size]
            val dir = if (wIdx % 2 == 0) 1f else -1f
            drawVectorLeaf(
                originX = anchor.x,
                originY = anchor.y + s * 0.04f,
                dir = dir,
                length = s * 0.20f,
                color = if (wIdx % 2 == 0) Color(0xFFB45309) else Color(0xFF92400E)
            )
        }
    }
}

private fun DrawScope.drawVectorLeaf(
    originX: Float,
    originY: Float,
    dir: Float,
    length: Float,
    color: Color
) {
    val path = Path().apply {
        moveTo(originX, originY)
        quadraticTo(
            originX + dir * length * 0.65f,
            originY - length * 0.65f,
            originX + dir * length,
            originY - length * 0.20f
        )
        quadraticTo(
            originX + dir * length * 0.55f,
            originY + length * 0.25f,
            originX,
            originY
        )
        close()
    }
    drawPath(path = path, color = color)
}

@Composable
fun LiveTreeGrowthVisual(
    progress: Float,
    isCompleted: Boolean,
    isWithered: Boolean,
    isRunning: Boolean,
    durationMinutes: Int = 25,
    modifier: Modifier = Modifier
) {
    val colors = FocusFlowTheme.colors
    val stats by FocusStatsStore.statsFlow.collectAsState()

    val baseParts = TreePartCounts(
        stemsCount = stats.todayStemsCount,
        branchesCount = stats.todayBranchesCount,
        leavesCount = stats.todayLeavesCount,
        fruitsCount = stats.todayFruitsCount,
        witheredCount = stats.todayWitheredCount
    )

    val displayParts = if ((isRunning || isCompleted) && !isWithered) {
        if (isCompleted || progress >= 0.99f) {
            baseParts
        } else {
            FocusStatsStore.previewBundledPartsWithSession(baseParts, durationMinutes, isWithered = false)
        }
    } else if (isWithered) {
        baseParts.copy(witheredCount = baseParts.witheredCount + 1)
    } else {
        baseParts
    }

    val stageAnim by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "additiveTreeStageAnim"
    )
    val scaleFactor by animateFloatAsState(
        targetValue = when {
            isWithered -> 0.94f
            displayParts.fruitsCount > 0 -> 1.06f
            displayParts.branchesCount > 0 -> 1.02f
            displayParts.stemsCount > 0 -> 0.98f
            else -> 0.92f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "additiveTreeScale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "additiveFruitPulse")
    val blossomPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fruitPulsePhase"
    )

    val rewardBadgeText = FocusStatsStore.bundledRewardLabel(durationMinutes)
    val headline = when {
        isWithered -> "Withered Leaf Added • Strict Focus Interrupted"
        isCompleted -> "Tree Grew! $rewardBadgeText"
        isRunning -> "Growing: $rewardBadgeText (${(progress.coerceIn(0f, 1f) * 100).toInt()}%)"
        else -> "Today's Tree • ${stats.todayFocusMinutes}m focused"
    }

    val subtext = when {
        isWithered -> "Leaving Flow during Strict Focus withered this sprint."
        isRunning -> "Stay focused to grow your forest."
        else -> "Start a focus sprint to grow your forest."
    }

    val accentColor = when {
        isWithered -> Color(0xFFD97706)
        durationMinutes >= 46 -> Color(0xFFA78BFA)
        else -> Color(0xFF10B981)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.34f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = if (colors.isDark) {
                                listOf(accentColor.copy(alpha = 0.14f), Color(0xFF070510))
                            } else {
                                listOf(Color(0xFFECFDF5), Color(0xFFF8FAFC))
                            }
                        ),
                        shape = RoundedCornerShape(18.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                ) {
                    val scale = (minOf(size.width, size.height) * 0.40f) * scaleFactor
                    drawAdditiveVectorTree(
                        base = Offset(size.width * 0.50f, size.height * 0.88f),
                        scale = scale,
                        stemsCount = displayParts.stemsCount,
                        branchesCount = displayParts.branchesCount,
                        leavesCount = displayParts.leavesCount,
                        fruitsCount = displayParts.fruitsCount,
                        witheredCount = displayParts.witheredCount,
                        growthProgress = stageAnim,
                        blossomPulse = blossomPulse
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(accentColor, CircleShape)
                )
                Text(
                    text = headline,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isWithered) Color(0xFFD97706) else colors.textPrimary,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = subtext,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = if (isWithered) Color(0xFFF59E0B) else colors.textMuted,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = accentColor.copy(alpha = if (colors.isDark) 0.16f else 0.12f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.38f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Park,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = rewardBadgeText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
            }
        }
    }
}

@Composable
fun FlowGardenSection(
    trees: List<ActivitySessionLog>,
    treesGrown: Int,
    treesWithered: Int,
    onOpenFullGarden: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ForestBaseCanvas(
        trees = trees,
        treesGrown = treesGrown,
        treesWithered = treesWithered,
        onOpenFullGarden = onOpenFullGarden,
        showTodaySlot = true,
        canvasHeightDp = 330,
        modifier = modifier
    )
}

@Composable
fun TreeCelebrationOverlay(
    event: TreeCelebrationEvent,
    onDone: () -> Unit
) {
    val colors = FocusFlowTheme.colors
    val d = event.durationMinutes.coerceAtLeast(1)
    val isDisqualified = event.isDisqualified

    val stemAnim = remember(event.id) { Animatable(0f) }
    val branchAnim = remember(event.id) { Animatable(0f) }
    val leafAnim = remember(event.id) { Animatable(0f) }
    val fruitAnim = remember(event.id) { Animatable(0f) }
    val witherAnim = remember(event.id) { Animatable(0f) }

    val hasStem = !isDisqualified && d >= 6
    val hasBranch = !isDisqualified && d >= 26
    val hasLeaf = !isDisqualified && (d <= 5 || d >= 46)
    val hasFruit = !isDisqualified && d >= 46

    LaunchedEffect(event.id) {
        if (isDisqualified) {
            witherAnim.animateTo(1f, animationSpec = tween(600, easing = FastOutSlowInEasing))
            return@LaunchedEffect
        }
        if (hasStem) {
            stemAnim.animateTo(1f, animationSpec = tween(500, easing = FastOutSlowInEasing))
            delay(220)
        } else {
            stemAnim.snapTo(1f)
        }
        if (hasBranch) {
            branchAnim.animateTo(1f, animationSpec = tween(450, easing = FastOutSlowInEasing))
            delay(220)
        }
        if (hasLeaf) {
            leafAnim.animateTo(1.15f, animationSpec = tween(260, easing = FastOutSlowInEasing))
            leafAnim.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy))
            delay(250)
        }
        if (hasFruit) {
            fruitAnim.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "celebrationGlow")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "celebrationFruitGlow"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = true,
            enter = fadeIn(tween(260)) + scaleIn(
                initialScale = 0.85f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
            )
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                shape = RoundedCornerShape(28.dp),
                color = colors.surface,
                border = BorderStroke(
                    1.dp,
                    if (isDisqualified) Color(0xFFD97706).copy(alpha = 0.5f)
                    else Color(0xFF10B981).copy(alpha = 0.45f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isDisqualified) "Session Interrupted" else "Session Complete!",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isDisqualified) Color(0xFFD97706) else colors.textPrimary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = if (colors.isDark) {
                                        listOf(Color(0xFF121024), Color(0xFF070510))
                                    } else {
                                        listOf(Color(0xFFECFDF5), Color(0xFFF8FAFC))
                                    }
                                ),
                                shape = RoundedCornerShape(20.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                            val base = Offset(size.width * 0.50f, size.height * 0.88f)
                            val scale = minOf(size.width, size.height) * 0.42f

                            if (isDisqualified) {
                                val wProg = witherAnim.value
                                drawAdditiveVectorTree(
                                    base = base,
                                    scale = scale,
                                    stemsCount = 0,
                                    branchesCount = 0,
                                    leavesCount = 0,
                                    fruitsCount = 0,
                                    witheredCount = 1,
                                    growthProgress = (0.6f + 0.4f * wProg),
                                    isWitheredOnly = true
                                )
                                drawVectorLeaf(
                                    originX = base.x + scale * 0.22f,
                                    originY = base.y - scale * 0.55f + wProg * scale * 0.42f,
                                    dir = 1f,
                                    length = scale * 0.22f,
                                    color = Color(0xFFB45309).copy(alpha = (1f - wProg * 0.35f))
                                )
                            } else {
                                val sProg = if (hasStem) stemAnim.value else 1f
                                val bProg = if (hasBranch) branchAnim.value else 0f
                                val lProg = if (hasLeaf) leafAnim.value else 0f
                                val fProg = if (hasFruit) fruitAnim.value else 0f

                                val stemH = scale * 0.72f * sProg
                                val trunkTopY = base.y - stemH
                                drawOval(
                                    color = Color(0xFF6B4F3B),
                                    topLeft = Offset(base.x - scale * 0.36f, base.y - scale * 0.12f),
                                    size = Size(scale * 0.72f, scale * 0.20f)
                                )
                                drawLine(
                                    color = if (!hasStem) Color(0xFF10B981) else Color(0xFF78350F),
                                    start = Offset(base.x, base.y - scale * 0.04f),
                                    end = Offset(base.x, trunkTopY),
                                    strokeWidth = (scale * 0.14f).coerceAtLeast(3.5f),
                                    cap = StrokeCap.Round
                                )

                                if (bProg > 0f) {
                                    val leftTip = Offset(base.x - scale * 0.38f * bProg, base.y - stemH * 0.62f - scale * 0.22f * bProg)
                                    val rightTip = Offset(base.x + scale * 0.38f * bProg, base.y - stemH * 0.70f - scale * 0.24f * bProg)
                                    drawLine(
                                        color = Color(0xFF78350F),
                                        start = Offset(base.x, base.y - stemH * 0.62f),
                                        end = leftTip,
                                        strokeWidth = (scale * 0.08f).coerceAtLeast(2.4f),
                                        cap = StrokeCap.Round
                                    )
                                    drawLine(
                                        color = Color(0xFF78350F),
                                        start = Offset(base.x, base.y - stemH * 0.70f),
                                        end = rightTip,
                                        strokeWidth = (scale * 0.08f).coerceAtLeast(2.4f),
                                        cap = StrokeCap.Round
                                    )
                                    if (lProg > 0f) {
                                        drawCircle(color = Color(0xFF047857), radius = scale * 0.34f * lProg, center = leftTip)
                                        drawCircle(color = Color(0xFF059669), radius = scale * 0.34f * lProg, center = rightTip)
                                        drawCircle(color = Color(0xFF10B981), radius = scale * 0.38f * lProg, center = Offset(base.x, trunkTopY - scale * 0.14f))
                                    }
                                    if (fProg > 0f) {
                                        val pulse = 1f + 0.18f * sin(glowPulse)
                                        val fr = (scale * 0.09f * fProg * pulse).coerceAtLeast(2f)
                                        listOf(
                                            leftTip to Color(0xFFFBBF24),
                                            rightTip to Color(0xFF8B5CF6),
                                            Offset(base.x, trunkTopY - scale * 0.18f) to Color(0xFFC4B5FD)
                                        ).forEach { (pt, fc) ->
                                            drawCircle(color = fc.copy(alpha = 0.30f), radius = fr * 1.8f, center = pt)
                                            drawCircle(color = fc, radius = fr, center = pt)
                                        }
                                    }
                                } else if (lProg > 0f) {
                                    drawVectorLeaf(base.x, trunkTopY + scale * 0.04f, 1f, scale * 0.30f * lProg, Color(0xFF34D399))
                                    drawVectorLeaf(base.x, trunkTopY + scale * 0.10f, -1f, scale * 0.26f * lProg, Color(0xFF10B981))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = onDone,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDisqualified) Color(0xFFD97706) else Color(0xFF10B981)
                        )
                    ) {
                        Text(
                            text = if (isDisqualified) "Done" else "Plant to Forest",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
