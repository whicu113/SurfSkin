package com.monkee.iservplan.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.monkee.iservplan.data.BlockVisualState
import com.monkee.iservplan.data.FriendOverlap
import com.monkee.iservplan.data.LessonFocusLogic
import com.monkee.iservplan.data.SubjectColorManager
import com.monkee.iservplan.data.TagesbandCopy
import com.monkee.iservplan.data.TagesbandLayout
import com.monkee.iservplan.data.TimelineBlock
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.ui.theme.FriendColorPalette
import com.monkee.iservplan.ui.theme.InterFontFamily
import com.monkee.iservplan.ui.theme.SpaceGroteskFontFamily
import com.monkee.iservplan.ui.theme.SubjectGreen
import com.monkee.iservplan.ui.theme.SubjectLime
import com.monkee.iservplan.ui.theme.SubjectPink
import com.monkee.iservplan.ui.theme.TagesbandDimens
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.ZoneId

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Full-screen portrait-only Focus Mode for the currently running lesson.
 * Any tap anywhere or system Back exits cleanly and restores system bars & screen timeout.
 */
@Composable
fun LessonFocusScreen(
    block: TimelineBlock.LessonBlock,
    subjectColor: Color,
    cardFriends: List<FriendOverlap.CardFriendBadge> = emptyList(),
    onExit: () -> Unit,
    clockSecondsProvider: () -> Int = {
        val t = LocalTime.now(ZoneId.systemDefault())
        t.hour * 3600 + t.minute * 60 + t.second
    }
) {
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
    val view = LocalView.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var nowSeconds by remember { mutableIntStateOf(clockSecondsProvider()) }

    // Exit automatically if rotated to landscape
    LaunchedEffect(isPortrait) {
        if (!isPortrait) {
            onExit()
        }
    }

    // Tick once per second while visible; exit when lesson finishes
    LaunchedEffect(block.id, block.endMinutes, isPortrait) {
        while (isPortrait) {
            nowSeconds = clockSecondsProvider()
            if (LessonFocusLogic.shouldExit(isPortrait, block, nowSeconds)) {
                onExit()
                break
            }
            delay(1000L)
        }
    }

    // Keep screen on & hide system bars while focus mode is visible; always restore cleanly
    DisposableEffect(view, lifecycleOwner) {
        val window = context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        fun setActive(active: Boolean) {
            if (active) {
                window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                controller?.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller?.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        setActive(true)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> setActive(true)
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> setActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            setActive(false)
        }
    }

    BackHandler(onBack = onExit)

    val progress = remember(block.startMinutes, block.endMinutes, block.status, nowSeconds) {
        LessonFocusLogic.calculateProgress(
            startMinutes = block.startMinutes,
            endMinutes = block.endMinutes,
            status = block.status,
            nowSecondsOfDay = nowSeconds
        )
    }

    LessonFocusContent(
        block = block,
        subjectColor = subjectColor,
        progress = progress,
        cardFriends = cardFriends,
        onExit = onExit
    )
}

@Composable
private fun LessonFocusContent(
    block: TimelineBlock.LessonBlock,
    subjectColor: Color,
    progress: LessonFocusLogic.LessonFocusProgress,
    cardFriends: List<FriendOverlap.CardFriendBadge>,
    onExit: () -> Unit
) {
    val textColor = SubjectColorManager.contrastTextColor(subjectColor)
    val mutedColor = textColor.copy(alpha = 0.78f)
    val a11y = "${block.subjectFullName} ${block.courseCode}, ${progress.percent} Prozent, noch ${progress.remainingMinutes} Minuten. Tippen zum Beenden."

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(subjectColor)
            .systemBarsPadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onExit
            )
            .semantics { contentDescription = a11y }
            .padding(horizontal = 28.dp, vertical = 32.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top: time range & room
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${block.startTimeText}–${block.endTimeText}",
                    style = TextStyle(
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = mutedColor
                )
                if (block.room.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${TagesbandCopy.LABEL_ROOM} ${block.room}",
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        ),
                        color = mutedColor
                    )
                }
            }

            // Center: giant subject abbreviation, name, countdown, and progress bar
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = block.courseCode,
                    style = TextStyle(
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 96.sp,
                        lineHeight = 96.sp,
                        letterSpacing = (-3).sp
                    ),
                    color = textColor,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = block.subjectFullName,
                    style = TextStyle(
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 26.sp,
                        lineHeight = 32.sp
                    ),
                    color = textColor.copy(alpha = 0.9f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(44.dp))

                // Remaining time
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "noch ",
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 20.sp
                        ),
                        color = mutedColor,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                    if (progress.remainingMinutes >= 60) {
                        Text(
                            text = TagesbandLayout.formatDurationCompact(progress.remainingMinutes),
                            style = TextStyle(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 48.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = textColor
                        )
                    } else {
                        Text(
                            text = progress.remainingMinutes.toString(),
                            style = TextStyle(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 72.sp,
                                lineHeight = 72.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = textColor
                        )
                        Text(
                            text = " Min",
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 20.sp
                            ),
                            color = mutedColor,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Bold progress bar matching Tagesband card
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                ) {
                    val trackH = 14.dp.toPx()
                    val centerY = size.height / 2f
                    val topY = centerY - trackH / 2f
                    drawRoundRect(
                        color = textColor.copy(alpha = 0.22f),
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                    val fillW = (size.width * progress.fraction).coerceIn(0f, size.width)
                    if (fillW > 0f) {
                        drawRoundRect(
                            color = textColor,
                            topLeft = Offset(0f, topY),
                            size = Size(fillW, trackH),
                            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                        )
                    }
                    val knobR = 11.dp.toPx()
                    val knobX = fillW.coerceIn(knobR, (size.width - knobR).coerceAtLeast(knobR))
                    drawCircle(color = Color.White, radius = knobR, center = Offset(knobX, centerY))
                    drawCircle(
                        color = textColor,
                        radius = knobR,
                        center = Offset(knobX, centerY),
                        style = Stroke(width = 4.dp.toPx())
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "${progress.percent} % geschafft",
                    style = TextStyle(
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = mutedColor
                )

                if (cardFriends.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        cardFriends.take(6).forEach { badge ->
                            val bg = FriendColorPalette[badge.colorIndex % FriendColorPalette.size]
                            val fg = SubjectColorManager.contrastTextColor(bg)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(bg)
                                    .border(1.5.dp, subjectColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = badge.initials,
                                    style = TextStyle(
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    ),
                                    color = fg
                                )
                            }
                        }
                        if (cardFriends.size > 6) {
                            Text(
                                text = "+${cardFriends.size - 6}",
                                style = TextStyle(
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                ),
                                color = mutedColor
                            )
                        }
                    }
                }
            }

            // Bottom subtle hint
            Text(
                text = "Tippen zum Beenden",
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                ),
                color = textColor.copy(alpha = 0.58f)
            )
        }
    }
}

