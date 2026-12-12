package com.monkee.iservplan.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import java.io.File
import java.io.FileOutputStream
import java.time.format.DateTimeFormatter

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
    val cards = remember(stats) { RecapCalculator.buildRecapCards(stats) }
    var currentIndex by remember(stats) { mutableIntStateOf(0) }
    var periodMenuExpanded by remember { mutableStateOf(false) }

    val safeIndex = currentIndex.coerceIn(0, (cards.size - 1).coerceAtLeast(0))
    val currentCard = cards[safeIndex]
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }
    val coverageText = remember(stats) {
        "Erfasst: ${stats.firstRecordedDate.format(dateFmt)} – ${stats.lastRecordedDate.format(dateFmt)} · ${stats.schoolDaysCount} Schultage"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(currentCard.gradientStartHex),
                        Color(currentCard.gradientEndHex)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .pointerInput(cards.size) {
                detectTapGestures { offset ->
                    if (offset.x < size.width * 0.30f) {
                        if (currentIndex > 0) currentIndex--
                    } else {
                        if (currentIndex < cards.lastIndex) currentIndex++
                    }
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Story progress segments
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                cards.forEachIndexed { idx, _ ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                if (idx <= safeIndex) Color.White else Color.White.copy(alpha = 0.30f)
                            )
                    )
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
                        color = Color.Black.copy(alpha = 0.22f),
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

            // Card content with transition
            AnimatedContent(
                targetState = currentCard,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(260)) + scaleIn(initialScale = 0.96f, animationSpec = tween(260)))
                        .togetherWith(fadeOut(animationSpec = tween(160)))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "RecapCardTransition"
            ) { card ->
                when (card) {
                    is RecapCard.StatHighlight -> StatHighlightContent(card, coverageText)
                    is RecapCard.SchoolTypeCard -> SchoolTypeContent(card.stats, coverageText)
                    is RecapCard.SummaryShareCard -> SummaryShareContent(
                        stats = card.stats,
                        coverageText = coverageText,
                        onShareClick = {
                            shareRecapSummaryImage(context, card.stats, coverageText)
                        }
                    )
                }
            }

            // Bottom tap hint
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (safeIndex > 0) "‹ Links tippen: Zurück" else "",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    text = "${safeIndex + 1} / ${cards.size}",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (safeIndex < cards.lastIndex) "Weiter tippen ›" else "Fertig",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun StatHighlightContent(
    card: RecapCard.StatHighlight,
    coverageText: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = card.cardEyebrow,
            color = Color.White.copy(alpha = 0.82f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.6.sp
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = card.bigValue,
            color = Color.White,
            fontSize = if (card.bigValue.length > 8) 44.sp else 64.sp,
            lineHeight = if (card.bigValue.length > 8) 48.sp else 68.sp,
            fontWeight = FontWeight.Black,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = card.unitLabel,
            color = Color.White.copy(alpha = 0.92f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(28.dp))
        Text(
            text = card.headline,
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = card.quip,
            color = Color.White.copy(alpha = 0.88f),
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = coverageText,
            color = Color.White.copy(alpha = 0.65f),
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun SchoolTypeContent(
    stats: RecapStats,
    coverageText: String
) {
    val type = stats.schoolType
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "DEIN SCHULTYP",
            color = Color.White.copy(alpha = 0.82f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.6.sp
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = type.emoji,
            fontSize = 64.sp
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = type.title,
            color = Color.White,
            fontSize = 36.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = type.tagline,
            color = Color.White.copy(alpha = 0.94f),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.Black.copy(alpha = 0.22f)
        ) {
            Text(
                text = type.ruleExplanation,
                color = Color.White.copy(alpha = 0.88f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = coverageText,
            color = Color.White.copy(alpha = 0.65f),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SummaryShareContent(
    stats: RecapStats,
    coverageText: String,
    onShareClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Privacy-safe summary card (NO names, NO teachers, NO rooms!)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Color.White.copy(alpha = 0.12f)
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
                            text = "SURFSKIN RÜCKBLICK",
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        )
                        Text(
                            text = stats.period.label,
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Text(
                        text = "${stats.schoolType.emoji} ${stats.schoolType.title}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                SummaryMetricRow(
                    leftLabel = "Schulstunden",
                    leftValue = "${stats.attendedLessons} (${RecapCalculator.formatClockHours(stats.attendedMinutes)})",
                    rightLabel = "Ausgefallen",
                    rightValue = "${stats.cancelledLessons} (${RecapCalculator.formatPercent(stats.cancellationRatePercent)})"
                )
                SummaryMetricRow(
                    leftLabel = "Mittagsschule (ab 8.)",
                    leftValue = "${stats.afternoonLessons} Std.",
                    rightLabel = "Ausschlafen",
                    rightValue = "${stats.sleepInDays} Tage"
                )
                SummaryMetricRow(
                    leftLabel = "Längste Serie o. Ausfall",
                    leftValue = "${stats.longestNoCancelStreak} Tage",
                    rightLabel = "Komplett frei",
                    rightValue = "${stats.freeDaysByCancellation} Tage"
                )

                Text(
                    text = coverageText,
                    color = Color.White.copy(alpha = 0.68f),
                    style = MaterialTheme.typography.labelSmall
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
            modifier = Modifier.fillMaxWidth()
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

/**
 * Renders a privacy-safe 1080x1350 PNG summary card (no names, no teachers, no rooms)
 * and opens the Android share sheet.
 */
private fun shareRecapSummaryImage(
    context: Context,
    stats: RecapStats,
    coverageText: String
) {
    val width = 1080
    val height = 1350
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0xFF0F172A.toInt(), 0xFF1E3A8A.toInt(), 0xFF312E81.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x22FFFFFF
    }
    canvas.drawRoundRect(RectF(64f, 80f, width - 64f, height - 80f), 48f, 48f, cardPaint)

    val eyebrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xB8FFFFFF.toInt()
        textSize = 30f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        letterSpacing = 0.12f
    }
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 68f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val typePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF93C5FD.toInt()
        textSize = 44f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xB8FFFFFF.toInt()
        textSize = 30f
    }
    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 48f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x99FFFFFF.toInt()
        textSize = 26f
    }

    canvas.drawText("SURFSKIN SCHUL-RÜCKBLICK", 116f, 178f, eyebrowPaint)
    canvas.drawText(stats.period.label, 116f, 258f, titlePaint)
    canvas.drawText("${stats.schoolType.emoji} ${stats.schoolType.title}", 116f, 326f, typePaint)

    val rows = listOf(
        "Schulstunden (ohne Ausfall)" to "${stats.attendedLessons} (${RecapCalculator.formatClockHours(stats.attendedMinutes)})",
        "Ausgefallene Stunden" to "${stats.cancelledLessons} (${RecapCalculator.formatPercent(stats.cancellationRatePercent)})",
        "Mittagsschule (ab 8. Std.)" to "${stats.afternoonLessons} Stunden",
        "Ausschlafen (1. & 2. Ausfall)" to "${stats.sleepInDays} Tage",
        "Komplett freie Tage" to "${stats.freeDaysByCancellation} Tage",
        "Längste Serie ohne Ausfall" to "${stats.longestNoCancelStreak} Schultage"
    )

    var y = 450f
    for ((lbl, valTxt) in rows) {
        canvas.drawText(lbl, 116f, y, labelPaint)
        canvas.drawText(valTxt, 116f, y + 54f, valuePaint)
        y += 132f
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
