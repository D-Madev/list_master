package ar.matias.listmaster.data

import ar.matias.listmaster.data.local.ListEntity
import ar.matias.listmaster.data.local.ListItemEntity
import ar.matias.listmaster.data.local.ProjectEntity
import ar.matias.listmaster.data.local.TaskEntity
import ar.matias.listmaster.data.local.TrashEntryEntity
import ar.matias.listmaster.domain.model.ListItem
import ar.matias.listmaster.domain.model.Priority
import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.ProjectStatus
import ar.matias.listmaster.domain.model.Task
import ar.matias.listmaster.domain.model.TaskState
import ar.matias.listmaster.domain.model.TaskList
import ar.matias.listmaster.domain.model.TrashEntry
import ar.matias.listmaster.domain.model.TrashKind
import java.time.Instant
import java.time.LocalDate

fun ProjectEntity.toDomain(): Project? {
    val projectStatus = ProjectStatus.fromStored(status) ?: return null
    return Project(
        id = id,
        title = title,
        status = projectStatus,
        parentId = parentId,
        priority = priority?.let(Priority::fromStored),
        createdAt = Instant.parse(createdAt),
        updatedAt = Instant.parse(updatedAt),
        icon = icon,
        description = description.orEmpty(),
        cover = cover,
    )
}

fun Project.toEntity(): ProjectEntity = ProjectEntity(
    id = id,
    title = title,
    status = status.storedValue,
    parentId = parentId,
    priority = priority?.storedValue,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
    icon = icon,
    description = description.ifEmpty { null },
    cover = cover,
)

fun TaskEntity.toDomain(): Task = Task(
    id = id,
    title = title,
    done = done,
    projectId = projectId,
    dueDate = dueDate?.let(LocalDate::parse),
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt),
    description = description.orEmpty(),
    priority = priority?.let(Priority::fromStored),
    location = location.orEmpty(),
    dependsOn = dependsOn,
    state = TaskState.fromStored(state) ?: TaskState.PENDING,
    dependsOnProject = dependsOnProject,
    dependsOnList = dependsOnList,
)

fun Task.toEntity(): TaskEntity = TaskEntity(
    id = id,
    title = title,
    done = done,
    projectId = projectId,
    dueDate = dueDate?.toString(),
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
    description = description.ifEmpty { null },
    priority = priority?.storedValue,
    location = location.ifEmpty { null },
    dependsOn = dependsOn,
    state = state.storedValue,
    dependsOnProject = dependsOnProject,
    dependsOnList = dependsOnList,
)

fun ListEntity.toDomain(items: List<ListItemEntity>): TaskList = TaskList(
    id = id,
    title = title,
    projectId = projectId,
    parentId = parentId,
    position = position,
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt),
    items = items
        .sortedWith(compareBy({ it.position }, { it.id }))
        .map { it.toDomain() },
)

fun TaskList.toEntity(): ListEntity = ListEntity(
    id = id,
    title = title,
    projectId = projectId,
    parentId = parentId,
    position = position,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
)

fun ListItemEntity.toDomain(): ListItem = ListItem(
    id = id,
    title = title,
    done = done,
    position = position,
)

fun ListItem.toEntity(listId: String): ListItemEntity = ListItemEntity(
    id = id,
    listId = listId,
    title = title,
    done = done,
    position = position,
)

fun TrashEntryEntity.toDomain(): TrashEntry = TrashEntry(
    id = id,
    kind = TrashKind.fromStored(kind) ?: TrashKind.TASK,
    title = title,
    deletedAt = Instant.parse(deletedAt),
    payload = payload,
)

fun TrashEntry.toEntity(): TrashEntryEntity = TrashEntryEntity(
    id = id,
    kind = kind.storedValue,
    title = title,
    deletedAt = deletedAt.toString(),
    payload = payload,
)
