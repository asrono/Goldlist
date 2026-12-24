package com.goldlist.eink.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goldlist.eink.logic.GoldlistEngine
import com.goldlist.eink.logic.NotepadParser
import com.goldlist.eink.model.DayCellStatus
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.model.ListStatus
import com.goldlist.eink.model.MatrixDayCell
import com.goldlist.eink.model.Notebook
import com.goldlist.eink.ui.components.EInkBadge
import com.goldlist.eink.ui.components.EInkCardBox
import com.goldlist.eink.ui.components.EInkDialog
import com.goldlist.eink.ui.components.EInkPaginator
import com.goldlist.eink.ui.components.EInkPrimaryButton
import com.goldlist.eink.ui.components.EInkSecondaryButton
import com.goldlist.eink.ui.components.EInkShape
import com.goldlist.eink.ui.components.EInkTextField
import com.goldlist.eink.ui.components.EInkTopBar
import com.goldlist.eink.ui.i18n.AppStrings
import com.goldlist.eink.ui.theme.EInkColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val EInkRestDotColor = Color(0xFF444444)

@Composable
fun HomeScreen(
    state: GoldlistState,
    strings: AppStrings,
    syncStatusText: String?,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onOpenNotebook: (String) -> Unit,
    onOpenNotepad: (String) -> Unit,
    onCreateNotebook: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newNotebookName by remember { mutableStateOf("") }
    var currentPage by remember { mutableIntStateOf(0) }

    val notebooks = state.notebooks
    val totalPages = notebooks.size.coerceAtLeast(1)
    val safePage = currentPage.coerceIn(0, totalPages - 1)
    if (safePage != currentPage) currentPage = safePage

    val activeNotebook = notebooks.getOrNull(safePage)
    val today = GoldlistEngine.todayEpochDay()
    val hasSync = state.settings.hasGitHubSyncConfigured()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EInkColors.White)
    ) {
        EInkTopBar(
            title = strings.appTitle,
            subtitle = syncStatusText ?: strings.notebooksSubtitle,
            secondaryActionLabel = if (hasSync) {
                if (isSyncing) strings.syncingLabel else strings.syncButton
            } else null,
            onSecondaryAction = if (hasSync) onSyncNow else null,
            secondaryActionEnabled = !isSyncing,
            actionLabel = strings.settings,
            onAction = onOpenSettings
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (activeNotebook == null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    EInkCardBox(borderWidth = 2.dp) {
                        Text(
                            text = strings.emptyNotebooksTitle,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = strings.emptyNotebooksBody,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    EInkPrimaryButton(
                        text = strings.newNotebook,
                        onClick = {
                            newNotebookName = ""
                            showCreateDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                LargeNotebookOverviewCard(
                    notebook = activeNotebook,
                    state = state,
                    today = today,
                    strings = strings,
                    onOpen = { onOpenNotebook(activeNotebook.id) },
                    onOpenNotepad = { onOpenNotepad(activeNotebook.id) },
                    modifier = Modifier.weight(1f, fill = false)
                )

                Spacer(modifier = Modifier.height(10.dp))

                Column(modifier = Modifier.fillMaxWidth()) {
                    EInkPaginator(
                        currentPage = safePage,
                        totalPages = totalPages,
                        prevLabel = strings.prev,
                        nextLabel = strings.next,
                        onPageChange = { currentPage = it }
                    )
                    if (totalPages > 1) {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    EInkSecondaryButton(
                        text = strings.newNotebook,
                        onClick = {
                            newNotebookName = ""
                            showCreateDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        EInkDialog(
            title = strings.createNotebookTitle,
            onDismiss = { showCreateDialog = false }
        ) {
            EInkTextField(
                value = newNotebookName,
                onValueChange = { newNotebookName = it },
                label = strings.notebookNameLabel,
                placeholder = strings.notebookNamePlaceholder,
                singleLine = true
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EInkSecondaryButton(
                    text = strings.cancel,
                    onClick = { showCreateDialog = false },
                    modifier = Modifier.weight(1f)
                )
                EInkPrimaryButton(
                    text = strings.create,
                    enabled = newNotebookName.isNotBlank(),
                    onClick = {
                        onCreateNotebook(newNotebookName.trim())
                        showCreateDialog = false
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LargeNotebookOverviewCard(
    notebook: Notebook,
    state: GoldlistState,
    today: Long,
    strings: AppStrings,
    onOpen: () -> Unit,
    onOpenNotepad: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPaused = GoldlistEngine.isNotebookPaused(notebook, state.settings, today)
    val pausedDays = GoldlistEngine.pausedDurationDays(notebook, state.settings, today)
    val nbLists = state.lists.filter { it.notebookId == notebook.id }
    val learnedCount = state.learned.count { it.notebookId == notebook.id }
    val queuedNotepadCount = NotepadParser.queuedLines(notebook.notepadText).size
    val hasMissedNewWords = GoldlistEngine.missedHeadlistDates(state, notebook.id, today).isNotEmpty()
    val todayHeadlistDone = nbLists.any {
        it.stage == 0 && it.status != ListStatus.DRAFT && it.dateEpochDay == today
    }
    val todayIsRest = !GoldlistEngine.isStudyDay(today, state.settings.studyDays)
    val naturallyDueDistillations = nbLists.filter {
        !isPaused && GoldlistEngine.isNaturallyReady(it, state.settings.waitDays, today)
    }
    val hasOverdueDistillations = naturallyDueDistillations.any {
        (it.dueEpochDay ?: today) < today
    }
    val hasDueDistillations = naturallyDueDistillations.isNotEmpty()
    val calendarWeeks = GoldlistEngine.buildProgressCalendar(state, notebook.id, today)

    EInkCardBox(
        modifier = modifier,
        borderWidth = 2.dp
    ) {
        // Big spacious header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = notebook.name,
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp),
                modifier = Modifier.weight(1f)
            )
            if (isPaused) {
                Spacer(modifier = Modifier.width(8.dp))
                EInkBadge(text = strings.pausedBadge, inverted = false)
            }
        }

        if (isPaused) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.pausedDaysShort(pausedDays),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Two crisp side-by-side status panels: calm 3-state status only (no task counts)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Left: New Words
            Column(
                modifier = Modifier
                    .weight(1f)
                    .border(1.5.dp, EInkColors.Black, EInkShape)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(modifier = Modifier.size(13.dp)) {
                        drawPlusSquareIcon()
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.overviewNewWordsHeader,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                val newWordsStatus = when {
                    isPaused -> strings.pausedBadge
                    hasMissedNewWords -> strings.overviewStatusCatchUp
                    !todayHeadlistDone && !todayIsRest -> strings.overviewStatusTodayOnly
                    else -> strings.overviewStatusAllDone
                }
                Text(
                    text = newWordsStatus,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp)
                )
            }

            // Right: Distillations
            Column(
                modifier = Modifier
                    .weight(1f)
                    .border(1.5.dp, EInkColors.Black, EInkShape)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(modifier = Modifier.size(13.dp)) {
                        drawPacmanRoundedSquareBackground(
                            status = DayCellStatus.HAS_LIST,
                            isToday = false,
                            learnedWords = 3,
                            totalWords = 5,
                            showDottedSpokes = false
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.overviewDistillHeader,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                val distillStatus = when {
                    isPaused -> strings.pausedBadge
                    hasOverdueDistillations -> strings.overviewStatusCatchUp
                    hasDueDistillations -> strings.overviewStatusTodayOnly
                    else -> strings.overviewStatusAllDone
                }
                Text(
                    text = distillStatus,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Primary actions stay above the scrollable calendar history so they're always 1 tap away
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EInkPrimaryButton(
                text = strings.openNotebookButton,
                onClick = onOpen,
                modifier = Modifier.weight(1.2f)
            )
            EInkSecondaryButton(
                text = strings.openNotepadButton(queuedNotepadCount),
                onClick = onOpenNotepad,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = strings.matrixTitle,
            style = MaterialTheme.typography.labelSmall
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Dynamic calendar: fixed weekday headers + independently scrollable week rows!
        ProgressCalendarMatrix(
            weeks = calendarWeeks,
            weekdayHeaders = strings.weekdayShortHeaders,
            studyDays = state.settings.studyDays,
            modifier = Modifier.weight(1f, fill = false)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Compact e-ink legend for Option 4
        MatrixLegendRow(strings = strings)

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = strings.homeLearnedTotal(learnedCount),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
private fun ProgressCalendarMatrix(
    weeks: List<List<MatrixDayCell>>,
    weekdayHeaders: List<String>,
    studyDays: Set<Int>,
    modifier: Modifier = Modifier
) {
    val gap = 6.dp
    val matrixScrollState = rememberScrollState()
    val isScrollable = matrixScrollState.maxValue > 0

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // Slim week-number column on the left + slim scrollbar lane on the right
        val weekColWidth = 22.dp
        val weekColGap = 6.dp
        val scrollbarReserve = 8.dp
        val rawCellSize = (maxWidth - weekColWidth - weekColGap - scrollbarReserve - gap * 6) / 7
        val cellSize = rawCellSize.coerceIn(24.dp, 44.dp)

        Column(modifier = Modifier.fillMaxWidth()) {
            // Fixed week ("W") + day-of-week column headers (Mon..Sun) stay pinned while scrolling
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = scrollbarReserve),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "W",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = EInkRestDotColor
                        ),
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(weekColWidth)
                    )
                    Spacer(modifier = Modifier.width(weekColGap))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        weekdayHeaders.forEachIndexed { idx, label ->
                            val isoDow = idx + 1
                            val isStudy = isoDow in studyDays
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (isStudy) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isStudy) EInkColors.Black else EInkRestDotColor
                                ),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(cellSize)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(gap))

            // Independently scrollable matrix rows + crisp minimalist e-ink scrollbar indicator
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .heightIn(min = cellSize)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = scrollbarReserve)
                        .verticalScroll(matrixScrollState),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    weeks.forEach { weekRow ->
                        val weekNum = weekRow.firstOrNull()?.let { GoldlistEngine.isoWeekOfYear(it.epochDay) } ?: 0
                        val isCurrentWeek = weekRow.any { it.isToday }
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = weekNum.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 12.sp,
                                    fontWeight = if (isCurrentWeek) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isCurrentWeek) EInkColors.Black else EInkRestDotColor
                                ),
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(weekColWidth)
                            )
                            Spacer(modifier = Modifier.width(weekColGap))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(gap),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                weekRow.forEach { cell ->
                                    RoundedSquarePacmanCell(
                                        cell = cell,
                                        size = cellSize
                                    )
                                }
                            }
                        }
                    }
                }

                if (isScrollable) {
                    Box(modifier = Modifier.matchParentSize()) {
                        Canvas(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(4.dp)
                                .fillMaxHeight()
                        ) {
                            val trackW = size.width
                            val trackH = size.height
                            // Subtle outline rail
                            drawRoundRect(
                                color = EInkColors.Black,
                                topLeft = Offset(trackW * 0.25f, 0f),
                                size = Size(trackW * 0.5f, trackH),
                                cornerRadius = CornerRadius(trackW / 2f, trackW / 2f),
                                alpha = 0.22f
                            )
                            // Crisp solid black thumb reflecting scroll fraction
                            val viewportFrac = (trackH / (trackH + matrixScrollState.maxValue.toFloat()))
                                .coerceIn(0.14f, 0.85f)
                            val thumbH = (trackH * viewportFrac).coerceAtLeast(18.dp.toPx().coerceAtMost(trackH))
                            val scrollFrac = if (matrixScrollState.maxValue > 0) {
                                matrixScrollState.value.toFloat() / matrixScrollState.maxValue.toFloat()
                            } else {
                                0f
                            }
                            val thumbTop = scrollFrac * (trackH - thumbH)
                            drawRoundRect(
                                color = EInkColors.Black,
                                topLeft = Offset(0f, thumbTop),
                                size = Size(trackW, thumbH),
                                cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundedSquarePacmanCell(
    cell: MatrixDayCell,
    size: Dp,
    showDottedSpokes: Boolean = true
) {
    val density = LocalDensity.current
    val digitFontSize = (size.value * 0.36f).coerceIn(10f, 16f).sp
    val haloStrokePx = with(density) { (size.value * 0.085f).coerceIn(2.2f, 4.2f).dp.toPx() }

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawPacmanRoundedSquareBackground(
                status = cell.status,
                isToday = cell.isToday,
                learnedWords = cell.learnedWords,
                totalWords = cell.totalWords,
                showDottedSpokes = showDottedSpokes
            )
        }

        if (cell.status == DayCellStatus.HAS_LIST) {
            val label = cell.distillationsDone.toString()
            val baseStyle = MaterialTheme.typography.labelSmall.copy(
                fontSize = digitFontSize,
                lineHeight = digitFontSize,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.sp
            )
            // White halo outline behind the digit so it stays crisp over both black and white pie slices
            Text(
                text = label,
                style = baseStyle.copy(
                    color = EInkColors.White,
                    drawStyle = Stroke(
                        width = haloStrokePx,
                        join = StrokeJoin.Round
                    )
                ),
                textAlign = TextAlign.Center
            )
            Text(
                text = label,
                style = baseStyle.copy(color = EInkColors.Black),
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun DrawScope.drawPlusSquareIcon() {
    val w = size.width
    val h = size.height
    val stroke = 1.4.dp.toPx()
    val half = stroke / 2f
    val corner = w * 0.18f
    drawRoundRect(
        color = EInkColors.White,
        topLeft = Offset(half, half),
        size = Size(w - stroke, h - stroke),
        cornerRadius = CornerRadius(corner, corner)
    )
    drawRoundRect(
        color = EInkColors.Black,
        topLeft = Offset(half, half),
        size = Size(w - stroke, h - stroke),
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(width = stroke)
    )
    val pad = w * 0.28f
    drawLine(
        color = EInkColors.Black,
        start = Offset(w / 2f, pad),
        end = Offset(w / 2f, h - pad),
        strokeWidth = stroke,
        cap = StrokeCap.Square
    )
    drawLine(
        color = EInkColors.Black,
        start = Offset(pad, h / 2f),
        end = Offset(w - pad, h / 2f),
        strokeWidth = stroke,
        cap = StrokeCap.Square
    )
}

private fun DrawScope.drawPacmanRoundedSquareBackground(
    status: DayCellStatus,
    isToday: Boolean,
    learnedWords: Int,
    totalWords: Int,
    showDottedSpokes: Boolean
) {
    val w = size.width
    val h = size.height
    val cornerRadiusPx = (w * 0.16f).coerceIn(2.dp.toPx(), 7.dp.toPx())
    val borderWidth = (if (isToday) 2.8.dp else 1.8.dp).toPx().coerceAtMost(w * 0.14f)
    val halfBorder = borderWidth / 2f
    val rectTopLeft = Offset(halfBorder, halfBorder)
    val rectSize = Size((w - borderWidth).coerceAtLeast(1f), (h - borderWidth).coerceAtLeast(1f))
    val corner = CornerRadius(cornerRadiusPx, cornerRadiusPx)

    when (status) {
        DayCellStatus.HAS_LIST -> {
            val clipRoundRect = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = Rect(rectTopLeft, rectSize),
                        cornerRadius = corner
                    )
                )
            }

            // Base white fill
            drawRoundRect(
                color = EInkColors.White,
                topLeft = rectTopLeft,
                size = rectSize,
                cornerRadius = corner
            )

            // Clipped clockwise black Pacman pie wedge + discrete dotted integer spokes
            clipPath(clipRoundRect) {
                val safeTotal = totalWords.coerceAtLeast(1)
                val safeLearned = learnedWords.coerceIn(0, safeTotal)

                if (safeLearned >= safeTotal) {
                    drawRect(color = EInkColors.Black, topLeft = Offset.Zero, size = Size(w, h))
                } else if (safeLearned > 0) {
                    // Oversized arc radius so the wedge fills cleanly into the square corners
                    val pieRadius = w * 0.85f
                    val sweep = (safeLearned.toFloat() / safeTotal.toFloat()) * 360f
                    drawArc(
                        color = EInkColors.Black,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = true,
                        topLeft = Offset(w / 2f - pieRadius, h / 2f - pieRadius),
                        size = Size(pieRadius * 2f, pieRadius * 2f)
                    )
                }

                // Dotted radial spokes to emphasize discrete integer word slices (skipped on solid boundary)
                if (showDottedSpokes && safeTotal in 2..15) {
                    val cx = w / 2f
                    val cy = h / 2f
                    val rInner = w * 0.14f
                    val rOuter = w * 0.78f
                    val spokeStroke = (w * 0.028f).coerceIn(0.9.dp.toPx(), 1.35.dp.toPx())
                    val dashEffect = PathEffect.dashPathEffect(
                        floatArrayOf(spokeStroke * 1.5f, spokeStroke * 2.1f),
                        0f
                    )

                    for (i in 0 until safeTotal) {
                        val prevFilled = ((i - 1 + safeTotal) % safeTotal) < safeLearned
                        val nextFilled = i < safeLearned
                        if (prevFilled != nextFilled) {
                            // Solid black/white boundary edge already marks this spoke cleanly
                            continue
                        }
                        val insideBlack = prevFilled && nextFilled
                        val angleRad = (-90.0 + (i.toDouble() / safeTotal.toDouble()) * 360.0) * PI / 180.0
                        val cosA = cos(angleRad).toFloat()
                        val sinA = sin(angleRad).toFloat()
                        drawLine(
                            color = if (insideBlack) EInkColors.White else EInkColors.Black,
                            alpha = if (insideBlack) 0.88f else 0.65f,
                            start = Offset(cx + rInner * cosA, cy + rInner * sinA),
                            end = Offset(cx + rOuter * cosA, cy + rOuter * sinA),
                            strokeWidth = spokeStroke,
                            cap = StrokeCap.Round,
                            pathEffect = dashEffect
                        )
                    }
                }
            }

            // Crisp outer rounded-square border
            drawRoundRect(
                color = EInkColors.Black,
                topLeft = rectTopLeft,
                size = rectSize,
                cornerRadius = corner,
                style = Stroke(width = borderWidth)
            )
        }

        DayCellStatus.EMPTY -> {
            drawRoundRect(
                color = EInkColors.White,
                topLeft = rectTopLeft,
                size = rectSize,
                cornerRadius = corner
            )
            val dash = (w * 0.085f).coerceIn(2.dp.toPx(), 3.8.dp.toPx())
            val gap = (w * 0.07f).coerceIn(1.8.dp.toPx(), 3.dp.toPx())
            drawRoundRect(
                color = EInkColors.Black,
                topLeft = rectTopLeft,
                size = rectSize,
                cornerRadius = corner,
                style = Stroke(
                    width = if (isToday) borderWidth else 1.5.dp.toPx().coerceAtMost(w * 0.12f),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), 0f)
                )
            )
        }

        DayCellStatus.REST_DAY -> {
            drawRoundRect(
                color = EInkColors.White,
                topLeft = rectTopLeft,
                size = rectSize,
                cornerRadius = corner
            )
            if (isToday) {
                val dash = (w * 0.085f).coerceIn(2.dp.toPx(), 3.8.dp.toPx())
                drawRoundRect(
                    color = EInkRestDotColor,
                    topLeft = rectTopLeft,
                    size = rectSize,
                    cornerRadius = corner,
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), 0f)
                    )
                )
            }
            drawCircle(
                color = EInkRestDotColor,
                radius = (w * 0.065f).coerceIn(1.8.dp.toPx(), 2.6.dp.toPx()),
                center = Offset(w / 2f, h / 2f)
            )
        }

        DayCellStatus.FUTURE -> {
            drawRoundRect(
                color = EInkColors.White,
                topLeft = rectTopLeft,
                size = rectSize,
                cornerRadius = corner
            )
            drawCircle(
                color = EInkRestDotColor,
                radius = (w * 0.036f).coerceIn(1.dp.toPx(), 1.5.dp.toPx()),
                center = Offset(w / 2f, h / 2f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatrixLegendRow(strings: AppStrings) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Mini Pacman slice sample (3/5 words learned, 2 distillations)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundedSquarePacmanCell(
                cell = MatrixDayCell(
                    epochDay = 0L,
                    status = DayCellStatus.HAS_LIST,
                    isToday = false,
                    distillationsDone = 2,
                    learnedWords = 3,
                    totalWords = 5
                ),
                size = 20.dp,
                showDottedSpokes = false
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${strings.legendPacmanWords} · ${strings.legendDistillNumber}",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp)
            )
        }

        // Open study day
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundedSquarePacmanCell(
                cell = MatrixDayCell(epochDay = 0L, status = DayCellStatus.EMPTY, isToday = false),
                size = 16.dp
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = strings.legendEmpty,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp)
            )
        }

        // Rest / off day
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundedSquarePacmanCell(
                cell = MatrixDayCell(epochDay = 0L, status = DayCellStatus.REST_DAY, isToday = false),
                size = 16.dp
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = strings.legendRest,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp)
            )
        }
    }
}
