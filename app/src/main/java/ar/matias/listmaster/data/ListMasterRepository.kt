package ar.matias.listmaster.data

import androidx.room.withTransaction
import ar.matias.listmaster.data.local.ListItemEntity
import ar.matias.listmaster.data.local.ListMasterDatabase
import ar.matias.listmaster.domain.ListTree
import ar.matias.listmaster.domain.ProjectTree
import ar.matias.listmaster.domain.TaskDependencies
import ar.matias.listmaster.domain.Validation
import ar.matias.listmaster.domain.model.AppData
import ar.matias.listmaster.domain.model.ListItem
import ar.matias.listmaster.domain.model.MAX_SUBLIST_DEPTH
import ar.matias.listmaster.domain.model.MAX_SUBPROJECT_DEPTH
import ar.matias.listmaster.domain.model.Priority
import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.ProjectStatus
import ar.matias.listmaster.domain.model.MAX_TRASH_ENTRIES
import ar.matias.listmaster.domain.model.TRASH_RETENTION_DAYS
import ar.matias.listmaster.domain.model.Task
import ar.matias.listmaster.domain.model.TaskList
import ar.matias.listmaster.domain.model.TaskState
import ar.matias.listmaster.domain.model.TrashEntry
import ar.matias.listmaster.domain.model.TrashKind
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class ListMasterRepository(
    private val db: ListMasterDatabase,
    private val now: () -> Instant = { Instant.now().truncatedTo(ChronoUnit.MILLIS) },
) {
    private val projectDao = db.projectDao()
    private val taskDao = db.taskDao()
    private val listDao = db.listDao()
    private val itemDao = db.listItemDao()
    private val trashDao = db.trashDao()

    fun observeData(): Flow<AppData> = combine(
        projectDao.observeAll(),
        taskDao.observeAll(),
        listDao.observeAll(),
        itemDao.observeAll(),
        trashDao.observeAll(),
    ) { projects, tasks, lists, items, trash ->
        val itemsByList = items.groupBy { it.listId }
        val domainProjects = projects.mapNotNull { it.toDomain() }
        val domainLists = lists.map { it.toDomain(itemsByList[it.id].orEmpty()) }
        AppData(
            projects = domainProjects,
            tasks = TaskDependencies.clearMissing(
                tasks.map { it.toDomain() },
                domainProjects,
                domainLists,
            ),
            lists = domainLists,
            trash = trash.map { it.toDomain() },
        )
    }

    suspend fun snapshot(): AppData {
        val itemsByList = itemDao.getAll().groupBy { it.listId }
        val projects = projectDao.getAll().mapNotNull { it.toDomain() }
        val lists = listDao.getAll().map { it.toDomain(itemsByList[it.id].orEmpty()) }
        return AppData(
            projects = projects,
            tasks = TaskDependencies.clearMissing(
                taskDao.getAll().map { it.toDomain() },
                projects,
                lists,
            ),
            lists = lists,
            trash = trashDao.getAll().map { it.toDomain() },
        )
    }

    // Proyectos

    suspend fun createProject(
        title: String,
        parentId: String? = null,
        status: ProjectStatus = ProjectStatus.ACTIVE,
        priority: Priority? = null,
        icon: String? = null,
        description: String = "",
        cover: String? = null,
    ): String {
        val clean = Validation.title(title)
        val cleanDescription = Validation.description(description)
        val cleanCover = Validation.cover(cover)
        if (parentId != null) {
            val projects = projectDao.getAll().mapNotNull { it.toDomain() }
            val depth = ProjectTree.depthOf(parentId, projects)
            require(depth in 0 until MAX_SUBPROJECT_DEPTH) {
                "No se pueden anidar más de tres niveles de subproyectos."
            }
        }

        val timestamp = now()
        val id = UUID.randomUUID().toString()
        projectDao.upsert(
            Project(
                id = id,
                title = clean,
                status = status,
                parentId = parentId,
                priority = priority,
                createdAt = timestamp,
                updatedAt = timestamp,
                icon = Validation.icon(icon),
                description = cleanDescription,
                cover = cleanCover,
            ).toEntity(),
        )
        return id
    }

    suspend fun updateProject(
        id: String,
        title: String,
        status: ProjectStatus,
        priority: Priority?,
        icon: String? = null,
        description: String = "",
        cover: String? = null,
    ) {
        val existing = projectDao.getById(id) ?: throw IllegalArgumentException("El proyecto ya no existe.")
        val clean = Validation.title(title)
        val cleanDescription = Validation.description(description)
        val cleanCover = Validation.cover(cover)
        projectDao.upsert(
            existing.copy(
                title = clean,
                status = status.storedValue,
                priority = priority?.storedValue,
                updatedAt = now().toString(),
                icon = Validation.icon(icon),
                description = cleanDescription,
                cover = cleanCover,
            ),
        )
    }

    suspend fun setProjectStatus(id: String, status: ProjectStatus) {
        val existing = projectDao.getById(id) ?: return
        projectDao.upsert(existing.copy(status = status.storedValue, updatedAt = now().toString()))
    }

    suspend fun setProjectPriority(id: String, priority: Priority?) {
        val existing = projectDao.getById(id) ?: return
        projectDao.upsert(
            existing.copy(priority = priority?.storedValue, updatedAt = now().toString()),
        )
    }

    /**
     * Cambia el padre de un proyecto. newParentId null convierte el proyecto en
     * raíz independiente. Permite mover entre árboles y asignar padre a proyectos
     * que eran raíz.
     */
    suspend fun moveProject(id: String, newParentId: String?) {
        val projects = projectDao.getAll().mapNotNull { it.toDomain() }
        val project = projects.firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("El proyecto ya no existe.")
        if (project.parentId == newParentId) return
        if (newParentId != null) {
            require(ProjectTree.validParents(id, projects).any { it.id == newParentId }) {
                "Ese proyecto no puede ser el nuevo padre."
            }
        }
        val existing = projectDao.getById(id) ?: return
        projectDao.upsert(existing.copy(parentId = newParentId, updatedAt = now().toString()))
    }

    /** Devuelve el id de la papelera (para deshacer), o null si no había nada que borrar. */
    suspend fun deleteProject(id: String): String? {
        val projects = projectDao.getAll().mapNotNull { it.toDomain() }
        val project = projects.firstOrNull { it.id == id } ?: return null
        val ids = ProjectTree.subtreeIds(id, projects)
        val savedProjects = projects.filter { it.id in ids }
        val savedTasks = taskDao.getAll().map { it.toDomain() }.filter { it.projectId in ids }
        val linkedListIds = listDao.getAll()
            .filter { it.projectId != null && it.projectId in ids }
            .map { it.id }
        val trashId = pushTrash(
            TrashKind.PROJECT,
            project.title,
            TrashCodec.project(id, savedProjects, savedTasks, linkedListIds),
        )
        projectDao.delete(id)
        // El borrado en cascada se lleva las tareas del proyecto: las
        // dependencias de tareas de otros proyectos quedarían apuntando a la nada.
        taskDao.clearOrphanDependencies()
        taskDao.clearOrphanProjectDependencies()
        taskDao.clearOrphanListDependencies()
        return trashId
    }

    // Tareas

    suspend fun createTask(
        projectId: String,
        title: String,
        dueDate: LocalDate?,
        description: String = "",
        priority: Priority? = null,
        location: String = "",
        dependsOn: String? = null,
        state: TaskState = TaskState.PENDING,
        dependsOnProject: String? = null,
        dependsOnList: String? = null,
    ): String {
        val clean = Validation.title(title)
        val cleanDescription = Validation.description(description)
        val cleanLocation = Validation.location(location)
        require(projectDao.getById(projectId) != null) { "El proyecto ya no existe." }
        if (dependsOn != null) {
            require(taskDao.getById(dependsOn) != null) {
                "La tarea de la que depende ya no existe."
            }
        }
        if (dependsOnProject != null) {
            require(projectDao.getById(dependsOnProject) != null) {
                "El proyecto del que depende ya no existe."
            }
        }
        if (dependsOnList != null) {
            require(listDao.getById(dependsOnList) != null) {
                "La lista de la que depende ya no existe."
            }
        }
        val timestamp = now()
        val id = UUID.randomUUID().toString()
        taskDao.upsert(
            Task(
                id = id,
                title = clean,
                done = false,
                projectId = projectId,
                dueDate = dueDate,
                createdAt = timestamp,
                updatedAt = timestamp,
                description = cleanDescription,
                priority = priority,
                location = cleanLocation,
                dependsOn = dependsOn,
                state = state,
                dependsOnProject = dependsOnProject,
                dependsOnList = dependsOnList,
            ).toEntity(),
        )
        return id
    }

    suspend fun setTaskDone(id: String, done: Boolean) {
        val existing = taskDao.getById(id) ?: return
        if (done) {
            val projects = projectDao.getAll().mapNotNull { it.toDomain() }
            val itemsByList = itemDao.getAll().groupBy { it.listId }
            val lists = listDao.getAll().map { it.toDomain(itemsByList[it.id].orEmpty()) }
            val blocking = TaskDependencies.blockedBy(
                existing.toDomain(),
                taskDao.getAll().map { it.toDomain() },
                projects,
                lists,
            )
            if (blocking != null) {
                throw IllegalArgumentException(blocking.message())
            }
        }
        taskDao.setDone(id, done, now().toString())
    }

    suspend fun updateTask(
        id: String,
        title: String,
        dueDate: LocalDate?,
        description: String = "",
        priority: Priority? = null,
        newProjectId: String? = null,
        location: String = "",
        dependsOn: String? = null,
        state: TaskState = TaskState.PENDING,
        dependsOnProject: String? = null,
        dependsOnList: String? = null,
    ) {
        val existing = taskDao.getById(id) ?: throw IllegalArgumentException("La tarea ya no existe.")
        if (newProjectId != null && newProjectId != existing.projectId) {
            require(projectDao.getById(newProjectId) != null) { "El proyecto ya no existe." }
        }
        if (dependsOn != null) {
            require(taskDao.getById(dependsOn) != null) {
                "La tarea de la que depende ya no existe."
            }
            val tasks = taskDao.getAll().map { it.toDomain() }
            require(!TaskDependencies.wouldCreateCycle(id, dependsOn, tasks)) {
                "Una tarea no puede depender de sí misma ni crear un círculo."
            }
        }
        if (dependsOnProject != null) {
            require(projectDao.getById(dependsOnProject) != null) {
                "El proyecto del que depende ya no existe."
            }
        }
        if (dependsOnList != null) {
            require(listDao.getById(dependsOnList) != null) {
                "La lista de la que depende ya no existe."
            }
        }
        val clean = Validation.title(title)
        val cleanDescription = Validation.description(description)
        val cleanLocation = Validation.location(location)
        taskDao.upsert(
            existing.copy(
                title = clean,
                dueDate = dueDate?.toString(),
                description = cleanDescription.ifEmpty { null },
                priority = priority?.storedValue,
                projectId = newProjectId ?: existing.projectId,
                location = cleanLocation.ifEmpty { null },
                dependsOn = dependsOn,
                state = state.storedValue,
                dependsOnProject = dependsOnProject,
                dependsOnList = dependsOnList,
                updatedAt = now().toString(),
            ),
        )
    }

    suspend fun deleteTask(id: String): String? {
        val entity = taskDao.getById(id) ?: return null
        val task = entity.toDomain()
        val trashId = pushTrash(TrashKind.TASK, task.title, TrashCodec.task(task))
        taskDao.delete(id)
        taskDao.clearDependents(id, now().toString())
        return trashId
    }

    // Listas

    suspend fun createList(title: String, projectId: String?, parentId: String? = null): String {
        val clean = Validation.title(title)
        if (projectId != null) {
            require(projectDao.getById(projectId) != null) { "El proyecto ya no existe." }
        }
        if (parentId != null) {
            val lists = listDao.getAll().map { it.toDomain(emptyList()) }
            val depth = ListTree.depthOf(parentId, lists)
            require(depth in 0 until MAX_SUBLIST_DEPTH) {
                "No se pueden anidar más de tres niveles de listas."
            }
        }
        val timestamp = now()
        val id = UUID.randomUUID().toString()
        listDao.upsert(
            TaskList(
                id = id,
                title = clean,
                projectId = projectId,
                parentId = parentId,
                position = nextChildPosition(parentId),
                createdAt = timestamp,
                updatedAt = timestamp,
                items = emptyList(),
            ).toEntity(),
        )
        return id
    }

    /**
     * Próxima posición para un hijo (ítem o sublista) de [ownerId]: items y
     * sublistas de una misma lista comparten el mismo espacio de posiciones,
     * para poder intercalarlos al arrastrar. Con [ownerId] null es una lista
     * raíz y solo compite con otras raíces.
     */
    private suspend fun nextChildPosition(ownerId: String?): Int {
        val siblingListsMax = listDao.getAll()
            .filter { it.parentId == ownerId }
            .maxOfOrNull { it.position } ?: -1
        val siblingItemsMax = if (ownerId != null) {
            itemDao.getAll().filter { it.listId == ownerId }.maxOfOrNull { it.position } ?: -1
        } else {
            -1
        }
        return maxOf(siblingListsMax, siblingItemsMax) + 1
    }

    /**
     * Reordena los hijos pendientes de una lista: sus ítems y sus sublistas
     * comparten el mismo orden, así que [orderedPendingIds] puede mezclar
     * ambos tipos de id. Los ítems hechos no se arrastran y conservan su
     * lugar: se permutan solo los pendientes en los espacios libres.
     */
    suspend fun reorderListChildren(ownerId: String, orderedPendingIds: List<String>) {
        val allItems = itemDao.getAll().filter { it.listId == ownerId }
        val allSublists = listDao.getAll().filter { it.parentId == ownerId }
        val baseline = (allItems.map { it.id to it.position } + allSublists.map { it.id to it.position })
            .sortedWith(compareBy({ it.second }, { it.first }))
            .map { it.first }
        val draggable = allItems.filter { !it.done }.map { it.id } + allSublists.map { it.id }
        val ordered = ListTree.mergeReorder(baseline, draggable, orderedPendingIds)
        db.withTransaction {
            ordered.forEachIndexed { index, id ->
                if (allItems.any { it.id == id }) {
                    itemDao.updatePosition(id, index)
                } else if (allSublists.any { it.id == id }) {
                    listDao.updatePosition(id, index)
                }
            }
        }
    }

    /**
     * Mueve un ítem al final de otra lista. Es lo que pasa al arrastrarlo sobre
     * una sublista (o de vuelta sobre otra lista) en el detalle.
     */
    suspend fun moveItemToList(itemId: String, targetListId: String) {
        val item = itemDao.getById(itemId)
            ?: throw IllegalArgumentException("Ese ítem ya no existe.")
        if (item.listId == targetListId) return
        require(listDao.getById(targetListId) != null) { "La lista destino ya no existe." }
        val position = nextChildPosition(targetListId)
        db.withTransaction {
            itemDao.moveToList(itemId, targetListId, position)
        }
        touchList(item.listId)
        touchList(targetListId)
    }

    suspend fun updateList(id: String, title: String, projectId: String?) {
        val existing = listDao.getById(id) ?: throw IllegalArgumentException("La lista ya no existe.")
        val clean = Validation.title(title)
        if (projectId != null) {
            require(projectDao.getById(projectId) != null) { "El proyecto ya no existe." }
        }
        listDao.upsert(
            existing.copy(
                title = clean,
                projectId = projectId,
                updatedAt = now().toString(),
            ),
        )
    }

    /** Cambia el padre de una lista. newParentId null la convierte en raíz independiente. */
    suspend fun moveList(id: String, newParentId: String?) {
        val lists = listDao.getAll().map { it.toDomain(emptyList()) }
        val list = lists.firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("La lista ya no existe.")
        if (list.parentId == newParentId) return
        if (newParentId != null) {
            require(ListTree.validParents(id, lists).any { it.id == newParentId }) {
                "Esa lista no puede ser la nueva lista padre."
            }
        }
        val existing = listDao.getById(id) ?: return
        listDao.upsert(existing.copy(parentId = newParentId, updatedAt = now().toString()))
    }

    suspend fun deleteList(id: String): String? {
        val itemsByList = itemDao.getAll().groupBy { it.listId }
        val lists = listDao.getAll().map { it.toDomain(itemsByList[it.id].orEmpty()) }
        val list = lists.firstOrNull { it.id == id } ?: return null
        val ids = ListTree.subtreeIds(id, lists)
        val saved = lists.filter { it.id in ids }
        val trashId = pushTrash(TrashKind.LIST, list.title, TrashCodec.list(id, saved))
        listDao.delete(id)
        taskDao.clearOrphanListDependencies()
        return trashId
    }

    // Ítems de lista

    suspend fun addListItem(listId: String, title: String): String {
        val clean = Validation.itemTitle(title)
        require(listDao.getById(listId) != null) { "La lista ya no existe." }
        val position = nextChildPosition(listId)
        val id = UUID.randomUUID().toString()
        itemDao.upsert(
            ListItem(
                id = id,
                title = clean,
                done = false,
                position = position,
            ).toEntity(listId),
        )
        touchList(listId)
        return id
    }

    suspend fun setListItemDone(id: String, done: Boolean) {
        val item = itemDao.getById(id) ?: return
        itemDao.setDone(id, done)
        touchList(item.listId)
    }

    suspend fun updateListItemTitle(id: String, title: String) {
        val item = itemDao.getById(id) ?: return
        itemDao.setTitle(id, Validation.itemTitle(title))
        touchList(item.listId)
    }

    suspend fun deleteListItem(id: String): String? {
        val item = itemDao.getById(id) ?: return null
        val trashId = pushTrash(TrashKind.ITEM, item.title, TrashCodec.item(item.listId, item.toDomain()))
        itemDao.delete(id)
        touchList(item.listId)
        return trashId
    }

    private suspend fun touchList(listId: String) {
        val list = listDao.getById(listId) ?: return
        listDao.upsert(list.copy(updatedAt = now().toString()))
    }

    // Papelera

    suspend fun restoreTrashEntry(id: String) {
        val entry = trashDao.getById(id)?.toDomain() ?: return
        db.withTransaction {
            when (entry.kind) {
                TrashKind.TASK -> restoreTask(entry.payload)
                TrashKind.PROJECT -> restoreProject(entry.payload)
                TrashKind.LIST -> restoreList(entry.payload)
                TrashKind.ITEM -> restoreItem(entry.payload)
            }
            trashDao.delete(id)
        }
    }

    suspend fun deleteTrashEntry(id: String) {
        trashDao.delete(id)
    }

    suspend fun emptyTrash() {
        trashDao.deleteAll()
    }

    private suspend fun pushTrash(kind: TrashKind, title: String, payload: String): String {
        val entry = TrashEntry(
            id = UUID.randomUUID().toString(),
            kind = kind,
            title = title.ifBlank { "Sin título" },
            deletedAt = now(),
            payload = payload,
        )
        trashDao.upsert(entry.toEntity())
        pruneTrash()
        return entry.id
    }

    private suspend fun pruneTrash() {
        val cutoff = now().minus(TRASH_RETENTION_DAYS, ChronoUnit.DAYS)
        trashDao.deleteOlderThan(cutoff.toString())
        val all = trashDao.getAll()
        if (all.size > MAX_TRASH_ENTRIES) {
            all.drop(MAX_TRASH_ENTRIES).forEach { trashDao.delete(it.id) }
        }
    }

    private suspend fun usedIds(): MutableSet<String> {
        val used = mutableSetOf<String>()
        projectDao.getAll().forEach { used.add(it.id) }
        taskDao.getAll().forEach { used.add(it.id) }
        listDao.getAll().forEach { used.add(it.id) }
        itemDao.getAll().forEach { used.add(it.id) }
        return used
    }

    private fun nextTrashTaskId(original: String, used: MutableSet<String>): String {
        val id = if (original.isNotBlank() && original !in used) original else UUID.randomUUID().toString()
        used.add(id)
        return id
    }

    private suspend fun restoreTask(payload: String) {
        val saved = TrashCodec.readTask(payload)
        if (projectDao.getById(saved.projectId) == null) {
            throw IllegalArgumentException(
                "El proyecto de esa tarea ya no existe. Restaurá el proyecto primero.",
            )
        }
        val used = usedIds()
        val id = nextTrashTaskId(saved.id, used)
        val dependsOn = saved.dependsOn?.takeIf { taskDao.getById(it) != null }
        val dependsOnProject = saved.dependsOnProject?.takeIf { projectDao.getById(it) != null }
        val dependsOnList = saved.dependsOnList?.takeIf { listDao.getById(it) != null }
        taskDao.upsert(
            saved.copy(
                id = id,
                dependsOn = dependsOn,
                dependsOnProject = dependsOnProject,
                dependsOnList = dependsOnList,
                description = saved.description.ifEmpty { "" },
            ).toEntity(),
        )
    }

    private suspend fun restoreProject(payload: String) {
        val saved = TrashCodec.readProject(payload)
        val used = usedIds()
        val ids = mutableMapOf<String, String>()
        saved.projects.forEach { project ->
            ids[project.id] = nextTrashTaskId(project.id, used)
        }

        val restored = saved.projects.map { project ->
            val mappedParent = project.parentId?.let { parentId ->
                ids[parentId] ?: if (projectDao.getById(parentId) != null) parentId else null
            }
            project.copy(id = ids.getValue(project.id), parentId = mappedParent)
        }
        val byId = restored.associateBy { it.id }
        val ordered = restored.sortedBy { project ->
            var depth = 0
            var parentId = project.parentId
            while (parentId != null && parentId in byId) {
                depth++
                parentId = byId[parentId]?.parentId
            }
            depth
        }
        projectDao.insertAll(ordered.map { it.toEntity() })

        val taskIds = mutableMapOf<String, String>()
        saved.tasks.forEach { task -> taskIds[task.id] = nextTrashTaskId(task.id, used) }
        val restoredTasks = saved.tasks.mapNotNull { task ->
            val targetProjectId = ids[task.projectId] ?: task.projectId.takeIf {
                projectDao.getById(it) != null
            } ?: return@mapNotNull null
            val dependsOn = task.dependsOn?.let { dependency ->
                taskIds[dependency] ?: dependency.takeIf { taskDao.getById(it) != null }
            }
            val dependsOnProject = task.dependsOnProject?.let { dependency ->
                ids[dependency] ?: dependency.takeIf { projectDao.getById(it) != null }
            }
            val dependsOnList = task.dependsOnList?.takeIf { listDao.getById(it) != null }
            task.copy(
                id = taskIds.getValue(task.id),
                projectId = targetProjectId,
                dependsOn = dependsOn,
                dependsOnProject = dependsOnProject,
                dependsOnList = dependsOnList,
            )
        }
        taskDao.insertAll(restoredTasks.map { it.toEntity() })

        val rootId = saved.rootId?.let { ids[it] } ?: restored.firstOrNull()?.id
        if (rootId != null) {
            saved.linkedListIds.forEach { listId ->
                listDao.getById(listId)?.let { list ->
                    listDao.upsert(list.copy(projectId = rootId, updatedAt = now().toString()))
                }
            }
        }
        taskDao.clearOrphanDependencies()
        taskDao.clearOrphanProjectDependencies()
        taskDao.clearOrphanListDependencies()
    }

    private suspend fun restoreList(payload: String) {
        val saved = TrashCodec.readList(payload)
        val used = usedIds()
        val ids = mutableMapOf<String, String>()
        saved.lists.forEach { list -> ids[list.id] = nextTrashTaskId(list.id, used) }

        val restored = saved.lists.map { list ->
            val parentId = list.parentId?.let { parent ->
                ids[parent] ?: if (listDao.getById(parent) != null) parent else null
            }
            list.copy(
                id = ids.getValue(list.id),
                parentId = parentId,
                projectId = list.projectId?.takeIf { projectDao.getById(it) != null },
            )
        }
        val byId = restored.associateBy { it.id }
        val ordered = restored.sortedBy { list ->
            var depth = 0
            var parentId = list.parentId
            while (parentId != null && parentId in byId) {
                depth++
                parentId = byId[parentId]?.parentId
            }
            depth
        }
        listDao.insertAll(ordered.map { it.toEntity() })

        val items = mutableListOf<ar.matias.listmaster.data.local.ListItemEntity>()
        saved.lists.forEach { original ->
            val listId = ids.getValue(original.id)
            original.items.forEach { item ->
                val itemId = nextTrashTaskId(item.id, used)
                items.add(item.copy(id = itemId).toEntity(listId))
            }
        }
        if (items.isNotEmpty()) itemDao.insertAll(items)
    }

    private suspend fun restoreItem(payload: String) {
        val saved = TrashCodec.readItem(payload)
        if (listDao.getById(saved.listId) == null) {
            throw IllegalArgumentException("La lista de ese ítem ya no existe.")
        }
        val used = usedIds()
        val id = nextTrashTaskId(saved.item.id, used)
        val position = itemDao.getAll()
            .filter { it.listId == saved.listId }
            .maxOfOrNull { it.position }
            ?.plus(1) ?: 0
        itemDao.upsert(saved.item.copy(id = id, position = position).toEntity(saved.listId))
        touchList(saved.listId)
    }

    // Import

    /** Reemplaza todo el contenido en una sola transacción. */
    suspend fun replaceAll(data: AppData) {
        db.withTransaction {
            itemDao.deleteAll()
            listDao.deleteAll()
            taskDao.deleteAll()
            projectDao.deleteAll()
            trashDao.deleteAll()

            val orderedProjects = data.projects.sortedBy {
                ProjectTree.depthOf(it.id, data.projects).coerceAtLeast(0)
            }
            projectDao.insertAll(orderedProjects.map { it.toEntity() })
            taskDao.insertAll(
                TaskDependencies.clearMissing(data.tasks, data.projects, data.lists)
                    .map { it.toEntity() },
            )

            val orderedLists = data.lists.sortedBy {
                ListTree.depthOf(it.id, data.lists).coerceAtLeast(0)
            }
            listDao.insertAll(orderedLists.map { it.toEntity() })

            val items = data.lists.flatMap { list ->
                list.items.map { item ->
                    ListItemEntity(
                        id = item.id,
                        listId = list.id,
                        title = item.title,
                        done = item.done,
                        position = item.position,
                    )
                }
            }
            itemDao.insertAll(items)

            if (data.trash.isNotEmpty()) {
                trashDao.insertAll(data.trash.map { it.toEntity() })
            }
        }
    }
}
