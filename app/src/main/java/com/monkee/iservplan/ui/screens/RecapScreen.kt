package com.monkee.iservplan.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.monkee.iservplan.data.RecapCalculator
import com.monkee.iservplan.data.RecapCard
import com.monkee.iservplan.data.RecapPeriod
import com.monkee.iservplan.data.RecapStats
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val STORY_DURATION_MS = 9500L

@Composable
fun RecapFullScreenOverlay(
    stats: RecapStats,
    availablePeriods: List<RecapPeriod>,
    isSampleMode: Boolean,
    onSelectPeriod: (RecapPeriod) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val animationsDisabled = remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }

    val cards = remember(stats) { RecapCalculator.buildRecapCards(stats) }
    var currentIndex by remember(stats) { mutableIntStateOf(0) }
    var periodMenuExpanded by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var storyProgress by remember(stats) { mutableStateOf(0f) }

    val safeIndex = currentIndex.coerceIn(0, (cards.size - 1).coerceAtLeast(0))
    val currentCard = cards[safeIndex]
    val isLastCard = safeIndex == cards.lastIndex

    val dateFmt = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }
    val coverageText = remember(stats) {
        "Erfasst: ${stats.firstRecordedDate.format(dateFmt)} – ${stats.lastRecordedDate.format(dateFmt)} · ${stats.schoolDaysCount} Schultage"
    }

    // Smooth background gradient transitions
    val bgStart by animateColorAsState(
        targetValue = Color(currentCard.gradientStartHex),
        animationSpec = tween(if (animationsDisabled) 0 else 550),
        label = "BgStart"
    )
    val bgEnd by animateColorAsState(
        targetValue = Color(currentCard.gradientEndHex),
        animationSpec = tween(if (animationsDisabled) 0 else 550),
        label = "BgEnd"
    )

    // Auto-advance timer (pauses while holding, disabled on last card or when animations are off)
    LaunchedEffect(safeIndex, isLastCard, animationsDisabled, periodMenuExpanded) {
        if (animationsDisabled || isLastCard) {
            storyProgress = if (isLastCard) 1f else 0f
            return@LaunchedEffect
        }
        storyProgress = 0f
        var elapsedMs = 0L
        var lastFrameNanos = withFrameNanos { it }
        while (elapsedMs < STORY_DURATION_MS) {
            val frameNanos = withFrameNanos { it }
            val deltaMs = ((frameNanos - lastFrameNanos) / 1_000_000L).coerceIn(0L, 100L)
            lastFrameNanos = frameNanos
            if (!isPaused && !periodMenuExpanded) {
                elapsedMs += deltaMs
                storyProgress = (elapsedMs.toFloat() / STORY_DURATION_MS.toFloat()).coerceIn(0f, 1f)
            }
        }
        if (currentIndex < cards.lastIndex) {
            currentIndex++
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = listOf(bgStart, bgEnd)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .pointerInput(stats) {
                detectTapGestures(
                    onPress = {
                        isPaused = true
                        try {
                            awaitRelease()
                        } finally {
                            isPaused = false
                        }
                    },
                    onLongPress = {
                        // Long press only pauses; do not advance on release
                    },
                    onTap = { offset ->
                        if (offset.x < size.width * 0.30f) {
                            if (currentIndex > 0) currentIndex--
                        } else {
                            if (currentIndex < cards.lastIndex) currentIndex++
                        }
                    }
                )
            }
    ) {
        // Soft moving background blobs
        DriftingBackgroundBlobs(animationsDisabled = animationsDisabled)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Story progress bars
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                cards.forEachIndexed { idx, _ ->
                    val fillFraction = when {
                        idx < safeIndex -> 1f
                        idx == safeIndex -> if (animationsDisabled || isLastCard) 1f else storyProgress
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.26f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fillFraction)
                                .background(Color.White)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Top bar: period pill (+ switcher if multiple) & close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.24f),
                        modifier = if (availablePeriods.size > 1 && !isSampleMode) {
                            Modifier.clickable { periodMenuExpanded = true }
                        } else {
                            Modifier
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isSampleMode) "${stats.period.label} · Beispieldaten" else stats.period.label,
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (availablePeriods.size > 1 && !isSampleMode) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = "Zeitraum wechseln",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = periodMenuExpanded,
                        onDismissRequest = { periodMenuExpanded = false }
                    ) {
                        availablePeriods.forEach { period ->
                            DropdownMenuItem(
                                text = { Text(period.label) },
                                onClick = {
                                    periodMenuExpanded = false
                                    onSelectPeriod(period)
                                }
                            )
                        }
                    }
                }

                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Schließen",
                        tint = Color.White
                    )
                }
            }

            // Card content
            AnimatedContent(
                targetState = currentCard,
                transitionSpec = {
                    if (animationsDisabled) {
                        fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                    } else {
                        (fadeIn(animationSpec = tween(240)) + scaleIn(initialScale = 0.97f, animationSpec = tween(240)))
                            .togetherWith(fadeOut(animationSpec = tween(140)))
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "RecapCardTransition"
            ) { card ->
                when (card) {
                    is RecapCard.IntroCard -> IntroCardContent(card, coverageText, animationsDisabled)
                    is RecapCard.StatHighlight -> StatHighlightContent(card, coverageText, animationsDisabled)
                    is RecapCard.SchoolTypeCard -> SchoolTypeContent(card.stats, coverageText, animationsDisabled)
                    is RecapCard.SummaryShareCard -> SummaryShareContent(
                        stats = card.stats,
                        coverageText = coverageText,
                        animationsDisabled = animationsDisabled,
                        onShareClick = {
                            shareRecapSummaryImage(context, card.stats, coverageText)
                        }
                    )
                }
            }

            // Bottom navigation hint
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (safeIndex > 0) "‹ Zurück" else "",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    text = if (isPaused && !isLastCard) "Pausiert" else "${safeIndex + 1} / ${cards.size}",
                    color = Color.White.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (!isLastCard) "Weiter ›" else "Fertig",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun DriftingBackgroundBlobs(animationsDisabled: Boolean) {
    val t = if (animationsDisabled) {
        0.25f
    } else {
        val infinite = rememberInfiniteTransition(label = "RecapBlobs")
        val anim by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(9000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "BlobDrift"
        )
        anim
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawCircle(
            color = Color.White.copy(alpha = 0.08f),
            radius = w * 0.45f,
            center = Offset(w * (0.2f + 0.35f * t), h * (0.18f + 0.12f * t))
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.14f),
            radius = w * 0.55f,
            center = Offset(w * (0.85f - 0.3f * t), h * (0.78f - 0.14f * t))
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.06f),
            radius = w * 0.30f,
            center = Offset(w * (0.75f - 0.25f * t), h * (0.35f + 0.18f * t))
        )
    }
}

