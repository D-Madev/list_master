package ar.matias.listmaster.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import ar.matias.listmaster.R
import ar.matias.listmaster.domain.BlockerKind
import ar.matias.listmaster.domain.TaskBlocker
import ar.matias.listmaster.domain.model.Priority
import ar.matias.listmaster.domain.model.ProjectStatus
import ar.matias.listmaster.domain.model.TaskState
import ar.matias.listmaster.ui.theme.LocalExtendedColors

data class ChipColors(
    val content: Color,
    val container: Color,
)

@Composable
fun ProjectStatus.chipColors(): ChipColors {
    val extended = LocalExtendedColors.current
    return when (this) {
        ProjectStatus.ACTIVE -> ChipColors(extended.highlight, extended.highlightSoft)

        ProjectStatus.PAUSED -> ChipColors(extended.neutral, extended.neutralSoft)
        ProjectStatus.POSTPONED -> ChipColors(extended.warning, extended.warningSoft)
        ProjectStatus.DONE -> ChipColors(extended.success, extended.successSoft)
        ProjectStatus.CANCELLED -> ChipColors(extended.danger, extended.dangerSoft)
    }
}

@StringRes
fun ProjectStatus.labelRes(): Int = when (this) {
    ProjectStatus.ACTIVE -> R.string.status_active
    ProjectStatus.PAUSED -> R.string.status_paused
    ProjectStatus.POSTPONED -> R.string.status_postponed
    ProjectStatus.DONE -> R.string.status_done
    ProjectStatus.CANCELLED -> R.string.status_cancelled
}

@DrawableRes
fun ProjectStatus.iconRes(): Int = when (this) {
    ProjectStatus.ACTIVE -> R.drawable.ic_status_active
    ProjectStatus.PAUSED -> R.drawable.ic_status_paused
    ProjectStatus.POSTPONED -> R.drawable.ic_status_postponed
    ProjectStatus.DONE -> R.drawable.ic_status_done
    ProjectStatus.CANCELLED -> R.drawable.ic_status_cancelled
}

@Composable
fun Priority.chipColors(): ChipColors {
    val extended = LocalExtendedColors.current
    return when (this) {
        Priority.HIGH -> ChipColors(extended.danger, extended.dangerSoft)
        Priority.MEDIUM -> ChipColors(extended.warning, extended.warningSoft)
        Priority.LOW -> ChipColors(extended.neutral, extended.neutralSoft)
    }
}

@StringRes
fun Priority.labelRes(): Int = when (this) {
    Priority.HIGH -> R.string.priority_high
    Priority.MEDIUM -> R.string.priority_medium
    Priority.LOW -> R.string.priority_low
}

@DrawableRes
fun Priority.iconRes(): Int = R.drawable.ic_flag

@Composable
fun TaskState.chipColors(): ChipColors {
    val extended = LocalExtendedColors.current
    return when (this) {
        TaskState.PENDING -> ChipColors(extended.neutral, extended.neutralSoft)
        TaskState.IN_PROGRESS -> ChipColors(extended.highlight, extended.highlightSoft)
        TaskState.PAUSED -> ChipColors(extended.warning, extended.warningSoft)
    }
}

@StringRes
fun TaskState.labelRes(): Int = when (this) {
    TaskState.PENDING -> R.string.task_state_pending
    TaskState.IN_PROGRESS -> R.string.task_state_in_progress
    TaskState.PAUSED -> R.string.task_state_paused
}

/** Texto accesible de una tarea pendiente según su estado de ejecución. */
@Composable
fun TaskState.descriptionRes(title: String): String = when (this) {
    TaskState.PENDING -> stringResource(R.string.task_state_pending_description, title)
    TaskState.IN_PROGRESS -> stringResource(R.string.task_state_in_progress_description, title)
    TaskState.PAUSED -> stringResource(R.string.task_state_paused_description, title)
}

/** Aviso de bloqueo con el texto que corresponde a tarea, proyecto o lista. */
@Composable
fun TaskBlocker.blockedDescription(): String = when (kind) {
    BlockerKind.TASK -> stringResource(R.string.task_blocked_task_description, title)
    BlockerKind.PROJECT -> stringResource(R.string.task_blocked_project_description, title)
    BlockerKind.LIST -> stringResource(R.string.task_blocked_list_description, title)
}
