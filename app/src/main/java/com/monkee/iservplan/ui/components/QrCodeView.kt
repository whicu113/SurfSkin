package com.monkee.iservplan.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import com.monkee.iservplan.cases.QrCodeGenerator
import com.monkee.iservplan.cases.QrErrorCorrection
import com.monkee.iservplan.cases.QrMatrixResult
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSizes
import com.monkee.iservplan.ui.theme.AppSpacing
import kotlin.math.floor

/**
 * Renders a sharp, theme-independent black-on-white QR code directly via [Canvas].
 * Temporarily boosts screen brightness while a valid QR code is visible and restores it on dispose.
 */
@Composable
fun QrCodeView(
    text: String,
    modifier: Modifier = Modifier,
    errorCorrection: QrErrorCorrection = QrErrorCorrection.M,
    marginModules: Int = QrCodeGenerator.DEFAULT_MARGIN_MODULES
) {
    val context = LocalContext.current
    val matrixResult = remember(text, errorCorrection, marginModules) {
        QrCodeGenerator.toBitMatrix(
            text = text,
            errorCorrection = errorCorrection,
            marginModules = marginModules
        )
    }

    val isValidQr = matrixResult is QrMatrixResult.Success
    DisposableEffect(isValidQr, context) {
        val activity = if (isValidQr) context.findActivity() else null
        val window = activity?.window
        val previousBrightness = window?.attributes?.screenBrightness
        if (window != null) {
            val lp = window.attributes
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
            window.attributes = lp
        }
        onDispose {
            if (window != null && previousBrightness != null) {
                val lp = window.attributes
                lp.screenBrightness = previousBrightness
                window.attributes = lp
            }
        }
    }

    when (matrixResult) {
        is QrMatrixResult.Success -> {
            val matrix = matrixResult.matrix
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(AppRadius.md))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(color = Color.White)
                    val cols = matrix.width
                    val rows = matrix.height
                    if (cols <= 0 || rows <= 0) return@Canvas

                    val minSide = minOf(size.width, size.height)
                    val cellPx = floor(minSide / maxOf(cols, rows)).coerceAtLeast(1f)
                    val qrWidth = cols * cellPx
                    val qrHeight = rows * cellPx
                    val offsetX = (size.width - qrWidth) / 2f
                    val offsetY = (size.height - qrHeight) / 2f
                    val cellSize = Size(cellPx, cellPx)

                    for (y in 0 until rows) {
                        val top = offsetY + y * cellPx
                        for (x in 0 until cols) {
                            if (matrix[x, y]) {
                                drawRect(
                                    color = Color.Black,
                                    topLeft = Offset(offsetX + x * cellPx, top),
                                    size = cellSize
                                )
                            }
                        }
                    }
                }
            }
        }

        is QrMatrixResult.TooLarge -> {
            QrErrorCard(
                title = "QR-Code zu groß",
                message = matrixResult.message,
                modifier = modifier
            )
        }

        is QrMatrixResult.Invalid -> {
            QrErrorCard(
                title = "Kein QR-Code",
                message = matrixResult.message,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun QrErrorCard(
    title: String,
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.md),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(AppSizes.iconLarge)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
