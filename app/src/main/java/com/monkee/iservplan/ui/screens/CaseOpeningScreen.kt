package com.monkee.iservplan.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.cases.CaseSoundEvents
import com.monkee.iservplan.cases.ItemCatalog
import com.monkee.iservplan.cases.ItemDef
import com.monkee.iservplan.cases.ItemInstance
import com.monkee.iservplan.cases.NoOpCaseSoundEvents
import com.monkee.iservplan.cases.Rarity
import com.monkee.iservplan.cases.RouletteEngine
import com.monkee.iservplan.ui.components.AppStatusPill
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSizes
import com.monkee.iservplan.ui.theme.AppSpacing
import com.monkee.iservplan.ui.theme.DarkBackground
import com.monkee.iservplan.ui.theme.DarkBorder
import com.monkee.iservplan.ui.theme.DarkSurface
import com.monkee.iservplan.ui.theme.DarkSurfaceElevated
import com.monkee.iservplan.ui.theme.DarkTextPrimary
import com.monkee.iservplan.ui.theme.DarkTextSecondary
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.security.SecureRandom
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class OpeningPhase {
    CHEST_INTRO,
    ROULETTE,
    REVEAL
}

private data class RevealParticle(
    val angleRad: Float,
    val speedFactor: Float,
    val radiusDp: Float,
    val alphaFactor: Float
)

private val ROULETTE_DECEL_EASING = CubicBezierEasing(0.08f, 0.90f, 0.18f, 1.0f)

/**
 * Full-screen Compose overlay presenting a pre-determined Case Opening reward:
 * 1) Chest anticipation & lid opening
 * 2) 60 FPS horizontal roulette with synchronized tick hooks and smooth deceleration
 * 3) Rarity-specific reveal & user acknowledgement
 */
