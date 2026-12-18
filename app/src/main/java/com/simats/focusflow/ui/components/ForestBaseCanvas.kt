package com.simats.focusflow.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simats.focusflow.data.models.DailyForestTree
import com.simats.focusflow.data.session.ActivitySessionLog
import com.simats.focusflow.data.session.FocusStatsStore
import com.simats.focusflow.data.session.TreePartCounts
import com.simats.focusflow.ui.theme.FocusFlowTheme
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.hypot

private data class PastDayPlot(
    val row: Int,
    val col: Int,
    val tree: DailyForestTree
)

private data class ProjectedDayHitbox(
    val tree: DailyForestTree,
    val baseCenter: Offset,
    val canopyCenter: Offset,
    val hitRadius: Float
)

private fun formatForestDayDate(rawDate: String): String {
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(rawDate)
        if (parsed != null) SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(parsed) else rawDate
    } catch (_: Exception) {
        rawDate
    }
}

private fun resolveDayTreeParts(tree: DailyForestTree): TreePartCounts {
    if (tree.stemsCount > 0 || tree.branchesCount > 0 || tree.leavesCount > 0 || tree.fruitsCount > 0) {
        return TreePartCounts(
            stemsCount = tree.stemsCount,
            branchesCount = tree.branchesCount,
            leavesCount = tree.leavesCount,
            fruitsCount = tree.fruitsCount,
            witheredCount = tree.witheredSessions
        )
    }
    if (tree.stage < 0 || tree.status == "withered") {
        return TreePartCounts(witheredCount = maxOf(1, tree.witheredSessions))
    }
    return when {
        tree.totalMinutes >= 60 -> TreePartCounts(1, 1, 1, 1, tree.witheredSessions)
        tree.totalMinutes >= 46 -> TreePartCounts(1, 1, 1, 1, tree.witheredSessions)
        tree.totalMinutes >= 26 -> TreePartCounts(1, 1, 0, 0, tree.witheredSessions)
        tree.totalMinutes >= 6 -> TreePartCounts(1, 0, 0, 0, tree.witheredSessions)
        tree.totalMinutes >= 1 -> TreePartCounts(0, 0, 1, 0, tree.witheredSessions)
        else -> TreePartCounts()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForestBaseCanvas(
    trees: List<ActivitySessionLog>,
    treesGrown: Int,
    treesWithered: Int,
    modifier: Modifier = Modifier,
    title: String = "Flow Garden",
    subtitle: String = "Today's live tree + past days' forest island",
    onOpenFullGarden: (() -> Unit)? = null,
    showTodaySlot: Boolean = true,
    canvasHeightDp: Int = 330
) {
    val colors = FocusFlowTheme.colors
    val focusStats by FocusStatsStore.statsFlow.collectAsState()
    var selectedDayTree by remember { mutableStateOf<DailyForestTree?>(null) }

    val pastTrees = focusStats.pastForestTrees
    val gridSize = remember(pastTrees.size) {
        when {
            pastTrees.size <= 16 -> 4
            pastTrees.size <= 25 -> 5
            pastTrees.size <= 36 -> 6
            pastTrees.size <= 49 -> 7
            else -> 8
        }
    }

    val plantedPlots = remember(pastTrees, gridSize) {
        val visible = pastTrees.take(gridSize * gridSize)
        visible.mapIndexed { idx, dayTree ->
            PastDayPlot(
                row = idx / gridSize,
                col = idx % gridSize,
                tree = dayTree
            )
        }.sortedWith(compareBy<PastDayPlot> { it.row + it.col }.thenBy { it.row })
    }

    val hitboxes = remember { mutableListOf<ProjectedDayHitbox>() }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.5.sp,
                        color = colors.textMuted
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (onOpenFullGarden != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.clickable { onOpenFullGarden() }
                    ) {
                        Text(
                            text = "Open Garden",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.primaryLight,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (showTodaySlot) {
                Spacer(modifier = Modifier.height(12.dp))
                val todayMins = focusStats.todayFocusMinutes
                val todayStage = focusStats.todayTreeStage
                val todayLabel = focusStats.todayTreeStageLabel
                val todayWitheredOnly = todayStage < 0 &&
                    focusStats.todayStemsCount == 0 &&
                    focusStats.todayBranchesCount == 0 &&
                    focusStats.todayLeavesCount == 0 &&
                    focusStats.todayFruitsCount == 0

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = if (colors.isDark) Color(0xFF0E0B1C) else Color(0xFFF0FDF8),
                    border = BorderStroke(
                        1.dp,
                        if (todayWitheredOnly) Color(0xFFD97706).copy(alpha = 0.4f)
                        else Color(0xFF10B981).copy(alpha = 0.3f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .background(
                                    color = if (colors.isDark) Color(0xFF070510) else Color.White,
                                    shape = RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                drawAdditiveVectorTree(
                                    base = Offset(size.width * 0.50f, size.height * 0.86f),
                                    scale = minOf(size.width, size.height) * 0.40f,
                                    stemsCount = focusStats.todayStemsCount,
                                    branchesCount = focusStats.todayBranchesCount,
                                    leavesCount = focusStats.todayLeavesCount,
                                    fruitsCount = focusStats.todayFruitsCount,
                                    witheredCount = focusStats.todayWitheredCount,
                                    isWitheredOnly = todayWitheredOnly
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TODAY'S LIVE TREE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (todayWitheredOnly) Color(0xFFD97706) else Color(0xFF10B981),
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (todayStage > 0) "Stage $todayStage: $todayLabel • ${todayMins}m" else "$todayLabel • ${todayMins}m",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${todayMins}m focused today",
                                fontSize = 11.5.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "PAST DAYS FOREST ISLAND (${pastTrees.size} DAYS)",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primaryLight,
                letterSpacing = 1.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(canvasHeightDp.dp)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = if (colors.isDark) {
                                listOf(Color(0xFF0A0718), Color(0xFF070510))
                            } else {
                                listOf(Color(0xFFF0FDF8), Color(0xFFE6F4FE))
                            }
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(plantedPlots) {
                            detectTapGestures { tap ->
                                val hit = hitboxes
                                    .asReversed()
                                    .firstOrNull { box ->
                                        val dCanopy = hypot(tap.x - box.canopyCenter.x, tap.y - box.canopyCenter.y)
                                        val dBase = hypot(tap.x - box.baseCenter.x, tap.y - box.baseCenter.y)
                                        dCanopy <= box.hitRadius || dBase <= box.hitRadius * 0.85f
                                    }
                                selectedDayTree = hit?.tree
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val cx = w * 0.5f

                    val maxIsoHalfH = h * 0.25f
                    val halfW = minOf(w * 0.45f, maxIsoHalfH / 0.50f)
                    val halfH = halfW * 0.50f
                    val topY = h * 0.24f
                    val cliffDepth = halfH * 0.42f

                    fun isoToScreen(u: Float, v: Float): Offset {
                        return Offset(
                            x = cx + (u - v) * halfW,
                            y = topY + (u + v) * halfH
                        )
                    }

                    val pTop = isoToScreen(0f, 0f)
                    val pRight = isoToScreen(1f, 0f)
                    val pBottom = isoToScreen(1f, 1f)
                    val pLeft = isoToScreen(0f, 1f)

                    drawOval(
                        color = Color.Black.copy(alpha = if (colors.isDark) 0.42f else 0.14f),
                        topLeft = Offset(cx - halfW * 0.82f, pBottom.y + cliffDepth * 0.60f),
                        size = Size(halfW * 1.64f, halfH * 0.52f)
                    )

                    val leftSoilPath = Path().apply {
                        moveTo(pLeft.x, pLeft.y)
                        lineTo(pBottom.x, pBottom.y)
                        lineTo(pBottom.x, pBottom.y + cliffDepth)
                        lineTo(pLeft.x, pLeft.y + cliffDepth)
                        close()
                    }
                    drawPath(
                        path = leftSoilPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF7C4A2D), Color(0xFF56301B))
                        )
                    )

                    val rightSoilPath = Path().apply {
                        moveTo(pBottom.x, pBottom.y)
                        lineTo(pRight.x, pRight.y)
                        lineTo(pRight.x, pRight.y + cliffDepth)
                        lineTo(pBottom.x, pBottom.y + cliffDepth)
                        close()
                    }
                    drawPath(
                        path = rightSoilPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF5A331C), Color(0xFF3A1E10))
                        )
                    )

                    val turfLipHeight = cliffDepth * 0.22f
                    val leftTurfLip = Path().apply {
                        moveTo(pLeft.x, pLeft.y)
                        lineTo(pBottom.x, pBottom.y)
                        lineTo(pBottom.x, pBottom.y + turfLipHeight)
                        lineTo(pLeft.x, pLeft.y + turfLipHeight)
                        close()
                    }
                    drawPath(path = leftTurfLip, color = Color(0xFF15803D))

                    val rightTurfLip = Path().apply {
                        moveTo(pBottom.x, pBottom.y)
                        lineTo(pRight.x, pRight.y)
                        lineTo(pRight.x, pRight.y + turfLipHeight)
                        lineTo(pBottom.x, pBottom.y + turfLipHeight)
                        close()
                    }
                    drawPath(path = rightTurfLip, color = Color(0xFF166534))

                    val topGrassPath = Path().apply {
                        moveTo(pTop.x, pTop.y)
                        lineTo(pRight.x, pRight.y)
                        lineTo(pBottom.x, pBottom.y)
                        lineTo(pLeft.x, pLeft.y)
                        close()
                    }
                    drawPath(
                        path = topGrassPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF34D399), Color(0xFF10B981), Color(0xFF059669))
                        )
                    )

                    for (r in 0 until gridSize) {
                        for (c in 0 until gridSize) {
                            val u0 = r.toFloat() / gridSize.toFloat()
                            val u1 = (r + 1).toFloat() / gridSize.toFloat()
                            val v0 = c.toFloat() / gridSize.toFloat()
                            val v1 = (c + 1).toFloat() / gridSize.toFloat()

                            val cellPath = Path().apply {
                                val a = isoToScreen(u0, v0)
                                val b = isoToScreen(u1, v0)
                                val d = isoToScreen(u1, v1)
                                val e = isoToScreen(u0, v1)
                                moveTo(a.x, a.y)
                                lineTo(b.x, b.y)
                                lineTo(d.x, d.y)
                                lineTo(e.x, e.y)
                                close()
                            }
                            val patchColor = if ((r + c) % 2 == 0) {
                                Color(0xFF34D399).copy(alpha = 0.28f)
                            } else {
                                Color(0xFF047857).copy(alpha = 0.20f)
                            }
                            drawPath(path = cellPath, color = patchColor)
                            drawPath(
                                path = cellPath,
                                color = Color.White.copy(alpha = 0.10f),
                                style = Stroke(width = 1f)
                            )
                        }
                    }

                    val cellWidthPx = (halfW * 2f) / gridSize.toFloat()
                    val treeScale = cellWidthPx * 0.56f
                    hitboxes.clear()

                    plantedPlots.forEach { plot ->
                        val uc = (plot.row + 0.5f) / gridSize.toFloat()
                        val vc = (plot.col + 0.5f) / gridSize.toFloat()
                        val base = isoToScreen(uc, vc)

                        val isSelected = selectedDayTree?.date == plot.tree.date
                        if (isSelected) {
                            val u0 = plot.row.toFloat() / gridSize.toFloat()
                            val u1 = (plot.row + 1).toFloat() / gridSize.toFloat()
                            val v0 = plot.col.toFloat() / gridSize.toFloat()
                            val v1 = (plot.col + 1).toFloat() / gridSize.toFloat()
                            val highlightPath = Path().apply {
                                val a = isoToScreen(u0, v0)
                                val b = isoToScreen(u1, v0)
                                val d = isoToScreen(u1, v1)
                                val e = isoToScreen(u0, v1)
                                moveTo(a.x, a.y)
                                lineTo(b.x, b.y)
                                lineTo(d.x, d.y)
                                lineTo(e.x, e.y)
                                close()
                            }
                            drawPath(path = highlightPath, color = Color(0xFF8B5CF6).copy(alpha = 0.42f))
                            drawPath(path = highlightPath, color = Color.White, style = Stroke(width = 2.4f))
                        }

                        val dayParts = resolveDayTreeParts(plot.tree)
                        drawAdditiveVectorTree(
                            base = base,
                            scale = treeScale,
                            stemsCount = dayParts.stemsCount,
                            branchesCount = dayParts.branchesCount,
                            leavesCount = dayParts.leavesCount,
                            fruitsCount = dayParts.fruitsCount,
                            witheredCount = dayParts.witheredCount,
                            isWitheredOnly = plot.tree.stage < 0 || plot.tree.status == "withered",
                            maxHeadroomPx = (base.y - 6f).coerceAtLeast(24f)
                        )

                        hitboxes.add(
                            ProjectedDayHitbox(
                                tree = plot.tree,
                                baseCenter = base,
                                canopyCenter = Offset(base.x, base.y - treeScale * 0.72f),
                                hitRadius = treeScale * 1.15f
                            )
                        )
                    }
                }

                if (plantedPlots.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surface.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.padding(horizontal = 24.dp)
                    ) {
                        Text(
                            text = "Previous days plant here as permanent trees (1 tree per day). Keep growing today's tree!",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val healthyDays = pastTrees.count { it.stage > 0 && it.status != "withered" }
            val witheredDays = pastTrees.count { it.stage < 0 || it.status == "withered" }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            pastTrees.lastOrNull { it.stage > 0 }?.let { selectedDayTree = it }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(Color(0xFF10B981), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$treesGrown Healthy ($healthyDays days)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFD97706).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            pastTrees.lastOrNull { it.stage < 0 }?.let { selectedDayTree = it }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(Color(0xFFD97706), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$treesWithered Withered ($witheredDays days)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFD97706),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    selectedDayTree?.let { dayTree ->
        val healthy = dayTree.stage > 0 && dayTree.status != "withered"
        val dayParts = resolveDayTreeParts(dayTree)
        ModalBottomSheet(
            onDismissRequest = { selectedDayTree = null },
            containerColor = colors.surface,
            contentColor = colors.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .background(
                                    color = if (healthy) Color(0xFF10B981).copy(alpha = 0.14f)
                                    else Color(0xFF78350F).copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (healthy) Icons.Default.Park else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (healthy) Color(0xFF10B981) else Color(0xFFD97706)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = formatForestDayDate(dayTree.date),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (healthy) "Stage ${dayTree.stage}: ${dayTree.stageLabel}" else "Withered Day",
                                fontSize = 12.sp,
                                color = if (healthy) Color(0xFF10B981) else Color(0xFFD97706)
                            )
                        }
                    }

                    IconButton(onClick = { selectedDayTree = null }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = colors.textMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                ForestDetailRow("Date", formatForestDayDate(dayTree.date), colors)
                ForestDetailRow("Total Focus Minutes", "${dayTree.totalMinutes} mins", colors)
                ForestDetailRow(
                    "Status",
                    if (healthy) {
                        "Grown Cleanly (${dayTree.cleanSessions} clean ${if (dayTree.cleanSessions == 1) "sprint" else "sprints"})"
                    } else {
                        "Withered (${dayTree.witheredSessions} interrupted)"
                    },
                    colors
                )
            }
        }
    }
}

@Composable
private fun ForestDetailRow(
    label: String,
    value: String,
    colors: com.simats.focusflow.ui.theme.FocusFlowColors
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = colors.textMuted
        )
        Text(
            text = value,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
    }
}
