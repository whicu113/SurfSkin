package com.monkee.iservplan.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.data.SubjectColorManager
import com.monkee.iservplan.model.CourseSuggestion
import com.monkee.iservplan.ui.components.AppStateCard
import com.monkee.iservplan.ui.components.AppStatusPill
import com.monkee.iservplan.ui.theme.*
import kotlinx.coroutines.launch

/**
 * Setup screen where the user searches, autocompletes, and manages their Oberstufe courses.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    initialCourses: List<String>,
    isFirstSetup: Boolean,
    suggestedEntries: List<CourseSuggestion> = emptyList(),
    titleOverride: String? = null,
    subtitleOverride: String? = null,
    allowEmpty: Boolean = false,
    initialColorMap: Map<String, Int> = emptyMap(),
    onColorChange: ((String, Int) -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    onComplete: (List<String>) -> Unit
) {
    var courses by remember { mutableStateOf(initialCourses.toMutableList()) }
    var colorMap by remember(initialColorMap) {
        mutableStateOf(
            SubjectColorManager.ensureColorAssignments(
                courses = initialCourses,
                existingAssignments = initialColorMap
            )
        )
    }
    var newCourse by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    var showHelp by remember { mutableStateOf(isFirstSetup) }
    var isSubmitting by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val autocompleteResults = remember(newCourse, suggestedEntries) {
        PlanParser.filterCourseSuggestions(newCourse, suggestedEntries)
    }

    val addCourseValue: (String) -> Unit = { value ->
        val trimmed = value.trim()
        when {
            trimmed.isBlank() -> {
                inputError = "Bitte gib ein Fachkürzel ein (z. B. E1 oder s3)."
            }
            trimmed in courses -> {
                inputError = "„$trimmed“ ist bereits ausgewählt."
            }
            else -> {
                courses = (courses + trimmed).toMutableList()
                newCourse = ""
                inputError = null
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = "Kurs „$trimmed“ hinzugefügt",
                        duration = SnackbarDuration.Short
                    )
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = titleOverride ?: if (isFirstSetup) "Kurse einrichten" else "Meine Kurse",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleOverride ?: if (isFirstSetup) {
                                "Wähle deine Fächer für den persönlichen Plan"
                            } else {
                                "Aktive Fächer für deinen Filter"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    if (onCancel != null) {
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Abbrechen",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                },
                actions = {
                    if (!showHelp) {
                        IconButton(onClick = { showHelp = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                                contentDescription = "Hilfe zur Kursauswahl anzeigen",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = AppSizes.maxContentWidth)
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.xl)
            ) {
                // ── Intro / Help Card ──
                AnimatedVisibility(
                    visible = showHelp && newCourse.isBlank(),
                    enter = expandVertically(tween(AppAnim.mediumMs)) + fadeIn(tween(AppAnim.fastMs)),
                    exit = shrinkVertically(tween(AppAnim.mediumMs)) + fadeOut(tween(AppAnim.fastMs))
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = AppSpacing.md),
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(
                            AppSizes.borderThin,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.lg)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.School,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(AppSizes.iconMedium)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Text(
                                    text = "So funktioniert die Auswahl",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            Text(
                                text = "Tippe ein Kürzel ein (z. B. M, E1, s3, ph) – passende Kurse inkl. Lehrkraft werden direkt vorgeschlagen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.xs))
                            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                AppStatusPill(
                                    label = "GROSS = Leistungsfach",
                                    color = MaterialTheme.colorScheme.primary
                                )
                                AppStatusPill(
                                    label = "klein = Basisfach",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.xs))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { showHelp = false }) {
                                    Text("Ausblenden")
                                }
                            }
                        }
                    }
                }

                // ── Search / Input Field ──
                OutlinedTextField(
                    value = newCourse,
                    onValueChange = {
                        newCourse = it
                        if (inputError != null) inputError = null
                    },
                    label = { Text("Fach suchen oder eingeben *") },
                    placeholder = { Text("z. B. M, s3, E1, ph") },
                    isError = inputError != null,
                    supportingText = inputError?.let { msg ->
                        {
                            Text(
                                text = msg,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (newCourse.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { addCourseValue(newCourse) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Kurs hinzufügen",
                                        tint = StatusNormal
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        newCourse = ""
                                        inputError = null
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = "Eingabe leeren"
                                    )
                                }
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadius.md),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (autocompleteResults.size == 1) {
                            addCourseValue(autocompleteResults.first().id)
                        } else {
                            addCourseValue(newCourse)
                        }
                    }),
                    modifier = Modifier.fillMaxWidth()
                )

                // ── Live Autocomplete Dropdown ──
                AnimatedVisibility(
                    visible = newCourse.isNotBlank() && autocompleteResults.isNotEmpty(),
                    enter = expandVertically(tween(AppAnim.fastMs)) + fadeIn(tween(AppAnim.fastMs)),
                    exit = shrinkVertically(tween(AppAnim.fastMs)) + fadeOut(tween(AppAnim.fastMs))
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = AppSpacing.xs),
                        shape = RoundedCornerShape(AppRadius.md),
                        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outlineVariant),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 2.dp
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 230.dp)
                        ) {
                            items(autocompleteResults, key = { it.id }) { suggestion ->
                                val alreadyAdded = suggestion.id in courses
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !alreadyAdded) {
                                            addCourseValue(suggestion.id)
                                        }
                                        .padding(
                                            horizontal = AppSpacing.lg,
                                            vertical = AppSpacing.md
                                        ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(AppRadius.sm),
                                        color = if (suggestion.isLeistungsfach) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ) {
                                        Text(
                                            text = suggestion.id,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (suggestion.isLeistungsfach) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.padding(
                                                horizontal = AppSpacing.sm,
                                                vertical = AppSpacing.xxs
                                            )
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(AppSpacing.md))

                                    Column(modifier = Modifier.weight(1f)) {
                                        val typeLabel = if (suggestion.isLeistungsfach) {
                                            "Leistungsfach"
                                        } else {
                                            "Basisfach"
                                        }
                                        val details = buildList {
                                            add(typeLabel)
                                            if (suggestion.teacher.isNotBlank()) {
                                                add("Lehrkraft: ${suggestion.teacher}")
                                            }
                                            if (suggestion.rooms.isNotBlank()) {
                                                add("Raum ${suggestion.rooms}")
                                            }
                                        }.joinToString(" • ")
                                        Text(
                                            text = details,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(AppSpacing.sm))

                                    Icon(
                                        imageVector = if (alreadyAdded) {
                                            Icons.Rounded.CheckCircle
                                        } else {
                                            Icons.Rounded.AddCircleOutline
                                        },
                                        contentDescription = if (alreadyAdded) {
                                            "${suggestion.id} bereits ausgewählt"
                                        } else {
                                            "${suggestion.id} hinzufügen"
                                        },
                                        tint = if (alreadyAdded) {
                                            StatusNormal
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(AppSizes.iconMedium)
                                    )
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }

                // ── Quick Suggestions Row when input is empty ──
                val remainingSuggestions = remember(suggestedEntries, courses, newCourse) {
                    if (newCourse.isNotBlank()) emptyList()
                    else suggestedEntries.filter { s -> s.id !in courses }
                }
                if (remainingSuggestions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    Text(
                        text = "Vorschläge vom IServ-Plan",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        remainingSuggestions.take(30).forEach { suggestion ->
                            SuggestionChip(
                                onClick = { addCourseValue(suggestion.id) },
                                shape = RoundedCornerShape(AppRadius.sm),
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (suggestion.teacher.isNotBlank()) {
                                            "${suggestion.id} (${suggestion.teacher})"
                                        } else {
                                            suggestion.id
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.lg))

                // ── Section Header: Selected Courses ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ausgewählte Kurse",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.semantics { heading() }
                    )
                    AppStatusPill(
                        label = "${courses.size} aktiv",
                        color = if (courses.isNotEmpty()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.sm))

                // ── Selected Course List ──
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    contentPadding = PaddingValues(bottom = AppSpacing.md)
                ) {
                    items(courses, key = { it }) { course ->
                        val isLf = course.any { it.isUpperCase() }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(),
                            shape = RoundedCornerShape(AppRadius.md),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                AppSizes.borderThin,
                                MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = AppSpacing.lg,
                                        end = AppSpacing.xs,
                                        top = AppSpacing.sm,
                                        bottom = if (onColorChange != null) AppSpacing.xs else AppSpacing.sm
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val coursePaletteIdx = SubjectColorManager.getPaletteIndex(course, colorMap)
                                val courseSwatch = SubjectPalette[coursePaletteIdx]
                                val swatchText = SubjectColorManager.contrastTextColor(courseSwatch)
                                Surface(
                                    modifier = Modifier.size(38.dp),
                                    shape = RoundedCornerShape(AppRadius.sm),
                                    color = if (onColorChange != null) {
                                        courseSwatch
                                    } else if (isLf) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = course.take(3),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (onColorChange != null) {
                                                swatchText
                                            } else if (isLf) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(AppSpacing.md))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = course,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isLf) "Leistungsfach" else "Basisfach",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        courses = courses.filter { it != course }.toMutableList()
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            val result = snackbarHostState.showSnackbar(
                                                message = "„$course“ entfernt",
                                                actionLabel = "Rückgängig",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed && course !in courses) {
                                                courses = (courses + course).toMutableList()
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Kurs $course entfernen",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(AppSizes.iconMedium)
                                    )
                                }
                            }
                            if (onColorChange != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = AppSpacing.lg,
                                            end = AppSpacing.lg,
                                            bottom = AppSpacing.sm
                                        ),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Farbe:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    SubjectPalette.forEachIndexed { idx, paletteColor ->
                                        val isCurrent = idx == SubjectColorManager.getPaletteIndex(course, colorMap)
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .background(paletteColor, CircleShape)
                                                .then(
                                                    if (isCurrent) {
                                                        Modifier.border(
                                                            2.dp,
                                                            MaterialTheme.colorScheme.onSurface,
                                                            CircleShape
                                                        )
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .clickable {
                                                    val key = SubjectColorManager.normalizeCourseKey(course)
                                                    colorMap = colorMap.toMutableMap().apply { put(key, idx) }
                                                    onColorChange(course, idx)
                                                }
                                        )
                                    }
                                }
                            }
                            }
                        }
                    }

                    if (courses.isEmpty()) {
                        item {
                            AppStateCard(
                                icon = Icons.Rounded.BookmarkAdd,
                                title = "Noch keine Kurse ausgewählt",
                                subtitle = "Tippe oben ein Kürzel ein oder wähle aus den Vorschlägen, damit dein Plan gefiltert wird.",
                                modifier = Modifier.padding(top = AppSpacing.lg)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.sm))

                // ── Continue / Save CTA Button ──
                Button(
                    onClick = {
                        if (!isSubmitting && (allowEmpty || courses.isNotEmpty())) {
                            isSubmitting = true
                            onComplete(courses)
                        }
                    },
                    enabled = (allowEmpty || courses.isNotEmpty()) && !isSubmitting,
                    shape = RoundedCornerShape(AppRadius.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(AppSizes.buttonHeight)
                ) {
                    Icon(
                        imageVector = if (isFirstSetup) {
                            Icons.AutoMirrored.Rounded.ArrowForward
                        } else {
                            Icons.Rounded.Check
                        },
                        contentDescription = null,
                        modifier = Modifier.size(AppSizes.iconMedium)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text(
                        text = if (isFirstSetup) "Weiter zum Stundenplan" else "Speichern & Filtern",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.xl))
            }
        }
    }
}