private fun sampleFocusBlock(
    courseCode: String = "E1",
    subjectName: String = "Englisch",
    startMin: Int = 585,
    endMin: Int = 675
) = TimelineBlock.LessonBlock(
    id = "preview_focus",
    startMinutes = startMin,
    endMinutes = endMin,
    startTimeText = TagesbandLayout.formatMinutes(startMin),
    endTimeText = TagesbandLayout.formatMinutes(endMin),
    topDp = 0f,
    heightDp = 112f,
    courseCode = courseCode,
    subjectFullName = subjectName,
    room = "1.32",
    status = LessonStatus.NORMAL,
    visualState = BlockVisualState.CURRENT,
    progressFraction = 0.48f,
    remainingMinutes = 47,
    startsInMinutes = null
)

@Preview(name = "Focus Lime 360dp", widthDp = 360, heightDp = 760)
@Composable
private fun PreviewLessonFocusLime() {
    LessonFocusContent(
        block = sampleFocusBlock(),
        subjectColor = SubjectLime,
        progress = LessonFocusLogic.calculateProgress(585, 675, LessonStatus.NORMAL, 628 * 60),
        cardFriends = emptyList(),
        onExit = {}
    )
}

@Preview(name = "Focus Pink Long Name 1.3x", widthDp = 360, heightDp = 760, fontScale = 1.3f)
@Composable
private fun PreviewLessonFocusPinkLarge() {
    LessonFocusContent(
        block = sampleFocusBlock(courseCode = "GK", subjectName = "Gemeinschaftskunde & Politik"),
        subjectColor = SubjectPink,
        progress = LessonFocusLogic.calculateProgress(585, 675, LessonStatus.NORMAL, 650 * 60),
        cardFriends = emptyList(),
        onExit = {}
    )
}

@Preview(name = "Focus Green 360dp", widthDp = 360, heightDp = 760)
@Composable
private fun PreviewLessonFocusGreen() {
    LessonFocusContent(
        block = sampleFocusBlock(courseCode = "M3", subjectName = "Mathematik"),
        subjectColor = SubjectGreen,
        progress = LessonFocusLogic.calculateProgress(585, 675, LessonStatus.NORMAL, 600 * 60),
        cardFriends = emptyList(),
        onExit = {}
    )
}
