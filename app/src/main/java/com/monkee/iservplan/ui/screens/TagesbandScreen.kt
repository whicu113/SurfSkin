package com.monkee.iservplan.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.Layout
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.monkee.iservplan.data.BlockVisualState
import com.monkee.iservplan.data.DayTimelineLayout
import com.monkee.iservplan.data.FriendOverlap
import com.monkee.iservplan.data.LessonFocusLogic
import com.monkee.iservplan.data.SubjectColorManager
import com.monkee.iservplan.data.TagesbandCopy
import com.monkee.iservplan.data.TagesbandLayout
import com.monkee.iservplan.data.TimelineBlock
import com.monkee.iservplan.data.WeekDayTab
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.UserProfile
import com.monkee.iservplan.model.WednesdayAbConfig
import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.ui.theme.FriendColorPalette
import com.monkee.iservplan.ui.theme.InterFontFamily
import com.monkee.iservplan.ui.theme.SpaceGroteskFontFamily
import com.monkee.iservplan.ui.theme.SubjectPalette
import com.monkee.iservplan.ui.theme.TagesbandDimens
import com.monkee.iservplan.ui.theme.TagesbandTheme
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.ceil

enum class TagesbandTab {
    PLAN,
    MAIL,
    CHANNELS,
    MORE
}

