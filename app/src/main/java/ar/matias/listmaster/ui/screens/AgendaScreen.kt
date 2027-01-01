package ar.matias.listmaster.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ar.matias.listmaster.R
import ar.matias.listmaster.domain.Agenda
import ar.matias.listmaster.domain.AgendaBucket
import ar.matias.listmaster.domain.TaskDependencies
import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.Task
import ar.matias.listmaster.domain.model.TaskList
import ar.matias.listmaster.ui.blockedDescription
import ar.matias.listmaster.ui.components.BlockedTaskCheck
import ar.matias.listmaster.ui.components.CenteredEmpty
import ar.matias.listmaster.ui.components.CompletableText
import ar.matias.listmaster.ui.components.DetailHeader
import ar.matias.listmaster.ui.components.TaskCheck
import ar.matias.listmaster.ui.components.rememberCompletionReveal
import ar.matias.listmaster.ui.descriptionRes
import ar.matias.listmaster.ui.formatShort
import ar.matias.listmaster.ui.theme.LocalExtendedColors
import java.time.LocalDate

/**
 * Las tareas con fecha, agrupadas por cuándo vencen: atrasadas, hoy, mañana, esta semana y
 * más adelante. Es la misma información que el aviso diario, para mirarla cuando quieras.
 */
@Composable
fun AgendaScreen(
    projects: List<Project>,
    tasks: List<Task>,
    lists: List<TaskList>,
    onBack: () -> Unit,
    onToggleTask: (Task) -> Unit,
    onOpenTask: (Task) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
) {
    val haptics = LocalHapticFeedback.current
    val reveal = rememberCompletionReveal()
    val sections = remember(tasks, projects, today, reveal.ids) {
        Agenda.sections(tasks, projects, today, reveal.ids)
    }
    val projectTitles = remember(projects) { projects.associate { it.id to it.title } }
    val scheme = MaterialTheme.colorScheme

    Column(modifier = modifier.fillMaxSize()) {
        DetailHeader(
            title = stringResource(R.string.agenda_title),
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        if (sections.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(top = 48.dp), contentAlignment = Alignment.TopCenter) {
                CenteredEmpty(
                    iconRes = R.drawable.ic_check_list,
                    title = stringResource(R.string.agenda_empty_title),
                    body = stringResource(R.string.agenda_empty_body),
                )
            }
            return@Column
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            sections.forEach { section ->
                item(key = section.bucket.name) {
                    val shape = RoundedCornerShape(20.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(scheme.surface)
                            .border(1.dp, scheme.outlineVariant, shape)
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    ) {
                        Text(
                            text = stringResource(section.bucket.labelRes()),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (section.bucket == AgendaBucket.OVERDUE) {
                                LocalExtendedColors.current.danger
                            } else {
                                scheme.onSurface
                            },
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                        section.tasks.forEach { task ->
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val blockedBy = TaskDependencies.blockedBy(task, tasks, projects, lists)
                                if (blockedBy != null) {
                                    BlockedTaskCheck(
                                        dependencyTitle = blockedBy.title,
                                        onBlocked = { onToggleTask(task) },
                                        description = blockedBy.blockedDescription(),
                                    )
                                } else {
                                    TaskCheck(
                                        done = task.done,
                                        contentDescription = if (task.done) {
                                            stringResource(R.string.task_done_description, task.title)
                                        } else {
                                            task.state.descriptionRes(task.title)
                                        },
                                        onToggle = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (!task.done) reveal.reveal(task.id)
                                            onToggleTask(task)
                                        },
                                        state = task.state,
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onOpenTask(task) }
                                        .padding(vertical = 6.dp),
                                ) {
                                    CompletableText(
                                        text = task.title,
                                        done = task.done,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val detail = listOfNotNull(
                                        task.dueDate?.formatShort(),
                                        projectTitles[task.projectId],
                                    ).joinToString(" · ")
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun AgendaBucket.labelRes(): Int = when (this) {
    AgendaBucket.OVERDUE -> R.string.agenda_overdue
    AgendaBucket.TODAY -> R.string.agenda_today
    AgendaBucket.TOMORROW -> R.string.agenda_tomorrow
    AgendaBucket.THIS_WEEK -> R.string.agenda_this_week
    AgendaBucket.LATER -> R.string.agenda_later
}
