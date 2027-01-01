package ar.matias.listmaster.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ar.matias.listmaster.R
import ar.matias.listmaster.domain.ListTree
import ar.matias.listmaster.domain.ProjectTree
import ar.matias.listmaster.domain.foldText
import ar.matias.listmaster.domain.TaskDependencies
import ar.matias.listmaster.domain.model.MAX_DESCRIPTION_LENGTH
import ar.matias.listmaster.domain.model.MAX_ICON_LENGTH
import ar.matias.listmaster.domain.model.MAX_LOCATION_LENGTH
import ar.matias.listmaster.domain.model.MAX_TITLE_LENGTH
import ar.matias.listmaster.domain.model.Priority
import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.ProjectFilter
import ar.matias.listmaster.domain.model.ProjectStatus
import ar.matias.listmaster.domain.model.Task
import ar.matias.listmaster.domain.model.TaskList
import ar.matias.listmaster.domain.model.TaskState
import ar.matias.listmaster.ui.chipColors
import ar.matias.listmaster.ui.formatLong
import ar.matias.listmaster.ui.iconRes
import ar.matias.listmaster.ui.labelRes
import ar.matias.listmaster.ui.components.LocationMiniMap
import ar.matias.listmaster.ui.components.PlaceSearch
import ar.matias.listmaster.ui.components.PlaceSuggestion
import ar.matias.listmaster.ui.components.PrimaryButton
import ar.matias.listmaster.ui.components.ProjectIcon
import ar.matias.listmaster.ui.components.SelectorRow
import ar.matias.listmaster.ui.components.TaskStateGlyph
import ar.matias.listmaster.ui.components.projectIconRes
import ar.matias.listmaster.ui.theme.LocalExtendedColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectMenuSheet(
    project: Project,
    canAddSubproject: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onChangeStatus: () -> Unit,
    onAddSubproject: () -> Unit,
    onAddTask: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = project.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            MenuRow(
                label = stringResource(R.string.action_edit),
                onClick = onEdit,
                icon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
            )
            MenuRow(
                label = stringResource(R.string.project_change_status),
                onClick = onChangeStatus,
                icon = { Icon(Icons.Outlined.Check, contentDescription = null) },
            )
            if (canAddSubproject) {
                MenuRow(
                    label = stringResource(R.string.project_add_subproject),
                    onClick = onAddSubproject,
                    icon = { Icon(painterResource(R.drawable.ic_layers), contentDescription = null) },
                )
            }
            MenuRow(
                label = stringResource(R.string.project_add_task),
                onClick = onAddTask,
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
            )
            MenuRow(
                label = stringResource(R.string.project_share),
                onClick = onShare,
                icon = { Icon(Icons.Outlined.Share, contentDescription = null) },
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            MenuRow(
                label = stringResource(R.string.action_delete),
                onClick = onDelete,
                destructive = true,
                icon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
            )
        }
    }
}

@Composable
fun MenuRow(
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    destructive: Boolean = false,
) {
    val contentColor = if (destructive) {
        LocalExtendedColors.current.danger
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides contentColor,
        ) {
            icon()
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = contentColor,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusPickerSheet(
    current: ProjectStatus,
    onDismiss: () -> Unit,
    onSelect: (ProjectStatus) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.project_change_status),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            ProjectStatus.entries.forEach { status ->
                val colors = status.chipColors()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { onSelect(status) }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(status.iconRes()),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = colors.content,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(status.labelRes()),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (status == current) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PriorityPickerSheet(
    current: Priority?,
    onDismiss: () -> Unit,
    onSelect: (Priority?) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.project_change_priority),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            PriorityRow(
                label = stringResource(R.string.priority_none),
                selected = current == null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onSelect(null) },
            )
            Priority.entries.forEach { priority ->
                PriorityRow(
                    label = stringResource(priority.labelRes()),
                    selected = current == priority,
                    tint = priority.chipColors().content,
                    onClick = { onSelect(priority) },
                )
            }
        }
    }
}