@Composable
fun CaseOpeningScreen(
    awardedInstance: ItemInstance,
    awardedItem: ItemDef,
    reducedMotion: Boolean,
    soundEvents: CaseSoundEvents = NoOpCaseSoundEvents,
    onAcknowledge: () -> Unit
) {
    val plan = remember(awardedInstance.instanceId) {
        RouletteEngine.buildStrip(
            winner = awardedItem,
            random = SecureRandom()
        )
    }

    var phase by remember(awardedInstance.instanceId) {
        mutableStateOf(if (reducedMotion) OpeningPhase.REVEAL else OpeningPhase.CHEST_INTRO)
    }
    var skipped by remember(awardedInstance.instanceId) { mutableStateOf(false) }

    val density = LocalDensity.current
    val cardWidthDp = 112.dp
    val cardSpacingDp = 8.dp
    val cardWidthPx = with(density) { cardWidthDp.toPx() }
    val cardSpacingPx = with(density) { cardSpacingDp.toPx() }
    val pitchPx = cardWidthPx + cardSpacingPx

    val startScrollPx = remember(cardWidthPx, cardSpacingPx) {
        RouletteEngine.startScrollPx(cardWidthPx, cardSpacingPx)
    }
    val targetScrollPx = remember(plan, cardWidthPx, cardSpacingPx) {
        RouletteEngine.targetScrollPx(plan, cardWidthPx, cardSpacingPx)
    }

    val chestShake = remember(awardedInstance.instanceId) { Animatable(0f) }
    val chestLidOpen = remember(awardedInstance.instanceId) { Animatable(0f) }
    val scrollPx = remember(awardedInstance.instanceId) { Animatable(startScrollPx) }
    val revealProgress = remember(awardedInstance.instanceId) { Animatable(0f) }

    val skipToReveal = {
        if (phase != OpeningPhase.REVEAL) {
            soundEvents.stopAll()
            soundEvents.onButtonClick()
            skipped = true
            phase = OpeningPhase.REVEAL
        }
    }

    BackHandler {
        if (phase == OpeningPhase.REVEAL) {
            soundEvents.onButtonClick()
            onAcknowledge()
        } else {
            skipToReveal()
        }
    }

    // Orchestrate phases cleanly; cancelled automatically if skipped or disposed
    LaunchedEffect(awardedInstance.instanceId, reducedMotion, skipped) {
        if (skipped || reducedMotion) {
            phase = OpeningPhase.REVEAL
            revealProgress.snapTo(if (reducedMotion) 1f else 0f)
            soundEvents.onReveal(awardedItem.rarity)
            if (!reducedMotion) {
                revealProgress.animateTo(1f, tween(durationMillis = 550))
            }
            return@LaunchedEffect
        }

        // Phase 1: Chest anticipation + open
        phase = OpeningPhase.CHEST_INTRO
        soundEvents.onChestMechanical()
        repeat(3) { step ->
            val amp = 3.5f + step * 1.5f
            chestShake.animateTo(amp, tween(75))
            chestShake.animateTo(-amp, tween(75))
        }
        chestShake.animateTo(0f, tween(60))
        soundEvents.onChestOpen()
        chestLidOpen.animateTo(1f, tween(durationMillis = 360, easing = CubicBezierEasing(0.2f, 0.9f, 0.2f, 1.0f)))
        delay(140L)

        // Phase 2: Horizontal roulette
        phase = OpeningPhase.ROULETTE
        soundEvents.onRouletteStart()
        val durationMs = RouletteEngine.spinDurationMs(awardedItem.rarity)
        val totalDistance = (targetScrollPx - startScrollPx).coerceAtLeast(1f)
        var lastTickSlot = RouletteEngine.slotIndexAtScroll(startScrollPx, cardWidthPx, cardSpacingPx)

        coroutineScope {
            val tickJob = launch {
                snapshotFlow { scrollPx.value }.collectLatest { current ->
                    val slot = RouletteEngine.slotIndexAtScroll(current, cardWidthPx, cardSpacingPx)
                    if (slot > lastTickSlot) {
                        lastTickSlot = slot
                        val remainingFrac = ((targetScrollPx - current) / totalDistance).coerceIn(0f, 1f)
                        soundEvents.onTick(remainingFrac)
                    }
                }
            }
            scrollPx.animateTo(
                targetValue = targetScrollPx,
                animationSpec = tween(durationMillis = durationMs, easing = ROULETTE_DECEL_EASING)
            )
            tickJob.cancel()
        }
        soundEvents.onStop()
        delay(240L)

        // Phase 3: Rarity reveal
        phase = OpeningPhase.REVEAL
        soundEvents.onReveal(awardedItem.rarity)
        val revealMs = when (awardedItem.rarity) {
            Rarity.SPECIAL -> 1100
            Rarity.COVERT, Rarity.CLASSIFIED -> 850
            else -> 550
        }
        revealProgress.animateTo(1f, tween(durationMillis = revealMs))
    }

    val rarityAccent = rarityAccentColor(awardedItem.rarity)
    val collectionName = remember(awardedItem.collectionId) {
        ItemCatalog.COLLECTIONS.firstOrNull { it.id == awardedItem.collectionId }?.displayName
            ?: awardedItem.collectionId
    }

    // Pre-allocate bounded particles once per reveal instance (zero per-frame allocation)
    val particleCount = remember(awardedItem.rarity, reducedMotion) {
        if (reducedMotion) 0
        else when (awardedItem.rarity) {
            Rarity.SPECIAL -> 24
            Rarity.COVERT -> 16
            Rarity.CLASSIFIED -> 10
            Rarity.RESTRICTED -> 6
            else -> 0
        }
    }
    val particles = remember(awardedInstance.instanceId, particleCount) {
        List(particleCount) { idx ->
            val angle = ((idx.toFloat() / particleCount.coerceAtLeast(1)) * 2f * PI).toFloat()
            RevealParticle(
                angleRad = angle,
                speedFactor = 0.7f + (idx % 4) * 0.16f,
                radiusDp = 2.5f + (idx % 3) * 1.4f,
                alphaFactor = 0.65f + (idx % 2) * 0.35f
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = DarkBackground
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            if (phase == OpeningPhase.REVEAL) rarityAccent.copy(alpha = 0.22f) else DarkSurfaceElevated.copy(alpha = 0.55f),
                            DarkBackground
                        )
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(AppSpacing.lg)
        ) {
            // Top bar with phase title & Skip button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (phase) {
                        OpeningPhase.CHEST_INTRO -> "Truhe wird geöffnet…"
                        OpeningPhase.ROULETTE -> "Ziehung läuft…"
                        OpeningPhase.REVEAL -> "Neue Belohnung"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = DarkTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (phase != OpeningPhase.REVEAL) {
                    TextButton(onClick = skipToReveal) {
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = null,
                            tint = DarkTextSecondary,
                            modifier = Modifier.size(AppSizes.iconSmall)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xxs))
                        Text("Überspringen", color = DarkTextSecondary)
                    }
                }
            }

            // Center content per phase
            when (phase) {
                OpeningPhase.CHEST_INTRO -> {
                    Box(
                        modifier = Modifier.align(Alignment.Center),
                        contentAlignment = Alignment.Center
                    ) {
                        CaseChestIllustration(
                            shakeDegrees = chestShake.value,
                            lidOpenFraction = chestLidOpen.value,
                            accent = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                OpeningPhase.ROULETTE -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = AppSizes.maxContentWidth)
                            .align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(164.dp)
                                .clip(RoundedCornerShape(AppRadius.lg))
                                .background(DarkSurface)
                        ) {
                            val viewportWidthPx = with(density) { maxWidth.toPx() }
                            val viewportCenterPx = viewportWidthPx * 0.5f
                            val currentScroll = scrollPx.value
                            val centerSlot = (currentScroll / pitchPx).roundToInt()
                            val firstVisible = (centerSlot - 4).coerceAtLeast(0)
                            val lastVisible = (centerSlot + 4).coerceAtMost(plan.strip.lastIndex)

                            // Render only the visible window of cards shifted strictly via graphicsLayer
                            for (i in firstVisible..lastVisible) {
                                val item = plan.strip[i]
                                val itemX = viewportCenterPx - currentScroll + i * pitchPx
                                RouletteTile(
                                    item = item,
                                    modifier = Modifier
                                        .padding(vertical = AppSpacing.sm)
                                        .size(width = cardWidthDp, height = 148.dp)
                                        .graphicsLayer {
                                            translationX = itemX
                                        }
                                )
                            }

                            // Center indicator needle
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cx = size.width * 0.5f
                                drawLine(
                                    color = Color(0xFFF59E0B),
                                    start = Offset(cx, 0f),
                                    end = Offset(cx, size.height),
                                    strokeWidth = 3.dp.toPx()
                                )
                                val triSize = 10.dp.toPx()
                                val topTri = Path().apply {
                                    moveTo(cx - triSize, 0f)
                                    lineTo(cx + triSize, 0f)
                                    lineTo(cx, triSize * 1.2f)
                                    close()
                                }
                                drawPath(topTri, color = Color(0xFFF59E0B))
                            }
                        }

                        Text(
                            text = "Wird ermittelt…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = DarkTextSecondary
                        )
                    }
                }

                OpeningPhase.REVEAL -> {
                    val p = revealProgress.value
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = AppSizes.maxContentWidth)
                            .align(Alignment.Center),
                        contentAlignment = Alignment.Center
                    ) {
                        if (particles.isNotEmpty()) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp)
                            ) {
                                val cx = size.width * 0.5f
                                val cy = size.height * 0.44f
                                val maxDist = minOf(size.width, size.height) * 0.48f
                                if (awardedItem.rarity == Rarity.SPECIAL || awardedItem.rarity == Rarity.COVERT) {
                                    rotate(degrees = p * 35f, pivot = Offset(cx, cy)) {
                                        drawCircle(
                                            color = rarityAccent.copy(alpha = (1f - p * 0.55f) * 0.25f),
                                            radius = maxDist * (0.45f + p * 0.45f),
                                            center = Offset(cx, cy)
                                        )
                                    }
                                }
                                particles.forEach { pt ->
                                    val dist = maxDist * p * pt.speedFactor
                                    val px = cx + cos(pt.angleRad) * dist
                                    val py = cy + sin(pt.angleRad) * dist
                                    val alpha = ((1f - p * 0.65f) * pt.alphaFactor).coerceIn(0f, 1f)
                                    drawCircle(
                                        color = rarityAccent.copy(alpha = alpha),
                                        radius = pt.radiusDp.dp.toPx(),
                                        center = Offset(px, py)
                                    )
                                }
                            }
                        }

                        Card(
                            shape = RoundedCornerShape(AppRadius.xl),
                            colors = CardDefaults.cardColors(containerColor = DarkSurface),
                            border = BorderStroke(AppSizes.borderAccent, rarityAccent.copy(alpha = 0.85f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val s = 0.90f + 0.10f * p
                                    scaleX = s
                                    scaleY = s
                                    alpha = p.coerceIn(0.15f, 1f)
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.xl),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                            ) {
                                ItemSilhouetteArt(
                                    type = awardedItem.type,
                                    accent = rarityAccent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(176.dp)
                                )
                                AppStatusPill(
                                    label = awardedItem.rarity.defaultDisplayName,
                                    color = rarityAccent,
                                    icon = Icons.Rounded.AutoAwesome,
                                    filled = true
                                )
                                Text(
                                    text = awardedItem.weaponName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = DarkTextPrimary
                                )
                                Text(
                                    text = awardedItem.skinName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = rarityAccent
                                )
                                Text(
                                    text = awardedItem.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DarkTextSecondary
                                )
                                HorizontalDivider(color = DarkBorder)
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "Sammlung",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DarkTextSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = collectionName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = DarkTextPrimary
                                    )
                                }
                                Button(
                                    onClick = {
                                        soundEvents.onButtonClick()
                                        onAcknowledge()
                                    },
                                    shape = RoundedCornerShape(AppRadius.md),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = rarityAccent,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(AppSizes.buttonHeight)
                                ) {
                                    Text(
                                        text = "Ins Inventar übernehmen",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaseChestIllustration(
    shakeDegrees: Float,
    lidOpenFraction: Float,
    accent: Color
) {
    Canvas(
        modifier = Modifier
            .size(width = 200.dp, height = 160.dp)
            .graphicsLayer {
                rotationZ = shakeDegrees
                val pulse = 1f + lidOpenFraction * 0.08f
                scaleX = pulse
                scaleY = pulse
            }
    ) {
        val w = size.width
        val h = size.height
        val lidLift = lidOpenFraction * h * 0.16f

        // Base chest body
        drawRoundRect(
            color = DarkSurfaceElevated,
            topLeft = Offset(w * 0.10f, h * 0.44f),
            size = Size(w * 0.80f, h * 0.46f),
            cornerRadius = CornerRadius(18f, 18f)
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.35f + lidOpenFraction * 0.45f),
            topLeft = Offset(w * 0.10f, h * 0.44f),
            size = Size(w * 0.80f, h * 0.06f),
            cornerRadius = CornerRadius(6f, 6f)
        )

        // Chest lid (lifts up & tilts as it opens)
        rotate(degrees = -lidOpenFraction * 16f, pivot = Offset(w * 0.10f, h * 0.44f)) {
            drawRoundRect(
                color = DarkSurface,
                topLeft = Offset(w * 0.08f, h * 0.22f - lidLift),
                size = Size(w * 0.84f, h * 0.22f),
                cornerRadius = CornerRadius(18f, 18f)
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(w * 0.44f, h * 0.37f - lidLift),
                size = Size(w * 0.12f, h * 0.11f),
                cornerRadius = CornerRadius(6f, 6f)
            )
        }
    }
}

@Composable
private fun RouletteTile(
    item: ItemDef,
    modifier: Modifier = Modifier
) {
    val accent = rarityAccentColor(item.rarity)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppRadius.md),
        color = DarkSurfaceElevated,
        border = BorderStroke(AppSizes.borderThin, accent.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(AppSpacing.xs),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            ItemSilhouetteArt(
                type = item.type,
                accent = accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            )
            Column {
                Text(
                    text = item.weaponName,
                    style = MaterialTheme.typography.labelMedium,
                    color = DarkTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.skinName,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