@Composable
private fun IntroCardContent(
    card: RecapCard.IntroCard,
    coverageText: String,
    animationsDisabled: Boolean
) {
    val progress = rememberCardProgress(card.id, durationMs = 1700, animationsDisabled = animationsDisabled)
    val showEyebrow = animationsDisabled || progress > 0.05f
    val showTitle = animationsDisabled || progress > 0.20f
    val showSub = animationsDisabled || progress > 0.45f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = size.minDimension * 0.46f
            for (ring in 1..3) {
                val p = ((progress * 1.4f) - (ring - 1) * 0.18f).coerceIn(0f, 1f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.22f * (1f - 0.25f * ring) * p),
                    radius = maxR * (0.35f + 0.22f * ring) * p,
                    center = Offset(cx, cy),
                    style = Stroke(width = 4.dp.toPx())
                )
            }
            drawCircle(
                color = Color.White.copy(alpha = 0.90f * progress),
                radius = 12.dp.toPx() * progress,
                center = Offset(cx, cy)
            )
            // Sparkles
            val sparkOffsets = listOf(-0.28f to -0.25f, 0.30f to -0.20f, -0.22f to 0.28f, 0.26f to 0.26f)
            sparkOffsets.forEachIndexed { idx, (ox, oy) ->
                val sp = ((progress - 0.25f - idx * 0.1f) * 2f).coerceIn(0f, 1f)
                if (sp > 0f) {
                    drawCircle(
                        color = Color(0xFFFDE047).copy(alpha = sp),
                        radius = 4.5.dp.toPx() * sp,
                        center = Offset(cx + size.width * ox, cy + size.height * oy)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "SURFSKIN WRAPPED",
            color = Color.White.copy(alpha = 0.80f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp,
            modifier = Modifier.alpha(if (showEyebrow) 1f else 0f)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = card.introTitle,
            color = Color.White,
            fontSize = 42.sp,
            lineHeight = 46.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            modifier = Modifier.alpha(if (showTitle) 1f else 0f)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "${card.stats.schoolDaysCount} Schultage · ${card.stats.attendedLessons} Stunden",
            color = Color.White.copy(alpha = 0.92f),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.alpha(if (showSub) 1f else 0f)
        )
        Spacer(modifier = Modifier.height(22.dp))
        Text(
            text = coverageText,
            color = Color.White.copy(alpha = 0.65f),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.alpha(if (showSub) 1f else 0f)
        )
    }
}

@Composable
private fun StatHighlightContent(
    card: RecapCard.StatHighlight,
    coverageText: String,
    animationsDisabled: Boolean
) {
    val context = LocalContext.current
    val animProgress = rememberCardProgress(card.cardId, durationMs = 1650, animationsDisabled = animationsDisabled)

    // Count-up with FastOutSlowInEasing (slower at the end) + subtle haptic tick at completion
    val easedCountProgress = remember(animProgress) { FastOutSlowInEasing.transform(animProgress) }
    val displayValue = if (card.numericTarget != null) {
        val currentNum = if (animationsDisabled) card.numericTarget else (card.numericTarget * easedCountProgress).roundToInt()
        "$currentNum"
    } else {
        card.bigValue
    }

    LaunchedEffect(card.cardId, animationsDisabled) {
        if (!animationsDisabled && card.numericTarget != null) {
            delay(1600L)
            triggerShortVibration(context)
        }
    }

    val showEyebrow = animationsDisabled || animProgress >= 0.02f
    val showNumber = animationsDisabled || animProgress >= 0.14f
    val showTitle = animationsDisabled || animProgress >= 0.42f
    val showQuip = animationsDisabled || animProgress >= 0.66f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        CardMotifCanvas(
            card = card,
            progress = if (animationsDisabled) 1f else animProgress,
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = card.cardEyebrow,
            color = Color.White.copy(alpha = 0.84f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.6.sp,
            modifier = Modifier.alpha(if (showEyebrow) 1f else 0f)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = displayValue,
            color = Color.White,
            fontSize = if (displayValue.length > 8) 44.sp else 64.sp,
            lineHeight = if (displayValue.length > 8) 48.sp else 68.sp,
            fontWeight = FontWeight.Black,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alpha(if (showNumber) 1f else 0f)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = card.unitLabel,
            color = Color.White.copy(alpha = 0.92f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.alpha(if (showTitle) 1f else 0f)
        )
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = card.headline,
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.alpha(if (showTitle) 1f else 0f)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = card.quip,
            color = Color.White.copy(alpha = 0.88f),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.alpha(if (showQuip) 1f else 0f)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = coverageText,
            color = Color.White.copy(alpha = 0.65f),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.alpha(if (showQuip) 1f else 0f)
        )
    }
}

@Composable
private fun CardMotifCanvas(
    card: RecapCard.StatHighlight,
    progress: Float,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when (card.cardId) {
                "attended" -> drawDotGridMotif(progress)
                "cancelled" -> drawCancellationRingMotif(progress, card.cancellationRatePercent)
                "afternoon" -> drawSettingSunMotif(progress)
                "sleep_in" -> drawMoonToSunMotif(progress)
                "early_end" -> drawClockForwardMotif(progress)
                "free_days" -> drawConfettiMotif(progress)
                "luckiest_day" -> drawWeekdayBarsMotif(progress, card.weekdayCancellations, card.highlightWeekday)
                "loyal_course" -> drawMedalMotif(progress)
                "early_bird" -> drawRisingSunMotif(progress)
                "rooms" -> drawRoomPathMotif(progress)
                "streak" -> drawChainMotif(progress)
            }
        }
        if (card.cardId == "luckiest_day") {
            val labels = listOf("Mo", "Di", "Mi", "Do", "Fr")
            val days = listOf(
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                days.forEachIndexed { idx, dow ->
                    val isWinner = dow == card.highlightWeekday
                    Text(
                        text = labels[idx],
                        color = if (isWinner) Color.White else Color.White.copy(alpha = 0.65f),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isWinner) FontWeight.Black else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawDotGridMotif(progress: Float) {
    val cols = 10
    val rows = 4
    val totalDots = cols * rows
    val filledCount = (totalDots * progress).roundToInt()
    val spacingX = size.width / (cols + 1)
    val spacingY = size.height / (rows + 1)
    var idx = 0
    for (r in 1..rows) {
        for (c in 1..cols) {
            val active = idx < filledCount
            drawCircle(
                color = if (active) Color.White else Color.White.copy(alpha = 0.22f),
                radius = if (active) 5.5.dp.toPx() else 4.dp.toPx(),
                center = Offset(spacingX * c, spacingY * r)
            )
            idx++
        }
    }
}

private fun DrawScope.drawCancellationRingMotif(progress: Float, ratePercent: Double) {
    val diameter = size.minDimension * 0.78f
    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
    val strokeW = 12.dp.toPx()
    drawArc(
        color = Color.White.copy(alpha = 0.22f),
        startAngle = -90f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = topLeft,
        size = Size(diameter, diameter),
        style = Stroke(width = strokeW, cap = StrokeCap.Round)
    )
    val targetSweep = ((ratePercent.toFloat().coerceIn(2f, 100f)) / 100f) * 360f
    drawArc(
        color = Color.White,
        startAngle = -90f,
        sweepAngle = targetSweep * progress,
        useCenter = false,
        topLeft = topLeft,
        size = Size(diameter, diameter),
        style = Stroke(width = strokeW, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawSettingSunMotif(progress: Float) {
    val horizonY = size.height * 0.74f
    val sunR = 24.dp.toPx()
    val sunY = size.height * (0.28f + 0.56f * progress)
    val cx = size.width * 0.5f

    clipRect(left = 0f, top = 0f, right = size.width, bottom = horizonY) {
        drawCircle(
            color = Color(0xFFFDBA74),
            radius = sunR,
            center = Offset(cx, sunY)
        )
    }
    drawLine(
        color = Color.White.copy(alpha = 0.85f),
        start = Offset(size.width * 0.15f, horizonY),
        end = Offset(size.width * 0.85f, horizonY),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawMoonToSunMotif(progress: Float) {
    val cx = size.width * 0.5f
    val horizonY = size.height * 0.78f
    if (progress < 0.55f) {
        val moonAlpha = 1f - (progress / 0.55f).coerceIn(0f, 1f) * 0.35f
        val moonR = 22.dp.toPx()
        val moonCenter = Offset(cx - 24.dp.toPx(), size.height * 0.45f)
        drawCircle(
            color = Color(0xFFFEF08A).copy(alpha = moonAlpha),
            radius = moonR,
            center = moonCenter
        )
        drawCircle(
            color = Color(0xFF0F766E),
            radius = moonR * 0.82f,
            center = Offset(moonCenter.x + 10.dp.toPx(), moonCenter.y - 6.dp.toPx())
        )
        // Simple "Z" zigzag strokes
        val zAlpha = (1f - progress * 1.6f).coerceIn(0f, 1f)
        if (zAlpha > 0f) {
            for (i in 0..2) {
                val zx = cx + 16.dp.toPx() + i * 16.dp.toPx()
                val zy = size.height * 0.48f - i * 14.dp.toPx()
                val zs = 8.dp.toPx()
                val p = Path().apply {
                    moveTo(zx, zy)
                    lineTo(zx + zs, zy)
                    lineTo(zx, zy + zs)
                    lineTo(zx + zs, zy + zs)
                }
                drawPath(p, color = Color.White.copy(alpha = zAlpha), style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    } else {
        val sunP = ((progress - 0.55f) / 0.45f).coerceIn(0f, 1f)
        val sunY = size.height * (0.85f - 0.45f * sunP)
        drawCircle(
            color = Color(0xFFFDE047),
            radius = 22.dp.toPx(),
            center = Offset(cx, sunY)
        )
    }
    drawLine(
        color = Color.White.copy(alpha = 0.75f),
        start = Offset(size.width * 0.15f, horizonY),
        end = Offset(size.width * 0.85f, horizonY),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawClockForwardMotif(progress: Float) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = size.minDimension * 0.38f
    drawCircle(
        color = Color.White.copy(alpha = 0.90f),
        radius = r,
        center = Offset(cx, cy),
        style = Stroke(width = 4.dp.toPx())
    )
    // Minute hand rotates forward 240 deg
    rotate(degrees = -90f + 240f * progress, pivot = Offset(cx, cy)) {
        drawLine(
            color = Color.White,
            start = Offset(cx, cy),
            end = Offset(cx + r * 0.72f, cy),
            strokeWidth = 3.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
    // Hour hand rotates forward 45 deg
    rotate(degrees = -40f + 45f * progress, pivot = Offset(cx, cy)) {
        drawLine(
            color = Color.White.copy(alpha = 0.85f),
            start = Offset(cx, cy),
            end = Offset(cx + r * 0.48f, cy),
            strokeWidth = 4.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
    drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(cx, cy))
}

private fun DrawScope.drawConfettiMotif(progress: Float) {
    val colors = listOf(Color(0xFFFDE047), Color(0xFFFFFFFF), Color(0xFF93C5FD), Color(0xFFF9A8D4), Color(0xFF6EE7B7))
    for (i in 0 until 18) {
        val fx = ((i * 53 + 17) % 90 + 5) / 100f
        val startY = ((i * 29) % 40) / 100f
        val y = (startY + progress * (0.45f + (i % 4) * 0.14f)).coerceIn(0f, 0.95f)
        val c = colors[i % colors.size]
        drawRoundRect(
            color = c.copy(alpha = 0.92f),
            topLeft = Offset(size.width * fx, size.height * y),
            size = Size(8.dp.toPx(), 4.5.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx())
        )
    }
}

private fun DrawScope.drawWeekdayBarsMotif(
    progress: Float,
    counts: Map<DayOfWeek, Int>,
    winner: DayOfWeek?
) {
    val days = listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY
    )
    val maxVal = (counts.values.maxOrNull() ?: 1).coerceAtLeast(1)
    val slotW = size.width / days.size
    val barW = slotW * 0.44f
    val maxBarH = size.height * 0.85f

    days.forEachIndexed { idx, dow ->
        val value = counts[dow] ?: 0
        val ratio = value.toFloat() / maxVal.toFloat()
        val barH = (maxBarH * ratio * progress).coerceAtLeast(if (value > 0) 6.dp.toPx() else 3.dp.toPx())
        val left = idx * slotW + (slotW - barW) / 2f
        val top = size.height - barH
        val isWinner = dow == winner
        if (isWinner && progress > 0.7f) {
            drawRoundRect(
                color = Color(0xFFFDE047).copy(alpha = 0.35f * progress),
                topLeft = Offset(left - 4.dp.toPx(), top - 4.dp.toPx()),
                size = Size(barW + 8.dp.toPx(), barH + 8.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx())
            )
        }
        drawRoundRect(
            color = if (isWinner) Color(0xFFFDE047) else Color.White.copy(alpha = 0.55f),
            topLeft = Offset(left, top),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(8.dp.toPx())
        )
    }
}

private fun DrawScope.drawMedalMotif(progress: Float) {
    val cx = size.width / 2f
    val dropY = size.height * (0.15f + 0.45f * FastOutSlowInEasing.transform(progress))
    // Ribbon
    drawLine(
        color = Color(0xFFEF4444),
        start = Offset(cx - 14.dp.toPx(), 0f),
        end = Offset(cx, dropY - 18.dp.toPx()),
        strokeWidth = 8.dp.toPx()
    )
    drawLine(
        color = Color(0xFFDC2626),
        start = Offset(cx + 14.dp.toPx(), 0f),
        end = Offset(cx, dropY - 18.dp.toPx()),
        strokeWidth = 8.dp.toPx()
    )
    drawCircle(color = Color(0xFFFACC15), radius = 24.dp.toPx(), center = Offset(cx, dropY))
    drawCircle(
        color = Color(0xFFFEF08A),
        radius = 17.dp.toPx(),
        center = Offset(cx, dropY),
        style = Stroke(width = 2.5.dp.toPx())
    )
}

private fun DrawScope.drawRisingSunMotif(progress: Float) {
    val cx = size.width / 2f
    val horizonY = size.height * 0.76f
    val sunY = size.height * (0.85f - 0.46f * progress)
    val r = 22.dp.toPx()

    for (i in 0 until 8) {
        val angle = (i * 45.0) * (PI / 180.0)
        val inner = r + 6.dp.toPx()
        val outer = r + 14.dp.toPx() * progress
        drawLine(
            color = Color(0xFFFDE047).copy(alpha = 0.85f * progress),
            start = Offset(cx + (inner * cos(angle)).toFloat(), sunY + (inner * sin(angle)).toFloat()),
            end = Offset(cx + (outer * cos(angle)).toFloat(), sunY + (outer * sin(angle)).toFloat()),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
    drawCircle(color = Color(0xFFFDE047), radius = r, center = Offset(cx, sunY))
    drawLine(
        color = Color.White.copy(alpha = 0.85f),
        start = Offset(size.width * 0.15f, horizonY),
        end = Offset(size.width * 0.85f, horizonY),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawRoomPathMotif(progress: Float) {
    val nodes = listOf(
        Offset(size.width * 0.15f, size.height * 0.65f),
        Offset(size.width * 0.38f, size.height * 0.28f),
        Offset(size.width * 0.64f, size.height * 0.68f),
        Offset(size.width * 0.85f, size.height * 0.34f)
    )
    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
    for (i in 0 until nodes.lastIndex) {
        val segP = ((progress * nodes.lastIndex) - i).coerceIn(0f, 1f)
        if (segP > 0f) {
            val end = Offset(
                nodes[i].x + (nodes[i + 1].x - nodes[i].x) * segP,
                nodes[i].y + (nodes[i + 1].y - nodes[i].y) * segP
            )
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = nodes[i],
                end = end,
                strokeWidth = 3.dp.toPx(),
                pathEffect = dash
            )
        }
    }
    nodes.forEachIndexed { idx, pt ->
        val nodeP = ((progress * nodes.size) - idx).coerceIn(0f, 1f)
        drawCircle(
            color = if (nodeP > 0.3f) Color.White else Color.White.copy(alpha = 0.25f),
            radius = 7.dp.toPx(),
            center = pt
        )
    }
}

private fun DrawScope.drawChainMotif(progress: Float) {
    val links = 6
    val lit = (links * progress).roundToInt()
    val startX = size.width * 0.14f
    val step = (size.width * 0.72f) / (links - 1)
    val cy = size.height * 0.5f

    for (i in 0 until links) {
        val active = i < lit
        val cx = startX + i * step
        val w = 26.dp.toPx()
        val h = 15.dp.toPx()
        drawRoundRect(
            color = if (active) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.25f),
            topLeft = Offset(cx - w / 2f, cy - h / 2f),
            size = Size(w, h),
            cornerRadius = CornerRadius(h / 2f),
            style = Stroke(width = if (active) 4.dp.toPx() else 2.5.dp.toPx())
        )
    }
}

@Composable
private fun SchoolTypeContent(
    stats: RecapStats,
    coverageText: String,
    animationsDisabled: Boolean
) {
    val type = stats.schoolType
    var revealed by remember(stats) { mutableStateOf(animationsDisabled) }

    LaunchedEffect(stats, animationsDisabled) {
        if (!animationsDisabled) {
            revealed = false
            delay(1300L)
            revealed = true
        }
    }

    val rotationY by animateFloatAsState(
        targetValue = if (revealed) 0f else 180f,
        animationSpec = tween(durationMillis = if (animationsDisabled) 0 else 900, easing = FastOutSlowInEasing),
        label = "SchoolTypeFlip"
    )
    val sheenProgress = remember { Animatable(0f) }
    LaunchedEffect(revealed, animationsDisabled) {
        if (revealed && !animationsDisabled) {
            sheenProgress.snapTo(0f)
            sheenProgress.animateTo(1f, animationSpec = tween(1100, easing = LinearEasing))
        }
    }

    val showFront = rotationY <= 90f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    this.rotationY = rotationY
                    cameraDistance = 14f * density
                },
            shape = RoundedCornerShape(24.dp),
            color = Color.Black.copy(alpha = 0.26f),
            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.35f))
        ) {
            Box {
                if (!showFront) {
                    // Back of card during suspense
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp)
                            .graphicsLayer { this.rotationY = 180f },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "?",
                            color = Color.White,
                            fontSize = 64.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "Dein Schultyp wird ermittelt...",
                            color = Color.White.copy(alpha = 0.88f),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "DEIN SCHULTYP",
                            color = Color.White.copy(alpha = 0.82f),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.6.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(text = type.emoji, fontSize = 60.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = type.title,
                            color = Color.White,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = type.tagline,
                            color = Color.White.copy(alpha = 0.94f),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = type.ruleExplanation,
                                color = Color.White.copy(alpha = 0.90f),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = coverageText,
                            color = Color.White.copy(alpha = 0.65f),
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Sheen sweep overlay
                if (revealed && sheenProgress.value > 0f && sheenProgress.value < 1f) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val x = size.width * (-0.3f + 1.6f * sheenProgress.value)
                        drawLine(
                            color = Color.White.copy(alpha = 0.25f),
                            start = Offset(x, 0f),
                            end = Offset(x - size.width * 0.28f, size.height),
                            strokeWidth = 44.dp.toPx()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryShareContent(
    stats: RecapStats,
    coverageText: String,
    animationsDisabled: Boolean,
    onShareClick: () -> Unit
) {
    val progress = rememberCardProgress("summary_share", durationMs = 1800, animationsDisabled = animationsDisabled)
    val showRow1 = animationsDisabled || progress >= 0.18f
    val showRow2 = animationsDisabled || progress >= 0.42f
    val showRow3 = animationsDisabled || progress >= 0.66f
    val showBtn = animationsDisabled || progress >= 0.85f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Collectible card look (NO names, NO teachers, NO rooms!)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0B1120).copy(alpha = 0.72f),
            border = BorderStroke(
                width = 2.dp,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF60A5FA), Color(0xFFC084FC), Color(0xFFF472B6))
                )
            )
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "SURFSKIN SAMMELKARTE",
                            color = Color(0xFF93C5FD),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.4.sp
                        )
                        Text(
                            text = stats.period.label,
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${stats.schoolType.emoji} ${stats.schoolType.title}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Box(modifier = Modifier.alpha(if (showRow1) 1f else 0f)) {
                    SummaryMetricRow(
                        leftLabel = "Schulstunden",
                        leftValue = "${stats.attendedLessons} (${RecapCalculator.formatClockHours(stats.attendedMinutes)})",
                        rightLabel = "Ausgefallen",
                        rightValue = "${stats.cancelledLessons} (${RecapCalculator.formatPercent(stats.cancellationRatePercent)})"
                    )
                }
                Box(modifier = Modifier.alpha(if (showRow2) 1f else 0f)) {
                    SummaryMetricRow(
                        leftLabel = "Mittagsschule (ab 8.)",
                        leftValue = "${stats.afternoonLessons} Std.",
                        rightLabel = "Ausschlafen",
                        rightValue = "${stats.sleepInDays} Tage"
                    )
                }
                Box(modifier = Modifier.alpha(if (showRow3) 1f else 0f)) {
                    SummaryMetricRow(
                        leftLabel = "Längste Serie o. Ausfall",
                        leftValue = "${stats.longestNoCancelStreak} Tage",
                        rightLabel = "Komplett frei",
                        rightValue = "${stats.freeDaysByCancellation} Tage"
                    )
                }

                Text(
                    text = coverageText,
                    color = Color.White.copy(alpha = 0.68f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.alpha(if (showRow3) 1f else 0f)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Button(
            onClick = onShareClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Color(0xFF0F172A)
            ),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (showBtn) 1f else 0f)
        ) {
            Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Als Bild teilen",
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SummaryMetricRow(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = leftLabel,
                color = Color.White.copy(alpha = 0.70f),
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                text = leftValue,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rightLabel,
                color = Color.White.copy(alpha = 0.70f),
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                text = rightValue,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun rememberCardProgress(
    key: String,
    durationMs: Int,
    animationsDisabled: Boolean
): Float {
    val anim = remember(key) { Animatable(if (animationsDisabled) 1f else 0f) }
    LaunchedEffect(key, animationsDisabled) {
        if (animationsDisabled) {
            anim.snapTo(1f)
        } else {
            anim.snapTo(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
            )
        }
    }
    return anim.value
}

private fun triggerShortVibration(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.vibrate(
                VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } else {
            @Suppress("DEPRECATION")
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v?.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v?.vibrate(18L)
            }
        }
    } catch (_: Exception) {
    }
}

/**
 * Renders a privacy-safe 1080x1350 PNG summary card matching the collectible card design
 * (strictly NO names, NO teachers, NO rooms) and opens the Android share sheet.
 */
private fun shareRecapSummaryImage(
    context: Context,
    stats: RecapStats,
    coverageText: String
) {
    val width = 1080
    val height = 1350
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)

    val bgPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0xFF0F172A.toInt(), 0xFF1E3A8A.toInt(), 0xFF312E81.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    val cardRect = RectF(64f, 80f, width - 64f, height - 80f)
    val cardPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = 0xB80B1120.toInt()
    }
    canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)

    val borderPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeWidth = 6f
        shader = LinearGradient(
            cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
            intArrayOf(0xFF60A5FA.toInt(), 0xFFC084FC.toInt(), 0xFFF472B6.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRoundRect(cardRect, 48f, 48f, borderPaint)

    val eyebrowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF93C5FD.toInt()
        textSize = 28f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        letterSpacing = 0.12f
    }
    val titlePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 64f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val typePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 40f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val labelPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = 0xB3FFFFFF.toInt()
        textSize = 28f
    }
    val valuePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 44f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val footerPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = 0x99FFFFFF.toInt()
        textSize = 24f
    }

    canvas.drawText("SURFSKIN SAMMELKARTE", 116f, 174f, eyebrowPaint)
    canvas.drawText(stats.period.label, 116f, 250f, titlePaint)
    canvas.drawText("${stats.schoolType.emoji} ${stats.schoolType.title}", 116f, 316f, typePaint)

    val rows = listOf(
        "Schulstunden (ohne Ausfall)" to "${stats.attendedLessons} (${RecapCalculator.formatClockHours(stats.attendedMinutes)})",
        "Ausgefallene Stunden" to "${stats.cancelledLessons} (${RecapCalculator.formatPercent(stats.cancellationRatePercent)})",
        "Mittagsschule (ab 8. Std.)" to "${stats.afternoonLessons} Stunden",
        "Ausschlafen (1. & 2. Ausfall)" to "${stats.sleepInDays} Tage",
        "Komplett freie Tage" to "${stats.freeDaysByCancellation} Tage",
        "Längste Serie ohne Ausfall" to "${stats.longestNoCancelStreak} Schultage"
    )

    var y = 436f
    for ((lbl, valTxt) in rows) {
        canvas.drawText(lbl, 116f, y, labelPaint)
        canvas.drawText(valTxt, 116f, y + 50f, valuePaint)
        y += 130f
    }

    canvas.drawText(coverageText, 116f, height - 130f, footerPaint)

    try {
        val shareDir = File(context.cacheDir, "recap_share").apply { mkdirs() }
        val outFile = File(shareDir, "rueckblick_${stats.period.id}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Mein SurfSkin Rückblick: ${stats.period.label}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Rückblick teilen"))
    } catch (_: Exception) {
    } finally {
        bitmap.recycle()
    }
}
