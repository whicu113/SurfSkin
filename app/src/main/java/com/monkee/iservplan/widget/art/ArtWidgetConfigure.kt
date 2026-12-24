package com.monkee.iservplan.widget.art

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monkee.iservplan.R
import com.monkee.iservplan.ui.theme.IServPlanTheme
import com.monkee.iservplan.widget.WidgetUpdateScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ArtStyleOption(
    val style: ArtStyle,
    val labelRes: Int,
    val descriptionRes: Int,
    val previewRes: Int
)

val NEXT_LESSON_STYLE_OPTIONS = listOf(
    ArtStyleOption(ArtStyle.COVER, R.string.widget_art_style_cover, R.string.widget_art_style_cover_desc, R.drawable.widget_art_style_cover),
    ArtStyleOption(ArtStyle.POSTER, R.string.widget_art_style_poster, R.string.widget_art_style_poster_desc, R.drawable.widget_art_style_poster),
    ArtStyleOption(ArtStyle.EDITORIAL, R.string.widget_art_style_editorial, R.string.widget_art_style_editorial_desc, R.drawable.widget_art_style_editorial)
)

val SCHOOL_ALARM_STYLE_OPTIONS = listOf(
    ArtStyleOption(ArtStyle.COVER, R.string.widget_art_style_cover, R.string.widget_alarm_style_cover_desc, R.drawable.widget_alarm_style_cover),
    ArtStyleOption(ArtStyle.POSTER, R.string.widget_art_style_poster, R.string.widget_alarm_style_poster_desc, R.drawable.widget_alarm_style_poster),
    ArtStyleOption(ArtStyle.EDITORIAL, R.string.widget_art_style_editorial, R.string.widget_alarm_style_editorial_desc, R.drawable.widget_alarm_style_editorial)
)

/**
 * Shared configuration flow for all Art widgets: optional photo (Android Photo Picker),
 * optional style choice for "Nächste Stunde Art". The photo is resized and copied into
 * app-private filesDir only when the user confirms; without a photo the design still works.
 */
abstract class BaseArtWidgetConfigureActivity : ComponentActivity() {

    protected abstract val configTitleRes: Int
    protected abstract val configSubtitleRes: Int
    protected open val styleOptions: List<ArtStyleOption> = emptyList()
    protected open val showPosterNote: Boolean = false

    protected abstract fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, widgetId: Int)

    private var widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        enableEdgeToEdge()
        val existing = ArtConfigStore.load(applicationContext, widgetId)
        setContent {
            IServPlanTheme(darkTheme = isSystemInDarkTheme()) {
                ArtConfigScreen(
                    widgetId = widgetId,
                    existing = existing,
                    titleRes = configTitleRes,
                    subtitleRes = configSubtitleRes,
                    styleOptions = styleOptions,
                    showPosterNote = showPosterNote,
                    onCancel = { finish() },
                    onSaved = {
                        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                        finish()
                    },
                    onAfterSave = { context, id ->
                        val manager = AppWidgetManager.getInstance(context)
                        updateWidget(context, manager, id)
                    }
                )
            }
        }
    }
}

class NextLessonArtWidgetConfigureActivity : BaseArtWidgetConfigureActivity() {
    override val configTitleRes: Int = R.string.widget_art_config_title
    override val configSubtitleRes: Int = R.string.widget_art_config_subtitle
    override val styleOptions: List<ArtStyleOption> = NEXT_LESSON_STYLE_OPTIONS
    override val showPosterNote: Boolean = true

    override fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, widgetId: Int) {
        NextLessonArtRenderer.update(context, appWidgetManager, widgetId)
    }
}

class TodayTimetableArtWidgetConfigureActivity : BaseArtWidgetConfigureActivity() {
    override val configTitleRes: Int = R.string.widget_today_art_config_title
    override val configSubtitleRes: Int = R.string.widget_today_art_config_subtitle

    override fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, widgetId: Int) {
        TodayTimetableArtRenderer.update(context, appWidgetManager, widgetId)
    }
}

class NextBreakArtWidgetConfigureActivity : BaseArtWidgetConfigureActivity() {
    override val configTitleRes: Int = R.string.widget_next_break_art_config_title
    override val configSubtitleRes: Int = R.string.widget_next_break_art_config_subtitle

    override fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, widgetId: Int) {
        NextBreakArtRenderer.update(context, appWidgetManager, widgetId)
    }
}

class SchoolAlarmArtWidgetConfigureActivity : BaseArtWidgetConfigureActivity() {
    override val configTitleRes: Int = R.string.widget_school_alarm_art_config_title
    override val configSubtitleRes: Int = R.string.widget_school_alarm_art_config_subtitle
    override val styleOptions: List<ArtStyleOption> = SCHOOL_ALARM_STYLE_OPTIONS
    override val showPosterNote: Boolean = true