@Composable
fun TagesbandPlanScreen(
    lessons: List<Lesson>,
    courses: List<String>,
    colorAssignments: Map<String, Int>,
    planDate: String,
    wednesdayAbConfig: WednesdayAbConfig,
    holidays: List<HolidayPeriod>,
    isLoading: Boolean,
    isOfflineError: Boolean,
    friendProfiles: List<UserProfile> = emptyList(),
    friendColorMap: Map<String, Int> = emptyMap(),
    allExtractedLessons: List<Lesson> = emptyList(),
    onOpenIserv: () -> Unit,
    onRetryLoad: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenFocusLesson: ((TimelineBlock.LessonBlock, Color, List<FriendOverlap.CardFriendBadge>) -> Unit)? = null,
    nowTimeOverride: LocalTime? = null,
    debugCardFriendsCount: Int? = null,
    initialDayName: String? = null,
    onInitialDayConsumed: () -> Unit = {}
) {
    val colors = TagesbandTheme.colors
    val lifecycleOwner = LocalLifecycleOwner.current

    var nowDate by remember { mutableStateOf(LocalDate.now(ZoneId.systemDefault())) }
    var nowTime by remember { mutableStateOf(LocalTime.now(ZoneId.systemDefault())) }
    var isForeground by remember { mutableStateOf(true) }

    // Pause live clock in background and recalculate immediately on resume (including day changes)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isForeground = true
                    nowDate = LocalDate.now(ZoneId.systemDefault())
                    nowTime = LocalTime.now(ZoneId.systemDefault())
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isForeground = false
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isForeground) {
        while (isForeground) {
            val currentTime = LocalTime.now(ZoneId.systemDefault())
            val msToNextMinute = ((60 - currentTime.second) * 1000L - (currentTime.nano / 1_000_000L))
                .coerceIn(500L, 60_500L)
            delay(msToNextMinute)
            nowDate = LocalDate.now(ZoneId.systemDefault())
            nowTime = LocalTime.now(ZoneId.systemDefault())
        }
    }

    val lessonsByDayName = remember(lessons) {
        lessons.groupBy { it.day.trim() }
    }

    val weekTabs = remember(nowDate, lessonsByDayName, colorAssignments) {
        TagesbandLayout.buildWeekDayTabs(
            today = nowDate,
            lessonsByDayName = lessonsByDayName,
            colorAssignments = colorAssignments
        )
    }

    val defaultDayName = remember(weekTabs) {
        weekTabs.firstOrNull { it.isToday }?.dayName ?: weekTabs.first().dayName
    }
    var selectedDayName by remember { mutableStateOf(defaultDayName) }
    var userPickedDay by remember { mutableStateOf(false) }

    LaunchedEffect(defaultDayName) {
        if (!userPickedDay) {
            selectedDayName = defaultDayName
        }
    }

    LaunchedEffect(initialDayName, weekTabs) {
        // Wait until the day tabs exist; otherwise a cold-start deep link would be dropped.
        if (!initialDayName.isNullOrBlank() && weekTabs.isNotEmpty()) {
            val match = weekTabs.firstOrNull {
                it.dayName.equals(initialDayName, ignoreCase = true) ||
                    it.dayName.startsWith(initialDayName, ignoreCase = true)
            }
            if (match != null) {
                selectedDayName = match.dayName
                userPickedDay = true
            }
        }
    }

    // Keep the requested day until the initial load has settled. On a cold start the main
    // screen briefly switches to the IServ auth route, which disposes this screen once.
    // Consuming the day before that would lose the deep link target.
    LaunchedEffect(initialDayName, isLoading) {
        if (!initialDayName.isNullOrBlank() && !isLoading) {
            onInitialDayConsumed()
        }
    }

    val selectedTab = remember(weekTabs, selectedDayName) {
        weekTabs.firstOrNull { it.dayName == selectedDayName } ?: weekTabs.first()
    }

    val wednesdayDate = remember(planDate, selectedTab) {
        if (planDate.isNotBlank()) PlanParser.resolveWednesdayDateForPlan(planDate) else selectedTab.date
    }

    val dayLessons = remember(
        lessonsByDayName,
        selectedTab,
        wednesdayDate,
        wednesdayAbConfig,
        holidays
    ) {
        val raw = lessonsByDayName[selectedTab.dayName].orEmpty()
        if (selectedTab.dayName.equals("Mittwoch", ignoreCase = true)) {
            PlanParser.applyWednesdayAbFilter(raw, wednesdayDate, wednesdayAbConfig, holidays)
        } else {
            raw
        }
    }

    val isPortrait = LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE
    val effectiveNowTime = nowTimeOverride ?: nowTime
    val timeline = remember(dayLessons, selectedTab.isToday, effectiveNowTime) {
        TagesbandLayout.buildDayTimeline(
            lessons = dayLessons,
            isToday = selectedTab.isToday,
            nowTime = effectiveNowTime
        )
    }

    val multiFriendTimeline = remember(
        timeline,
        dayLessons,
        friendProfiles,
        allExtractedLessons,
        friendColorMap,
        selectedTab,
        wednesdayAbConfig,
        holidays
    ) {
        FriendOverlap.computeMultiFriendTimeline(
            timeline = timeline,
            myDayLessons = dayLessons,
            friends = friendProfiles,
            allExtractedLessons = allExtractedLessons,
            friendColorMap = friendColorMap,
            dayName = selectedTab.dayName,
            date = selectedTab.date,
            myWednesdayAbConfig = wednesdayAbConfig,
            holidays = holidays
        )
    }

    val cardFriendsByBlockId = remember(
        timeline,
        dayLessons,
        friendProfiles,
        allExtractedLessons,
        friendColorMap,
        selectedTab,
        wednesdayAbConfig,
        holidays,
        debugCardFriendsCount
    ) {
        if (debugCardFriendsCount != null) {
            val fixtureNames = listOf(
                "Charlotte", "Lukas", "Maximilian-Alexander", "Anna-Sophie",
                "Kilian", "Katharina-Elisabeth", "Jonas", "Emily",
                "Sebastian", "Viktoria", "Tim", "Franziska"
            )
            val fixtureBadges = (0 until debugCardFriendsCount.coerceAtLeast(0)).map { idx ->
                val name = fixtureNames[idx % fixtureNames.size]
                FriendOverlap.CardFriendBadge(
                    friend = UserProfile(id = "dbg_$idx", name = name, isOwn = false, courses = emptyList()),
                    colorIndex = idx % FriendColorPalette.size,
                    initials = FriendOverlap.formatTwoLetterInitials(name)
                )
            }
            timeline.blocks.filterIsInstance<TimelineBlock.LessonBlock>().associate { blk ->
                blk.id to if (blk.visualState == BlockVisualState.CANCELLED) emptyList() else fixtureBadges
            }
        } else {
            FriendOverlap.computeFriendsOnCourseCards(
                timeline = timeline,
                myDayLessons = dayLessons,
                friends = friendProfiles,
                allExtractedLessons = allExtractedLessons,
                friendColorMap = friendColorMap,
                dayName = selectedTab.dayName,
                date = selectedTab.date,
                myWednesdayAbConfig = wednesdayAbConfig,
                holidays = holidays
            )
        }
    }

    val subtitle = remember(dayLessons, selectedTab.isToday, nowTime) {
        TagesbandLayout.buildDaySubtitle(
            lessons = dayLessons,
            isToday = selectedTab.isToday,
            nowTime = nowTime
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        val screenWidthDp = maxWidth
        val titleFontSize = if (screenWidthDp < 375.dp) 44.sp else 52.sp
        val titleLineHeight = if (screenWidthDp < 375.dp) 46.sp else 52.sp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TagesbandDimens.sidePadding)
                .padding(top = 12.dp, bottom = 28.dp)
        ) {
            // 1. Weekday Bar (5 equal buttons, gap 6dp, height 60dp)
            WeekDayBar(
                tabs = weekTabs,
                selectedDayName = selectedTab.dayName,
                onSelectDay = { day ->
                    userPickedDay = true
                    selectedDayName = day
                }
            )

            Spacer(modifier = Modifier.height(TagesbandDimens.dayBarToTitleGap))

            // 2. Weekday Title (Space Grotesk 700, 52/52, -0.035em, scales down to 44 on narrow phones)
            Text(
                text = selectedTab.dayName,
                style = TextStyle(
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = titleFontSize,
                    lineHeight = titleLineHeight,
                    letterSpacing = (-0.035).sp * titleFontSize.value
                ),
                color = colors.ink,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.semantics { heading() }
            )

            Spacer(modifier = Modifier.height(TagesbandDimens.titleToSubtitleGap))

            // 3. Subtitle (Inter 500 16/20, first sentence Bold + Ink, space for 2 lines)
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colors.ink)) {
                        append(subtitle.boldPrefix)
                    }
                    if (subtitle.rest.isNotEmpty()) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = colors.textSubtitle)) {
                            append(subtitle.rest)
                        }
                    }
                },
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    lineHeight = 20.sp
                ),
                minLines = 1,
                maxLines = 2
            )

            Spacer(modifier = Modifier.height(TagesbandDimens.subtitleToBandGap))

            // 4. Body: Empty / Loading / Offline / Timeline
            when {
                isOfflineError && lessons.isEmpty() -> {
                    TagesbandStateBlock(
                        title = TagesbandCopy.OFFLINE_TITLE,
                        body = TagesbandCopy.OFFLINE_BODY,
                        ctaLabel = TagesbandCopy.OFFLINE_RETRY,
                        onCta = onRetryLoad
                    )
                }
                isLoading && lessons.isEmpty() -> {
                    TagesbandStateBlock(
                        title = TagesbandCopy.LOADING_TITLE,
                        body = TagesbandCopy.LOADING_BODY,
                        ctaLabel = null,
                        onCta = {}
                    )
                }
                lessons.isEmpty() -> {
                    TagesbandStateBlock(
                        title = TagesbandCopy.EMPTY_NO_PLAN_TITLE,
                        body = TagesbandCopy.EMPTY_NO_PLAN_BODY,
                        ctaLabel = TagesbandCopy.EMPTY_NO_PLAN_CTA,
                        onCta = onOpenIserv
                    )
                }
                timeline.blocks.isEmpty() -> {
                    TagesbandStateBlock(
                        title = TagesbandCopy.SUBTITLE_FREE_TODAY,
                        body = "Für ${selectedTab.dayName} stehen keine Stunden im Plan.",
                        ctaLabel = null,
                        onCta = {}
                    )
                }
                else -> {
                    TagesbandTimelineCanvas(
                        timeline = timeline,
                        colorAssignments = colorAssignments,
                        multiFriendTimeline = multiFriendTimeline,
                        isToday = selectedTab.isToday,
                        nowMinutes = effectiveNowTime.hour * 60 + effectiveNowTime.minute,
                        cardFriendsByBlockId = cardFriendsByBlockId,
                        onBlockClick = { block, color, friends ->
                            if (LessonFocusLogic.isEligibleForFocus(block, isPortrait)) {
                                onOpenFocusLesson?.invoke(block, color, friends)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekDayBar(
    tabs: List<WeekDayTab>,
    selectedDayName: String,
    onSelectDay: (String) -> Unit
) {
    val colors = TagesbandTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TagesbandDimens.dayBarGap)
    ) {
        tabs.forEach { tab ->
            val isSelected = tab.dayName == selectedDayName
            val bg = if (tab.isToday) colors.ink else colors.dayInactive
            val fg = if (tab.isToday) colors.background else colors.ink
            val secondaryFg = if (tab.isToday) colors.background.copy(alpha = 0.78f) else colors.textSecondary
            val borderMod = if (isSelected && !tab.isToday) {
                Modifier.border(2.dp, colors.ink, RoundedCornerShape(TagesbandDimens.dayButtonRadius))
            } else {
                Modifier
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = TagesbandDimens.dayButtonHeight)
                    .clip(RoundedCornerShape(TagesbandDimens.dayButtonRadius))
                    .background(bg)
                    .then(borderMod)
                    .clickable { onSelectDay(tab.dayName) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = tab.shortLabel,
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        lineHeight = 14.sp
                    ),
                    color = secondaryFg
                )
                Text(
                    text = tab.dayOfMonth.toString(),
                    style = TextStyle(
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        lineHeight = 22.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = fg
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(TagesbandDimens.dayColorBarHeight)
                ) {
                    tab.colorIndices.forEach { idx ->
                        Box(
                            modifier = Modifier
                                .size(
                                    width = TagesbandDimens.dayColorBarWidth,
                                    height = TagesbandDimens.dayColorBarHeight
                                )
                                .clip(RoundedCornerShape(TagesbandDimens.dayColorBarRadius))
                                .background(SubjectPalette[idx])
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TagesbandTimelineCanvas(
    timeline: DayTimelineLayout,
    colorAssignments: Map<String, Int>,
    multiFriendTimeline: FriendOverlap.MultiFriendTimelineResult,
    isToday: Boolean,
    nowMinutes: Int,
    modifier: Modifier = Modifier,
    cardFriendsByBlockId: Map<String, List<FriendOverlap.CardFriendBadge>> = emptyMap(),
    onBlockClick: ((TimelineBlock.LessonBlock, Color, List<FriendOverlap.CardFriendBadge>) -> Unit)? = null
) {
    val colors = TagesbandTheme.colors
    val friendAvatars = multiFriendTimeline.displayedFriends

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val totalWidth = maxWidth
        val blocksLeft = TagesbandDimens.blocksStartX
        val blocksAreaWidth = (totalWidth - blocksLeft).coerceAtLeast(120.dp)

        // Collision-free vertical Layout: honors 1.25 dp/min nominal positions while
        // automatically pushing subsequent blocks/ticks down if a block grows (e.g. 45-min card or large font).
        Layout(
            content = {
                // 0: Rail
                Box(
                    modifier = Modifier
                        .width(TagesbandDimens.railWidth)
                        .background(colors.rail)
                )

                // 1..N: Time axis ticks
                timeline.ticks.forEach { tick ->
                    Text(
                        text = tick.timeText,
                        style = TextStyle(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(TagesbandDimens.timeAxisWidth)
                    )
                }

                // Blocks
                timeline.blocks.forEach { block ->
                    when (block) {
                        is TimelineBlock.LessonBlock -> {
                            val colWidth = if (block.laneCount > 1) {
                                (blocksAreaWidth - 6.dp * (block.laneCount - 1)) / block.laneCount
                            } else {
                                blocksAreaWidth
                            }
                            val isCurrent = block.visualState == BlockVisualState.CURRENT
                            val extra = if (isCurrent) TagesbandDimens.currentBlockExtraWidthPerSide else 0.dp
                            val cardColor = SubjectColorManager.getSubjectColor(block.courseCode, colorAssignments)
                            val cardFriends = cardFriendsByBlockId[block.id].orEmpty()
                            LessonBlockCard(
                                block = block,
                                subjectColor = cardColor,
                                cardFriends = cardFriends,
                                onClick = if (isCurrent && onBlockClick != null) {
                                    { onBlockClick(block, cardColor, cardFriends) }
                                } else null,
                                modifier = Modifier
                                    .width(colWidth + extra * 2)
                                    .heightIn(min = block.heightDp.dp)
                            )
                        }
                        is TimelineBlock.PauseBlock -> {
                            PauseBlockCard(
                                block = block,
                                modifier = Modifier
                                    .width(blocksAreaWidth)
                                    .heightIn(min = block.heightDp.dp)
                            )
                        }
                    }
                }

                // Friend avatar rows for each non-final tick
                val nonFinalTickCount = (timeline.ticks.size - 1).coerceAtLeast(0)
                for (tIdx in 0 until nonFinalTickCount) {
                    val tick = timeline.ticks[tIdx]
                    if (friendAvatars.isNotEmpty()) {
                        LeftRailAvatarCluster(
                            tickMinutes = tick.minutes,
                            friends = friendAvatars,
                            overflowCount = if (tIdx == 0) multiFriendTimeline.overflowCount else 0,
                            colorAssignments = colorAssignments
                        )
                    } else {
                        Spacer(modifier = Modifier.size(0.dp))
                    }
                }

                // Optional Now-Marker (Pill + Line)
                val nowY = timeline.nowMarkerYDp
                val nowText = timeline.nowTimeText
                if (nowY != null && nowText != null) {
                    Box(
                        modifier = Modifier
                            .size(width = TagesbandDimens.nowPillWidth, height = TagesbandDimens.nowPillHeight)
                            .clip(CircleShape)
                            .background(colors.ink),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = nowText,
                            style = TextStyle(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.background
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(TagesbandDimens.blocksStartX - TagesbandDimens.nowPillWidth)
                            .height(TagesbandDimens.nowLineThickness)
                            .background(colors.ink)
                    )
                }
            }
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            var idx = 0
            val railMeasurable = measurables[idx++]
            val tickMeasurables = timeline.ticks.map { measurables[idx++] }
            val blockMeasurables = timeline.blocks.map { measurables[idx++] }
            val nonFinalTickCount = (timeline.ticks.size - 1).coerceAtLeast(0)
            val avatarClusterMeasurables = (0 until nonFinalTickCount).map { measurables[idx++] }
            val hasNow = timeline.nowMarkerYDp != null && timeline.nowTimeText != null
            val nowPillMeasurable = if (hasNow) measurables[idx++] else null
            val nowLineMeasurable = if (hasNow) measurables[idx++] else null

            val tickPlaceables = tickMeasurables.map { it.measure(loose) }
            val blockPlaceables = blockMeasurables.map { it.measure(loose) }
            val avatarClusterPlaceables = avatarClusterMeasurables.map { it.measure(loose) }
            val nowPillPlaceable = nowPillMeasurable?.measure(loose)
            val nowLinePlaceable = nowLineMeasurable?.measure(loose)

            // Compute collision-free Y positions for blocks, tracking cumulative shift
            val blockY = IntArray(timeline.blocks.size)
            var extraShiftPx = 0
            var bIdx = 0
            while (bIdx < timeline.blocks.size) {
                val b = timeline.blocks[bIdx]
                val nominalY = b.topDp.dp.roundToPx() + extraShiftPx
                if (b is TimelineBlock.LessonBlock && b.laneCount > 1) {
                    val clusterStart = bIdx
                    val clusterCount = b.laneCount.coerceAtMost(timeline.blocks.size - clusterStart)
                    var maxBottom = nominalY
                    for (k in 0 until clusterCount) {
                        val kb = timeline.blocks[clusterStart + k]
                        val ky = kb.topDp.dp.roundToPx() + extraShiftPx
                        blockY[clusterStart + k] = ky
                        val p = blockPlaceables[clusterStart + k]
                        val nomBottom = (kb.topDp + kb.heightDp).dp.roundToPx() + extraShiftPx
                        maxBottom = maxOf(maxBottom, ky + p.height, nomBottom)
                    }
                    val lastNominalBottom = (0 until clusterCount).maxOf { k ->
                        val kb = timeline.blocks[clusterStart + k]
                        (kb.topDp + kb.heightDp).dp.roundToPx() + extraShiftPx
                    }
                    if (maxBottom > lastNominalBottom) {
                        extraShiftPx += (maxBottom - lastNominalBottom)
                    }
                    bIdx += clusterCount
                } else {
                    blockY[bIdx] = nominalY
                    val p = blockPlaceables[bIdx]
                    val nomBottom = (b.topDp + b.heightDp).dp.roundToPx() + extraShiftPx
                    val actualBottom = nominalY + p.height
                    if (actualBottom > nomBottom) {
                        extraShiftPx += (actualBottom - nomBottom)
                    }
                    bIdx++
                }
            }

            // Build piecewise-linear time->Y mapping from actual placed blocks
            val densityVal = density
            val placedTopDp = timeline.blocks.indices.map { blockY[it].toFloat() / densityVal }
            val placedHeightDp = timeline.blocks.indices.map { idxB ->
                maxOf(blockPlaceables[idxB].height.toFloat() / densityVal, timeline.blocks[idxB].heightDp)
            }
            val ySegments = TagesbandLayout.buildTimeToYSegments(
                blocks = timeline.blocks,
                placedTopDp = placedTopDp,
                placedHeightDp = placedHeightDp
            )

            val blocksBottomPx = if (blockPlaceables.isEmpty()) 0
            else timeline.blocks.indices.maxOf { blockY[it] + blockPlaceables[it].height }
            val totalHeightPx = maxOf(
                timeline.totalHeightDp.dp.roundToPx() + extraShiftPx,
                blocksBottomPx
            )

            val railPlaceable = railMeasurable.measure(
                loose.copy(minHeight = totalHeightPx, maxHeight = totalHeightPx)
            )

            val blocksLeftPx = blocksLeft.roundToPx()
            val railXPx = TagesbandDimens.railX.roundToPx()
            val totalWidthPx = totalWidth.roundToPx()
            val avatarGapPx = 3.dp.roundToPx()

            layout(totalWidthPx, totalHeightPx + 16.dp.roundToPx()) {
                railPlaceable.placeRelative(railXPx, 0)

                // Place ticks aligned to their matching block top (or end-of-day bottom) + friend avatars directly under non-final ticks
                tickPlaceables.forEachIndexed { tIdx, tp ->
                    val tick = timeline.ticks[tIdx]
                    val isLast = tIdx == timeline.ticks.lastIndex
                    val y = if (isLast) {
                        (totalHeightPx - tp.height).coerceAtLeast(0)
                    } else {
                        val matchIdx = timeline.blocks.indexOfFirst { it.startMinutes == tick.minutes }
                        if (matchIdx >= 0) blockY[matchIdx] else tick.yDp.dp.roundToPx()
                    }
                    tp.placeRelative(0, y)

                    if (!isLast && tIdx < avatarClusterPlaceables.size && friendAvatars.isNotEmpty()) {
                        avatarClusterPlaceables[tIdx].placeRelative(0, y + tp.height + avatarGapPx)
                    }
                }

                // Place blocks
                timeline.blocks.forEachIndexed { idxB, b ->
                    val p = blockPlaceables[idxB]
                    val x = when (b) {
                        is TimelineBlock.LessonBlock -> {
                            val colWidthPx = if (b.laneCount > 1) {
                                ((blocksAreaWidth - 6.dp * (b.laneCount - 1)) / b.laneCount).roundToPx()
                            } else {
                                blocksAreaWidth.roundToPx()
                            }
                            val extraPx = if (b.visualState == BlockVisualState.CURRENT) {
                                TagesbandDimens.currentBlockExtraWidthPerSide.roundToPx()
                            } else 0
                            blocksLeftPx + (colWidthPx + 6.dp.roundToPx()) * b.laneIndex - extraPx
                        }
                        is TimelineBlock.PauseBlock -> blocksLeftPx
                    }
                    p.placeRelative(x, blockY[idxB])
                }

                // Place Now-Marker via time->Y mapping
                if (isToday && ySegments.isNotEmpty() && nowPillPlaceable != null && nowLinePlaceable != null) {
                    val rawNowY = timeline.nowMarkerYDp
                    if (rawNowY != null) {
                        val nowYPx = TagesbandLayout.mapMinuteToYDp(nowMinutes, ySegments)
                            .dp.roundToPx()
                            .coerceIn(0, totalHeightPx)
                        nowPillPlaceable.placeRelative(
                            0,
                            (nowYPx - nowPillPlaceable.height / 2).coerceAtLeast(0)
                        )
                        nowLinePlaceable.placeRelative(
                            TagesbandDimens.nowPillWidth.roundToPx(),
                            nowYPx - nowLinePlaceable.height / 2
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LeftRailAvatarCluster(
    tickMinutes: Int,
    friends: List<FriendOverlap.FriendAvatarTimeline>,
    overflowCount: Int,
    colorAssignments: Map<String, Int>
) {
    val colors = TagesbandTheme.colors
    val avatarSize = TagesbandDimens.avatarSize
    val step = avatarSize - TagesbandDimens.avatarOverlap

    Column(
        modifier = Modifier.width(TagesbandDimens.timeAxisWidth + 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .height(avatarSize)
                .fillMaxWidth()
        ) {
            friends.forEachIndexed { idx, friendTimeline ->
                val entry = friendTimeline.tickStates.firstOrNull { it.tickMinutes == tickMinutes }
                val isBusy = entry?.state == FriendOverlap.FriendTickState.HAS_LESSON
                val bg = if (isBusy) {
                    FriendColorPalette[friendTimeline.colorIndex % FriendColorPalette.size]
                } else {
                    colors.avatarFreeBg
                }
                val fg = if (isBusy) {
                    SubjectColorManager.contrastTextColor(bg)
                } else {
                    colors.avatarFreeFg
                }
                val ringModifier = if (entry?.sameCourse == true && !entry.blockCourseCode.isNullOrBlank()) {
                    val ringColor = SubjectColorManager.getSubjectColor(entry.blockCourseCode, colorAssignments)
                    Modifier.border(TagesbandDimens.avatarRingWidth, ringColor, CircleShape)
                } else {
                    Modifier.border(1.dp, colors.background, CircleShape)
                }
                val stateSpeech = if (isBusy) {
                    if (entry?.sameCourse == true) "im gleichen Kurs" else "hat Unterricht"
                } else {
                    "hat frei"
                }

                Box(
                    modifier = Modifier
                        .offset(x = step * idx)
                        .size(avatarSize)
                        .clip(CircleShape)
                        .background(bg)
                        .then(ringModifier)
                        .semantics {
                            contentDescription = "${friendTimeline.friend.name} $stateSpeech"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = friendTimeline.initials,
                        style = TextStyle(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 9.sp,
                            lineHeight = 10.sp
                        ),
                        color = fg,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        if (overflowCount > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.dayInactive)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "+$overflowCount",
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        lineHeight = 11.sp
                    ),
                    color = colors.ink,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun CardFriendAvatarGrid(
    friends: List<FriendOverlap.CardFriendBadge>,
    cardFillColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    if (friends.isEmpty()) return
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val layout = remember(friends, maxWidth, fontScale) {
            FriendOverlap.layoutCardFriendBadges(
                badges = friends,
                availableWidthDp = maxWidth.value,
                fontScale = fontScale
            )
        }
        val avatarSize = (22f * fontScale.coerceIn(0.85f, 1.25f)).dp
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            layout.rows.forEachIndexed { rowIdx, rowBadges ->
                val isLastRow = rowIdx == layout.rows.lastIndex
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowBadges.forEach { badge ->
                        val bg = FriendColorPalette[badge.colorIndex % FriendColorPalette.size]
                        val fg = SubjectColorManager.contrastTextColor(bg)
                        Box(
                            modifier = Modifier
                                .size(avatarSize)
                                .clip(CircleShape)
                                .background(bg)
                                .border(1.dp, cardFillColor, CircleShape)
                                .semantics {
                                    contentDescription = "${badge.friend.name} im gleichen Kurs"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = badge.initials,
                                style = TextStyle(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp
                                ),
                                color = fg,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    if (isLastRow && layout.overflowCount > 0) {
                        Box(
                            modifier = Modifier
                                .height(avatarSize)
                                .clip(CircleShape)
                                .background(textColor.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+${layout.overflowCount}",
                                style = TextStyle(
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    lineHeight = 11.sp
                                ),
                                color = textColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LessonBlockCard(
    block: TimelineBlock.LessonBlock,
    subjectColor: Color,
    modifier: Modifier = Modifier,
    cardFriends: List<FriendOverlap.CardFriendBadge> = emptyList(),
    onClick: (() -> Unit)? = null
) {
    val colors = TagesbandTheme.colors
    val cornerRadius = if (block.visualState == BlockVisualState.CURRENT) {
        TagesbandDimens.currentBlockRadius
    } else {
        TagesbandDimens.blockRadius
    }

    val statusDescription = when (block.visualState) {
        BlockVisualState.CANCELLED -> "entfällt"
        BlockVisualState.CURRENT -> "läuft gerade, noch ${block.remainingMinutes} Minuten"
        BlockVisualState.PAST -> "vorbei"
        BlockVisualState.UPCOMING -> "kommt noch"
        BlockVisualState.PAUSE -> ""
    }
    val roomSpeech = if (block.room.isNotBlank()) ", Raum ${block.room}" else ""
    val a11yText = "${block.subjectFullName} ${block.courseCode}, ${block.startTimeText} bis ${block.endTimeText}$roomSpeech, $statusDescription"

    if (block.visualState == BlockVisualState.CANCELLED) {
        val stripeBg = colors.cancelStripeBg
        val stripeFg = colors.cancelStripeFg
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(cornerRadius))
                .background(stripeBg)
                .drawBehind {
                    // 135-degree diagonal hatching (6dp bg / 2dp stripe)
                    val stepPx = 8.dp.toPx()
                    val strokePx = 2.dp.toPx()
                    val w = size.width
                    val h = size.height
                    val count = ceil(((w + h) / stepPx).toDouble()).toInt()
                    clipRect {
                        for (k in -count..count) {
                            val startX = k * stepPx
                            drawLine(
                                color = stripeFg,
                                start = Offset(startX, h),
                                end = Offset(startX + h, 0f),
                                strokeWidth = strokePx
                            )
                        }
                    }
                }
                .padding(
                    horizontal = TagesbandDimens.blockPaddingHorizontal,
                    vertical = TagesbandDimens.blockPaddingVertical
                )
                .semantics { contentDescription = a11yText }
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = block.courseCode,
                        style = TextStyle(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 40.sp,
                            lineHeight = 40.sp,
                            letterSpacing = (-1.2).sp,
                            textDecoration = TextDecoration.LineThrough
                        ),
                        color = colors.cancelText,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.ink)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = TagesbandCopy.CHIP_CANCELLED,
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                letterSpacing = 0.72.sp
                            ),
                            color = colors.background
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = block.subjectFullName,
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            lineHeight = 18.sp
                        ),
                        color = colors.cancelText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${block.startTimeText}–${block.endTimeText}",
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = colors.cancelText,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        return
    }

    val fillColor = if (block.visualState == BlockVisualState.PAST) {
        SubjectColorManager.getPastSubjectColor(subjectColor, colors.isDark)
    } else {
        subjectColor
    }
    val textColor = SubjectColorManager.contrastTextColor(fillColor)
    val shadowMod = if (block.visualState == BlockVisualState.CURRENT) {
        Modifier.shadow(
            elevation = 16.dp,
            shape = RoundedCornerShape(cornerRadius),
            ambientColor = subjectColor.copy(alpha = 0.35f),
            spotColor = subjectColor.copy(alpha = 0.35f)
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(shadowMod)
            .clip(RoundedCornerShape(cornerRadius))
            .background(fillColor)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(
                horizontal = TagesbandDimens.blockPaddingHorizontal,
                vertical = TagesbandDimens.blockPaddingVertical
            )
            .semantics { contentDescription = a11yText }
    ) {
        if (block.visualState == BlockVisualState.CURRENT) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = block.courseCode,
                            style = TextStyle(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 40.sp,
                                lineHeight = 40.sp,
                                letterSpacing = (-1.2).sp
                            ),
                            color = textColor,
                            maxLines = 1
                        )
                        if (cardFriends.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            CardFriendAvatarGrid(
                                friends = cardFriends,
                                cardFillColor = fillColor,
                                textColor = textColor
                            )
                        }
                    }
                    // Countdown: "noch 23 Min" or "noch 1 Std. 05"
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "noch ",
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                lineHeight = 16.sp
                            ),
                            color = textColor.copy(alpha = 0.85f),
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        if (block.remainingMinutes >= 60) {
                            Text(
                                text = TagesbandLayout.formatDurationCompact(block.remainingMinutes),
                                style = TextStyle(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 26.sp,
                                    lineHeight = 30.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = textColor
                            )
                        } else {
                            Text(
                                text = block.remainingMinutes.toString(),
                                style = TextStyle(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 40.sp,
                                    lineHeight = 40.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = textColor
                            )
                            Text(
                                text = " Min",
                                style = TextStyle(
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    lineHeight = 16.sp
                                ),
                                color = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }
                }

                    val midLine = if (block.room.isNotBlank()) {
                        "${block.subjectFullName} · ${TagesbandCopy.LABEL_ROOM} ${block.room}"
                    } else {
                        block.subjectFullName
                    }
                    Text(
                        text = midLine,
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            lineHeight = 18.sp
                        ),
                        color = textColor
                    )

                // Progress Bar (6dp track Ink 22%, fill Ink, white knob with 3dp Ink border)
                val barInk = textColor
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(TagesbandDimens.progressKnobDiameter)
                ) {
                    val trackH = TagesbandDimens.progressTrackHeight.toPx()
                    val centerY = size.height / 2f
                    val topY = centerY - trackH / 2f
                    drawRoundRect(
                        color = barInk.copy(alpha = 0.22f),
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                    val fillW = (size.width * block.progressFraction).coerceIn(0f, size.width)
                    if (fillW > 0f) {
                        drawRoundRect(
                            color = barInk,
                            topLeft = Offset(0f, topY),
                            size = Size(fillW, trackH),
                            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                        )
                    }
                    val knobR = TagesbandDimens.progressKnobDiameter.toPx() / 2f
                    val knobX = fillW.coerceIn(knobR, (size.width - knobR).coerceAtLeast(knobR))
                    drawCircle(
                        color = Color.White,
                        radius = knobR,
                        center = Offset(knobX, centerY)
                    )
                    drawCircle(
                        color = barInk,
                        radius = knobR,
                        center = Offset(knobX, centerY),
                        style = Stroke(width = TagesbandDimens.progressKnobBorder.toPx())
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = block.startTimeText,
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = textColor.copy(alpha = 0.9f)
                    )
                    Text(
                        text = block.endTimeText,
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = textColor.copy(alpha = 0.9f)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = block.courseCode,
                            style = TextStyle(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 40.sp,
                                lineHeight = 40.sp,
                                letterSpacing = (-1.2).sp
                            ),
                            color = textColor,
                            maxLines = 1
                        )
                        if (cardFriends.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            CardFriendAvatarGrid(
                                friends = cardFriends,
                                cardFillColor = fillColor,
                                textColor = textColor
                            )
                        }
                        val statusBadge = when (block.status) {
                            LessonStatus.ROOM_CHANGE -> TagesbandCopy.CHIP_ROOM_CHANGED
                            LessonStatus.SUBSTITUTION -> TagesbandCopy.CHIP_SUBSTITUTION
                            LessonStatus.EVA -> TagesbandCopy.CHIP_EVA
                            LessonStatus.SHIFTED -> TagesbandCopy.CHIP_SHIFTED
                            else -> null
                        }
                        if (statusBadge != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.ink)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = statusBadge,
                                    style = TextStyle(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        lineHeight = 14.sp
                                    ),
                                    color = colors.background
                                )
                            }
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        if (block.startsInMinutes != null) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.ink)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = TagesbandLayout.formatStartsIn(block.startsInMinutes),
                                    style = TextStyle(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        lineHeight = 14.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = colors.background
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                        if (block.room.isNotBlank()) {
                            Text(
                                text = TagesbandCopy.LABEL_ROOM,
                                style = TextStyle(
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    lineHeight = 14.sp
                                ),
                                color = textColor.copy(alpha = 0.78f),
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = block.room,
                                style = TextStyle(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp,
                                    lineHeight = 24.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = textColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = block.subjectFullName,
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            lineHeight = 18.sp
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${block.startTimeText}–${block.endTimeText}",
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = textColor,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (block.visualState == BlockVisualState.PAST) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = textColor,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PauseBlockCard(
    block: TimelineBlock.PauseBlock,
    modifier: Modifier = Modifier
) {
    val colors = TagesbandTheme.colors
    val pauseBorder = colors.pauseBorder
    val radius = TagesbandDimens.blockRadius
    val a11yText = "${block.title}, ${block.durationMinutes} Minuten, ${block.startTimeText} bis ${block.endTimeText}"

    Box(
        modifier = modifier
            .drawBehind {
                val strokePx = 2.dp.toPx()
                val rPx = radius.toPx()
                drawRoundRect(
                    color = pauseBorder,
                    style = Stroke(
                        width = strokePx,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                    ),
                    cornerRadius = CornerRadius(rPx, rPx)
                )
            }
            .padding(
                horizontal = TagesbandDimens.blockPaddingHorizontal,
                vertical = TagesbandDimens.blockPaddingVertical
            )
            .semantics { contentDescription = a11yText }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = block.title,
                    style = TextStyle(
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        lineHeight = 24.sp
                    ),
                    color = colors.ink
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${block.durationMinutes} Min · ${block.startTimeText}–${block.endTimeText}",
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun TagesbandStateBlock(
    title: String,
    body: String,
    ctaLabel: String?,
    onCta: () -> Unit
) {
    val colors = TagesbandTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(TagesbandDimens.blockRadius),
        color = colors.dayInactive,
        border = BorderStroke(1.dp, colors.tabBarBorder)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    lineHeight = 26.sp
                ),
                color = colors.ink
            )
            Text(
                text = body,
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                ),
                color = colors.textSecondary
            )
            if (ctaLabel != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onCta,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.ink,
                        contentColor = colors.background
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = ctaLabel,
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun TagesbandBottomTabBar(
    activeTab: TagesbandTab,
    onSelectTab: (TagesbandTab) -> Unit,
    modifier: Modifier = Modifier,
    badgeCounts: Map<TagesbandTab, Int> = emptyMap()
) {
    val colors = TagesbandTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.tabBar)
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.tabBarBorder)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(TagesbandDimens.tabBarHeight),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TagesbandTab.entries.forEach { tab ->
                val isSelected = tab == activeTab
                val label = when (tab) {
                    TagesbandTab.PLAN -> TagesbandCopy.TAB_PLAN
                    TagesbandTab.MAIL -> TagesbandCopy.TAB_MAIL
                    TagesbandTab.CHANNELS -> TagesbandCopy.TAB_CHANNELS
                    TagesbandTab.MORE -> TagesbandCopy.TAB_MORE
                }
                val tint = if (isSelected) colors.ink else colors.textSecondary

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelectTab(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .size(
                                    width = TagesbandDimens.tabIndicatorWidth,
                                    height = TagesbandDimens.tabIndicatorHeight
                                )
                                .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(colors.activeTabAccent)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            TabLineIcon(tab = tab, color = tint)
                            val badge = badgeCounts[tab] ?: 0
                            if (badge > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 7.dp, y = (-5).dp)
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.activeTabAccent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (badge > 9) "9+" else badge.toString(),
                                        style = TextStyle(
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            lineHeight = 11.sp
                                        ),
                                        color = colors.tabBar,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = label,
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp,
                                lineHeight = 14.sp
                            ),
                            color = tint,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabLineIcon(
    tab: TagesbandTab,
    color: Color
) {
    Canvas(modifier = Modifier.size(TagesbandDimens.tabIconSize)) {
        val stroke = Stroke(
            width = 1.9.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val w = size.width
        val h = size.height
        when (tab) {
            TagesbandTab.PLAN -> {
                // Two stacked horizontal timetable blocks
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.14f, h * 0.18f),
                    size = Size(w * 0.48f, h * 0.24f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    style = stroke
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.14f, h * 0.56f),
                    size = Size(w * 0.72f, h * 0.26f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    style = stroke
                )
            }
            TagesbandTab.MAIL -> {
                // Envelope outline
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.12f, h * 0.24f),
                    size = Size(w * 0.76f, h * 0.52f),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                    style = stroke
                )
                drawLine(
                    color = color,
                    start = Offset(w * 0.14f, h * 0.28f),
                    end = Offset(w * 0.50f, h * 0.56f),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = color,
                    start = Offset(w * 0.86f, h * 0.28f),
                    end = Offset(w * 0.50f, h * 0.56f),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round
                )
            }
            TagesbandTab.CHANNELS -> {
                // Speech bubble outline
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.14f, h * 0.18f),
                    size = Size(w * 0.72f, h * 0.50f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    style = stroke
                )
                drawLine(
                    color = color,
                    start = Offset(w * 0.32f, h * 0.68f),
                    end = Offset(w * 0.26f, h * 0.84f),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = color,
                    start = Offset(w * 0.26f, h * 0.84f),
                    end = Offset(w * 0.46f, h * 0.68f),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round
                )
            }
            TagesbandTab.MORE -> {
                val r = 1.6.dp.toPx()
                val cy = h * 0.5f
                drawCircle(color = color, radius = r, center = Offset(w * 0.25f, cy))
                drawCircle(color = color, radius = r, center = Offset(w * 0.50f, cy))
                drawCircle(color = color, radius = r, center = Offset(w * 0.75f, cy))
            }
        }
    }
}