@Composable
private fun PriorityRow(
    label: String,
    selected: Boolean,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_flag),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = tint,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
fun DeleteProjectDialog(
    project: Project,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.project_delete_title, project.title)) },
        text = { Text(stringResource(R.string.project_delete_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.action_delete),
                    color = LocalExtendedColors.current.danger,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskFormSheet(
    task: Task?,
    projects: List<Project>,
    tasks: List<Task>,
    initialProjectId: String,
    onDismiss: () -> Unit,
    onSave: (String, LocalDate?, String, Priority?, String, String, String?, TaskState, String?, String?) -> Unit,
    onDelete: (() -> Unit)? = null,
    lists: List<TaskList> = emptyList(),
) {
    var priority by remember(task?.id) { mutableStateOf(task?.priority) }
    var state by remember(task?.id) { mutableStateOf(task?.state ?: TaskState.PENDING) }
    var title by remember(task?.id) { mutableStateOf(task?.title.orEmpty()) }
    var description by remember(task?.id) { mutableStateOf(task?.description.orEmpty()) }
    var location by remember(task?.id) { mutableStateOf(task?.location.orEmpty()) }
    var dueDate by remember(task?.id) { mutableStateOf(task?.dueDate) }
    var dependsOn by remember(task?.id) { mutableStateOf(task?.dependsOn) }
    var dependsOnProject by remember(task?.id) { mutableStateOf(task?.dependsOnProject) }
    var dependsOnList by remember(task?.id) { mutableStateOf(task?.dependsOnList) }
    var selectedProjectId by remember(task?.id, initialProjectId) {
        mutableStateOf(task?.projectId ?: initialProjectId)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showProjectPicker by remember { mutableStateOf(false) }
    var showDependencyPicker by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }
    var placeResults by remember(task?.id) { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var selectedPlace by remember(task?.id) { mutableStateOf<PlaceSuggestion?>(null) }
    var searchingPlace by remember(task?.id) { mutableStateOf(false) }
    var touchedLocation by remember(task?.id) { mutableStateOf(false) }
    val tooLong = title.trim().length > MAX_TITLE_LENGTH
    val descriptionTooLong = description.trim().length > MAX_DESCRIPTION_LENGTH
    val locationTooLong = location.trim().length > MAX_LOCATION_LENGTH
    val extended = LocalExtendedColors.current
    val selectedProject = projects.firstOrNull { it.id == selectedProjectId }
    val selectedDependency = dependsOn?.let { id -> tasks.firstOrNull { it.id == id } }
    val selectedProjectDependency = dependsOnProject?.let { id -> projects.firstOrNull { it.id == id } }
    val selectedListDependency = dependsOnList?.let { id -> lists.firstOrNull { it.id == id } }
    val hasDependency = selectedDependency != null ||
        selectedProjectDependency != null ||
        selectedListDependency != null
    val dependencyLabel = when {
        selectedDependency != null -> selectedDependency.title
        selectedProjectDependency != null -> stringResource(
            R.string.task_dependency_project_sub,
            selectedProjectDependency.title,
        )

        selectedListDependency != null -> stringResource(
            R.string.task_dependency_list_sub,
            selectedListDependency.title,
        )

        else -> stringResource(R.string.task_dependency_none)
    }

    // Al abrir una tarea que ya tiene ubicación, se busca una sola vez para
    // poder mostrar el mapa sin esperar a que el usuario escriba.
    LaunchedEffect(task?.id) {
        val initial = task?.location.orEmpty().trim()
        if (initial.length < 3) return@LaunchedEffect
        val found = PlaceSearch.first(initial) ?: return@LaunchedEffect
        if (location.trim() == initial) selectedPlace = found
    }

    // Sugerencias mientras se escribe, con una pausa corta para no consultar
    // en cada tecla. Sin conexión la búsqueda devuelve una lista vacía.
    LaunchedEffect(location) {
        if (!touchedLocation) return@LaunchedEffect
        val query = location.trim()
        if (query.length < 3 || query == selectedPlace?.label) {
            placeResults = emptyList()
            searchingPlace = false
            return@LaunchedEffect
        }
        delay(650)
        searchingPlace = true
        placeResults = PlaceSearch.search(query)
        searchingPlace = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = stringResource(if (task == null) R.string.task_new else R.string.task_edit),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    showError = false
                },
                label = { Text(stringResource(R.string.task_title_label)) },
                placeholder = { Text(stringResource(R.string.task_title_placeholder)) },
                singleLine = true,
                isError = showError || tooLong,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                supportingText = when {
                    showError -> {
                        { Text(stringResource(R.string.title_required)) }
                    }

                    tooLong -> {
                        { Text(stringResource(R.string.title_too_long)) }
                    }

                    else -> null
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(stringResource(R.string.task_description_label)) },
                placeholder = { Text(stringResource(R.string.task_description_placeholder)) },
                minLines = 3,
                maxLines = 8,
                isError = descriptionTooLong,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                supportingText = if (descriptionTooLong) {
                    { Text(stringResource(R.string.description_too_long)) }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.project_priority_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (listOf<Priority?>(null) + Priority.entries).forEach { option ->
                    PriorityFilterToggle(
                        label = stringResource(option?.labelRes() ?: R.string.priority_none),
                        selected = priority == option,
                        tint = option?.chipColors()?.content ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { priority = option },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.task_state_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TaskState.entries.forEach { option ->
                    TaskStateToggle(
                        state = option,
                        label = stringResource(option.labelRes()),
                        selected = state == option,
                        onClick = { state = option },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            // Fecha y proyecto comparten la misma fila e icono de 20 dp: antes
            // la fecha usaba un icono de 24 dp y quedaba desalineada.
            SelectorRow(
                iconRes = R.drawable.ic_layers,
                label = stringResource(R.string.task_date_label),
                value = dueDate?.formatLong() ?: stringResource(R.string.task_no_date),
                valueColor = if (dueDate == null) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                onClick = { showDatePicker = true },
                leading = {
                    Icon(
                        imageVector = Icons.Outlined.DateRange,
                        contentDescription = stringResource(R.string.cd_calendar),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailing = if (dueDate != null) {
                    {
                        IconButton(onClick = { dueDate = null }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.action_clear_date),
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    null
                },
            )
            SelectorRow(
                iconRes = R.drawable.ic_layers,
                label = stringResource(R.string.task_project_label),
                value = selectedProject?.title ?: stringResource(R.string.pending_no_project),
                onClick = { showProjectPicker = true },
            )
            SelectorRow(
                iconRes = R.drawable.ic_layers,
                label = stringResource(R.string.task_dependency_label),
                value = dependencyLabel,
                valueColor = if (!hasDependency) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                onClick = { showDependencyPicker = true },
                leading = {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            Spacer(Modifier.height(12.dp))
            // La ubicación va debajo del proyecto al que pertenece la tarea.
            OutlinedTextField(
                value = location,
                onValueChange = { value ->
                    location = value
                    touchedLocation = true
                    if (selectedPlace?.label != value) selectedPlace = null
                },
                label = { Text(stringResource(R.string.task_location_label)) },
                placeholder = { Text(stringResource(R.string.task_location_placeholder)) },
                singleLine = true,
                isError = locationTooLong,
                shape = RoundedCornerShape(14.dp),
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_place),
                        contentDescription = null,
                    )
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                supportingText = if (locationTooLong) {
                    { Text(stringResource(R.string.location_too_long)) }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (searchingPlace) {
                Text(
                    text = stringResource(R.string.task_location_searching),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }
            if (placeResults.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                ) {
                    placeResults.forEach { place ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val label = place.label.take(MAX_LOCATION_LENGTH)
                                    location = label
                                    selectedPlace = place.copy(label = label)
                                    placeResults = emptyList()
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_place),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = place.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            selectedPlace?.let { place ->
                Spacer(Modifier.height(8.dp))
                LocationMiniMap(
                    place = place,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                text = stringResource(R.string.action_save),
                onClick = {
                    if (title.isBlank()) {
                        showError = true
                    } else if (!tooLong && !descriptionTooLong && !locationTooLong) {
                        onSave(
                            title,
                            dueDate,
                            description,
                            priority,
                            selectedProjectId,
                            location,
                            dependsOn,
                            state,
                            dependsOnProject,
                            dependsOnList,
                        )
                    }
                },
                enabled = title.isNotBlank() && !tooLong && !descriptionTooLong && !locationTooLong,
                modifier = Modifier.fillMaxWidth(),
            )
            if (onDelete != null) {
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = extended.danger,
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = dueDate
                ?.atStartOfDay(ZoneOffset.UTC)
                ?.toInstant()
                ?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dueDate = state.selectedDateMillis?.let { millis ->
                            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.action_accept))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = state)
        }
    }

    if (showProjectPicker) {
        val options = remember(projects, selectedProjectId) {
            projectOptions(projects, selectedProjectId)
        }
        ProjectPickerSheet(
            title = stringResource(
                if (task == null) R.string.task_project_pick_title else R.string.task_project_move_title,
            ),
            options = options,
            current = selectedProjectId,
            onDismiss = { showProjectPicker = false },
            onSelect = { project ->
                if (project != null) selectedProjectId = project.id
                showProjectPicker = false
            },
            help = if (task != null) stringResource(R.string.task_project_move_help) else null,
        )
    }

    if (showDependencyPicker) {
        TaskDependencyPickerSheet(
            taskId = task?.id,
            currentTask = dependsOn,
            currentProject = dependsOnProject,
            currentList = dependsOnList,
            tasks = tasks,
            projects = projects,
            lists = lists,
            onDismiss = { showDependencyPicker = false },
            onSelect = { taskId, projectId, listId ->
                dependsOn = taskId
                dependsOnProject = projectId
                dependsOnList = listId
                showDependencyPicker = false
            },
        )
    }
}

/**
 * Busca de qué depende la tarea abierta: otra tarea (sin ciclos ni ella
 * misma), un proyecto que debe estar Terminado o una lista con todos sus
 * ítems hechos. La búsqueda mira títulos y el camino de los proyectos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDependencyPickerSheet(
    taskId: String?,
    currentTask: String?,
    currentProject: String?,
    currentList: String?,
    tasks: List<Task>,
    projects: List<Project>,
    lists: List<TaskList>,
    onDismiss: () -> Unit,
    onSelect: (String?, String?, String?) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val projectById = remember(projects) { projects.associateBy { it.id } }
    val order = remember(projects) {
        val result = mutableMapOf<String, Int>()
        var index = 0
        fun visit(parentId: String?) {
            ProjectTree.childrenOf(parentId, projects).forEach { project ->
                result[project.id] = index++
                visit(project.id)
            }
        }
        visit(null)
        result
    }

    fun pathOf(projectId: String): String {
        val names = mutableListOf<String>()
        val visited = mutableSetOf<String>()
        var currentProject = projectById[projectId]
        while (currentProject != null && visited.add(currentProject.id)) {
            names.add(0, currentProject.title)
            currentProject = currentProject.parentId?.let { projectById[it] }
        }
        return names.joinToString(" › ").ifEmpty { "Proyecto" }
    }

    val needle = query.trim()
    val taskOptions = remember(taskId, currentTask, tasks, projects, needle) {
        tasks
            .asSequence()
            .filter { it.id != taskId }
            .filter { !TaskDependencies.wouldCreateCycle(taskId, it.id, tasks) }
            .map { task -> task to pathOf(task.projectId) }
            .filter { (task, path) ->
                needle.isEmpty() ||
                    task.title.contains(needle, ignoreCase = true) ||
                    path.contains(needle, ignoreCase = true)
            }
            .sortedWith(
                compareBy<Pair<Task, String>>(
                    { (task, _) -> order[task.projectId] ?: Int.MAX_VALUE },
                    { (task, _) -> task.title.lowercase() },
                ),
            )
            .toList()
    }
    val projectOptions = remember(projects, needle) {
        projects
            .filter { project ->
                needle.isEmpty() ||
                    project.title.contains(needle, ignoreCase = true) ||
                    pathOf(project.id).contains(needle, ignoreCase = true)
            }
            .sortedWith(
                compareBy<Project>(
                    { order[it.id] ?: Int.MAX_VALUE },
                    { it.title.lowercase() },
                ),
            )
    }
    val listOptions = remember(lists, needle) {
        lists
            .filter { list -> needle.isEmpty() || list.title.contains(needle, ignoreCase = true) }
            .sortedWith(compareBy<TaskList> { it.title.lowercase() })
    }
    val totalOptions = taskOptions.size + projectOptions.size + listOptions.size

    @Composable
    fun optionRow(
        selected: Boolean,
        onClick: () -> Unit,
        icon: @Composable () -> Unit,
        title: String,
        subtitle: String,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.task_dependency_pick_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.task_dependency_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.task_dependency_search)) },
                placeholder = { Text(stringResource(R.string.task_dependency_placeholder)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { onSelect(null, null, null) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.task_dependency_none),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (currentTask == null && currentProject == null && currentList == null) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (totalOptions == 0) {
                    Text(
                        text = stringResource(
                            if (needle.isEmpty()) {
                                R.string.task_dependency_empty
                            } else {
                                R.string.task_dependency_no_results
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                    )
                }
                if (taskOptions.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.task_dependency_tasks),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp),
                    )
                    taskOptions.forEach { (candidate, path) ->
                        optionRow(
                            selected = candidate.id == currentTask,
                            onClick = { onSelect(candidate.id, null, null) },
                            icon = {
                                if (candidate.done) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_status_done),
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    TaskStateGlyph(state = candidate.state, size = 20.dp)
                                }
                            },
                            title = candidate.title,
                            subtitle = path,
                        )
                    }
                }
                if (projectOptions.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.task_dependency_projects),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp),
                    )
                    projectOptions.forEach { candidate ->
                        optionRow(
                            selected = candidate.id == currentProject,
                            onClick = { onSelect(null, candidate.id, null) },
                            icon = {
                                ProjectIcon(
                                    icon = candidate.icon,
                                    isSubproject = candidate.parentId != null,
                                    contentDescription = null,
                                    size = 20.dp,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            title = candidate.title,
                            subtitle = if (candidate.status == ProjectStatus.DONE) {
                                stringResource(R.string.task_dependency_project_done)
                            } else {
                                stringResource(
                                    R.string.task_dependency_project_status,
                                    stringResource(candidate.status.labelRes()),
                                )
                            },
                        )
                    }
                }
                if (listOptions.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.task_dependency_lists),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp),
                    )
                    listOptions.forEach { candidate ->
                        val ids = ListTree.subtreeIds(candidate.id, lists)
                        val subtree = lists.filter { it.id in ids }
                        val total = subtree.sumOf { it.items.size }
                        val done = subtree.sumOf { list -> list.items.count { it.done } }
                        optionRow(
                            selected = candidate.id == currentList,
                            onClick = { onSelect(null, null, candidate.id) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_list),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            title = candidate.title,
                            subtitle = if (total == 0) {
                                stringResource(R.string.task_dependency_list_empty)
                            } else {
                                stringResource(R.string.task_dependency_list_progress, done, total)
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Proyectos en orden de árbol, con su nivel, para el selector de la tarea.
 * El árbol del proyecto actual va primero: al agregar o mover una tarea lo más
 * probable es elegir otro proyecto de la misma rama.
 */
private fun projectOptions(
    projects: List<Project>,
    currentId: String?,
): List<Pair<Project, Int>> {
    val byParent = projects.groupBy { it.parentId }
    val byId = projects.associateBy { it.id }
    val roots = byParent[null].orEmpty().sortedWith(ProjectTree.byPriority)

    // Cadena de ancestros del proyecto actual (incluido él). En cada nivel esa
    // rama va primero, así sus subproyectos quedan arriba y a mano.
    val branch = buildSet {
        var node = currentId?.let { byId[it] }
        while (node != null) {
            add(node.id)
            node = node.parentId?.let { byId[it] }
        }
    }

    fun childrenOf(projectId: String): List<Project> {
        val children = byParent[projectId].orEmpty().sortedWith(ProjectTree.byPriority)
        if (branch.isEmpty()) return children
        val first = children.firstOrNull { it.id in branch } ?: return children
        return listOf(first) + children.filterNot { it.id == first.id }
    }

    val currentRoot = currentId
        ?.let { byId[it] }
        ?.let { project ->
            generateSequence(project) { node ->
                node.parentId?.let { parentId -> byId[parentId] }
            }.last()
        }
        ?.takeIf { candidate -> roots.any { it.id == candidate.id } }
    val orderedRoots = if (currentRoot == null) {
        roots
    } else {
        listOf(currentRoot) + roots.filterNot { it.id == currentRoot.id }
    }

    val result = mutableListOf<Pair<Project, Int>>()
    fun visit(project: Project, depth: Int) {
        result.add(project to depth)
        childrenOf(project.id).forEach { visit(it, depth + 1) }
    }
    orderedRoots.forEach { visit(it, 0) }
    return result
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProjectIconSheet(
    current: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    var emoji by remember(current) {
        mutableStateOf(if (current != null && projectIconRes(current) == null) current else "")
    }
    val scheme = MaterialTheme.colorScheme
    val extended = LocalExtendedColors.current
    val choices = listOf(
        null to R.string.icon_default,
        "layers" to R.string.icon_layers,
        "star" to R.string.icon_star,
        "bolt" to R.string.icon_bolt,
        "heart" to R.string.icon_heart,
        "target" to R.string.icon_target,
        "book" to R.string.icon_book,
        "cart" to R.string.icon_cart,
        "home" to R.string.icon_home,
        "briefcase" to R.string.icon_briefcase,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = scheme.surface,
    ) {
        Column(
            modifier = Modifier
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.icon_pick_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                choices.forEach { (value, labelRes) ->
                    val selected = current == value
                    Column(
                        modifier = Modifier
                            .width(72.dp)
                            .height(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) scheme.primaryContainer else extended.surfaceAlt)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) scheme.primary else scheme.outline,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .clickable { onSelect(value) }
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        ProjectIcon(
                            icon = value,
                            isSubproject = false,
                            contentDescription = null,
                            size = 24.dp,
                            tint = if (selected) scheme.primary else scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = emoji,
                onValueChange = { emoji = it.take(MAX_ICON_LENGTH) },
                label = { Text(stringResource(R.string.icon_emoji_label)) },
                placeholder = { Text(stringResource(R.string.icon_emoji_placeholder)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            PrimaryButton(
                text = stringResource(R.string.icon_use_emoji),
                onClick = { onSelect(emoji.trim()) },
                enabled = emoji.isNotBlank() && emoji.trim().length <= MAX_ICON_LENGTH,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Elige un proyecto de una lista con sangría por nivel. Sirve para mover un
 * proyecto de padre y para decidir dónde va una tarea nueva. Con [noneLabel]
 * aparece una opción al inicio para indicar que no se quiere padre.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectPickerSheet(
    title: String,
    options: List<Pair<Project, Int>>,
    current: String?,
    onDismiss: () -> Unit,
    onSelect: (Project?) -> Unit,
    help: String? = null,
    noneLabel: String? = null,
) {
    var query by remember { mutableStateOf("") }
    val filtering = query.isNotBlank()
    val visible = remember(options, query) {
        if (!filtering) {
            options
        } else {
            val needle = foldText(query.trim())
            options.filter { (project, _) -> foldText(project.title).contains(needle) }
                .map { (project, _) -> project to 0 }
        }
    }
    val allProjects = remember(options) { options.map { it.first } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )
            if (help != null) {
                Text(
                    text = help,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.picker_search_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                trailingIcon = if (filtering) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = null)
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
            ) {
                if (filtering && visible.isEmpty()) {
                    Text(
                        text = stringResource(R.string.picker_search_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp),
                    )
                }
                if (noneLabel != null && !filtering) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable { onSelect(null) }
                            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = noneLabel,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (current == null) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                visible.forEachIndexed { index, (project, depth) ->
                    // El separador marca dónde empieza cada proyecto principal:
                    // agrupa cada proyecto con sus subproyectos.
                    if (depth == 0 && index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 6.dp),
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable { onSelect(project) }
                            .padding(start = (depth * 20).dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProjectIcon(
                            icon = project.icon,
                            isSubproject = project.parentId != null,
                            contentDescription = null,
                            size = 20.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = project.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            // Buscando se pierde la sangría: el camino distingue homónimos.
                            if (filtering && project.parentId != null) {
                                Text(
                                    text = ProjectTree.ancestorsOf(project.id, allProjects)
                                        .joinToString(" › ") { it.title },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (project.id == current) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Filtro de la pantalla de Proyectos. Se aplica al tocar y queda guardado. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProjectFilterSheet(
    filter: ProjectFilter,
    onChange: (ProjectFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.filter_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (!filter.isDefault) {
                    TextButton(onClick = { onChange(ProjectFilter.DEFAULT) }) {
                        Text(stringResource(R.string.filter_reset))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.filter_status),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProjectStatus.entries.forEach { status ->
                    FilterToggle(
                        label = stringResource(status.labelRes()),
                        selected = status in filter.statuses,
                        onClick = {
                            onChange(filter.copy(statuses = filter.statuses.toggled(status)))
                        },
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.filter_priority),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (Priority.entries.toList() + listOf<Priority?>(null)).forEach { priority ->
                    FilterToggle(
                        label = stringResource(priority?.labelRes() ?: R.string.priority_none),
                        selected = priority in filter.priorities,
                        onClick = {
                            onChange(filter.copy(priorities = filter.priorities.toggled(priority)))
                        },
                    )
                }
            }
        }
    }
}

private fun <T> Set<T>.toggled(value: T): Set<T> =
    if (value in this) this - value else this + value

/** Como [FilterToggle] pero con el color de la prioridad elegida. */
@Composable
private fun PriorityFilterToggle(
    label: String,
    selected: Boolean,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) tint.copy(alpha = 0.16f) else LocalExtendedColors.current.surfaceAlt)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) tint else scheme.outline,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_flag),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = tint,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) tint else scheme.onSurface,
        )
    }
}

/** Chip de estado de ejecución: la forma del glifo distingue cada estado. */
@Composable
private fun TaskStateToggle(
    state: TaskState,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = state.chipColors().content
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) tint.copy(alpha = 0.16f) else LocalExtendedColors.current.surfaceAlt)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) tint else scheme.outline,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TaskStateGlyph(state = state, size = 16.dp)
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) tint else scheme.onSurface,
        )
    }
}

@Composable
private fun FilterToggle(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) scheme.primaryContainer else LocalExtendedColors.current.surfaceAlt)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) scheme.primary else scheme.outline,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = scheme.primary,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.primary else scheme.onSurface,
        )
    }
}