    override fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, widgetId: Int) {
        SchoolAlarmArtRenderer.update(context, appWidgetManager, widgetId)
    }
}

class WeeklyTimetableArtWidgetConfigureActivity : BaseArtWidgetConfigureActivity() {
    override val configTitleRes: Int = R.string.widget_weekly_art_config_title
    override val configSubtitleRes: Int = R.string.widget_weekly_art_config_subtitle

    override fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, widgetId: Int) {
        WeeklyTimetableArtRenderer.update(context, appWidgetManager, widgetId)
    }
}

@Composable
private fun ArtConfigScreen(
    widgetId: Int,
    existing: ArtWidgetConfig,
    titleRes: Int,
    subtitleRes: Int,
    styleOptions: List<ArtStyleOption>,
    showPosterNote: Boolean,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    onAfterSave: (Context, Int) -> Unit
) {
    val context = LocalContext.current
    var styleKey by rememberSaveable { mutableStateOf(existing.style.key) }
    val style = ArtStyle.fromKey(styleKey)
    var pendingUri by rememberSaveable { mutableStateOf<String?>(null) }
    var removeExisting by rememberSaveable { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val effectiveExistingPath = if (removeExisting) null else existing.imagePath?.takeIf { java.io.File(it).isFile }
    val hasImage = pendingUri != null || effectiveExistingPath != null

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            pendingUri = uri.toString()
            removeExisting = false
            error = null
        }
    }

    LaunchedEffect(pendingUri, effectiveExistingPath) {
        preview = withContext(Dispatchers.IO) {
            val pending = pendingUri
            if (pending != null) {
                ArtPhotoStore.loadPreviewFromUri(context, Uri.parse(pending))
            } else {
                ArtPhotoStore.loadPreviewFromFile(effectiveExistingPath)
            }
        }
    }

    val errorImage = stringResource(R.string.widget_art_photo_error)
    val errorSave = stringResource(R.string.widget_art_save_error)

    fun save() {
        if (saving) return
        saving = true
        error = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    var finalPath = effectiveExistingPath
                    var palette = if (removeExisting) null else existing.palette
                    val pending = pendingUri
                    if (pending != null) {
                        val imported = ArtPhotoStore.importFromUri(context, widgetId, Uri.parse(pending))
                        finalPath = imported.path
                        palette = imported.palette
                    } else if (removeExisting) {
                        // Delete only after a successful import or when no new photo is pending.
                        ArtConfigStore.deleteImage(context, widgetId)
                        finalPath = null
                        palette = null
                    }
                    val chosenStyle = if (styleOptions.isEmpty()) existing.style else ArtStyle.fromKey(styleKey)
                    val config = ArtWidgetConfig(
                        style = chosenStyle,
                        imagePath = finalPath,
                        palette = if (finalPath != null) palette else null
                    )
                    ArtConfigStore.save(context, widgetId, config)
                    onAfterSave(context, widgetId)
                    WidgetUpdateScheduler.scheduleNext(context)
                }
            }
            saving = false
            result.onSuccess { onSaved() }
                .onFailure { error = errorSave }
        }
    }

    BackHandler { if (!saving) onCancel() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = stringResource(titleRes),
                fontFamily = FontFamily(Font(R.font.space_grotesk, FontWeight.Bold)),
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(subtitleRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (styleOptions.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.widget_art_style_heading),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (option in styleOptions) {
                        val selected = option.style == style
                        val shape = RoundedCornerShape(12.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = shape
                                )
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable(enabled = !saving) { styleKey = option.style.key }
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                painter = painterResource(option.previewRes),
                                contentDescription = stringResource(option.labelRes),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.5f)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(option.labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val selectedOption = styleOptions.first { it.style == style }
                Text(
                    text = stringResource(selectedOption.descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.widget_art_photo_heading),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(R.string.widget_art_photo_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (showPosterNote && style == ArtStyle.POSTER) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.widget_art_photo_poster_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(10.dp))
            if (preview != null) {
                Image(
                    bitmap = preview!!.asImageBitmap(),
                    contentDescription = stringResource(R.string.widget_art_photo_preview),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.5f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.height(8.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !saving
                ) {
                    Text(stringResource(if (hasImage) R.string.widget_art_photo_change else R.string.widget_art_photo_pick))
                }
                if (hasImage) {
                    TextButton(
                        onClick = {
                            pendingUri = null
                            removeExisting = true
                            error = null
                        },
                        enabled = !saving
                    ) {
                        Text(stringResource(R.string.widget_art_photo_remove))
                    }
                }
            }
            if (pendingUri != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.widget_art_photo_pending),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (error != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = error ?: errorImage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(Modifier.height(22.dp))
            Button(
                onClick = { save() },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(if (saving) R.string.widget_art_saving else R.string.widget_art_save))
            }
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = onCancel,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.widget_art_cancel))
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
