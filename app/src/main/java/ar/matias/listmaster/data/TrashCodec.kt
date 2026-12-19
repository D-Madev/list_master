package ar.matias.listmaster.data

import ar.matias.listmaster.domain.model.ListItem
import ar.matias.listmaster.domain.model.Priority
import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.ProjectStatus
import ar.matias.listmaster.domain.model.Task
import ar.matias.listmaster.domain.model.TaskList
import ar.matias.listmaster.domain.model.TaskState
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.Instant
import java.time.LocalDate

/**
 * Copias JSON que guarda la papelera. El formato es exactamente el mismo que
 * usa la PWA (`payload.task`, `payload.projects`, …) para que una tarea
 * eliminada en el celular se pueda ver y restaurar desde la sesión web, y al
 * revés.
 */
internal object TrashCodec {

    data class ProjectPayload(
        val rootId: String?,
        val projects: List<Project>,
        val tasks: List<Task>,
        val linkedListIds: List<String>,
    )

    data class ListPayload(
        val rootId: String?,
        val lists: List<TaskList>,
    )

    data class ItemPayload(
        val listId: String,
        val item: ListItem,
    )

    fun task(task: Task): String =
        JsonObject().apply { add("task", taskJson(task)) }.toString()

    fun project(
        rootId: String,
        projects: List<Project>,
        tasks: List<Task>,
        linkedListIds: List<String>,
    ): String {
        val root = JsonObject()
        root.addProperty("rootId", rootId)
        root.add("projects", JsonArray().apply { projects.forEach { add(projectJson(it)) } })
        root.add("tasks", JsonArray().apply { tasks.forEach { add(taskJson(it)) } })
        root.add("linkedListIds", JsonArray().apply { linkedListIds.forEach { add(it) } })
        return root.toString()
    }

    fun list(rootId: String, lists: List<TaskList>): String {
        val root = JsonObject()
        root.addProperty("rootId", rootId)
        root.add("lists", JsonArray().apply { lists.forEach { add(listJson(it)) } })
        return root.toString()
    }

    fun item(listId: String, item: ListItem): String =
        JsonObject().apply {
            addProperty("listId", listId)
            add("item", itemJson(item))
        }.toString()

    fun readTask(payload: String): Task {
        val root = parse(payload)
        val task = root.getAsJsonObject("task") ?: throw IllegalArgumentException(
            "La tarea guardada está dañada.",
        )
        return taskFromJson(task)
    }

    fun readProject(payload: String): ProjectPayload {
        val root = parse(payload)
        val projects = root.array("projects").map { projectFromJson(it.asObject("proyecto")) }
        if (projects.isEmpty()) throw IllegalArgumentException("El proyecto guardado está dañado.")
        val tasks = root.array("tasks").map { taskFromJson(it.asObject("tarea")) }
        val linked = root.array("linkedListIds").mapNotNull {
            if (it.isJsonPrimitive && it.asJsonPrimitive.isString) it.asString else null
        }
        return ProjectPayload(
            rootId = root.optionalString("rootId"),
            projects = projects,
            tasks = tasks,
            linkedListIds = linked,
        )
    }

    fun readList(payload: String): ListPayload {
        val root = parse(payload)
        val lists = root.array("lists").map { listFromJson(it.asObject("lista")) }
        if (lists.isEmpty()) throw IllegalArgumentException("La lista guardada está dañada.")
        return ListPayload(rootId = root.optionalString("rootId"), lists = lists)
    }

    fun readItem(payload: String): ItemPayload {
        val root = parse(payload)
        val listId = root.optionalString("listId")
            ?: throw IllegalArgumentException("El ítem guardado está dañado.")
        val item = root.getAsJsonObject("item")?.let { itemFromJson(it) }
            ?: throw IllegalArgumentException("El ítem guardado está dañado.")
        return ItemPayload(listId = listId, item = item)
    }

    // Escritura

    private fun projectJson(project: Project): JsonObject = JsonObject().apply {
        addProperty("id", project.id)
        addProperty("title", project.title)
        addProperty("status", project.status.storedValue)
        addProperty("parentId", project.parentId)
        addProperty("priority", project.priority?.storedValue)
        addProperty("createdAt", project.createdAt.toString())
        addProperty("updatedAt", project.updatedAt.toString())
        addProperty("icon", project.icon)
        addProperty("description", project.description)
        addProperty("cover", project.cover)
    }

    private fun taskJson(task: Task): JsonObject = JsonObject().apply {
        addProperty("id", task.id)
        addProperty("title", task.title)
        addProperty("done", task.done)
        addProperty("projectId", task.projectId)
        addProperty("dueDate", task.dueDate?.toString())
        addProperty("createdAt", task.createdAt.toString())
        addProperty("updatedAt", task.updatedAt.toString())
        addProperty("description", task.description)
        addProperty("priority", task.priority?.storedValue)
        addProperty("location", task.location)
        addProperty("dependsOn", task.dependsOn)
        addProperty("state", task.state.storedValue)
        addProperty("dependsOnProject", task.dependsOnProject)
        addProperty("dependsOnList", task.dependsOnList)
    }

    private fun listJson(list: TaskList): JsonObject = JsonObject().apply {
        addProperty("id", list.id)
        addProperty("title", list.title)
        addProperty("projectId", list.projectId)
        addProperty("parentId", list.parentId)
        addProperty("position", list.position)
        addProperty("createdAt", list.createdAt.toString())
        addProperty("updatedAt", list.updatedAt.toString())
        add("items", JsonArray().apply { list.items.forEach { add(itemJson(it)) } })
    }

    private fun itemJson(item: ListItem): JsonObject = JsonObject().apply {
        addProperty("id", item.id)
        addProperty("title", item.title)
        addProperty("done", item.done)
        addProperty("position", item.position)
    }

    // Lectura

    private fun projectFromJson(obj: JsonObject): Project = Project(
        id = obj.requiredString("id", "proyecto"),
        title = obj.requiredString("title", "proyecto"),
        status = ProjectStatus.fromStored(obj.requiredString("status", "proyecto"))
            ?: throw IllegalArgumentException("Un proyecto guardado tiene un estado inválido."),
        parentId = obj.optionalString("parentId"),
        priority = obj.optionalString("priority")?.let { value ->
            Priority.fromStored(value)
                ?: throw IllegalArgumentException("Un proyecto guardado tiene una prioridad inválida.")
        },
        createdAt = obj.requiredInstant("createdAt", "proyecto"),
        updatedAt = obj.optionalInstant("updatedAt") ?: obj.requiredInstant("createdAt", "proyecto"),
        icon = obj.optionalString("icon"),
        description = obj.optionalString("description").orEmpty(),
        cover = obj.optionalString("cover"),
    )

    private fun taskFromJson(obj: JsonObject): Task = Task(
        id = obj.requiredString("id", "tarea"),
        title = obj.requiredString("title", "tarea"),
        done = obj.optionalBoolean("done") ?: false,
        projectId = obj.requiredString("projectId", "tarea"),
        dueDate = obj.optionalString("dueDate")?.let { raw ->
            runCatching { LocalDate.parse(raw) }.getOrNull()
        },
        createdAt = obj.requiredInstant("createdAt", "tarea"),
        updatedAt = obj.optionalInstant("updatedAt") ?: obj.requiredInstant("createdAt", "tarea"),
        description = obj.optionalString("description").orEmpty(),
        priority = obj.optionalString("priority")?.let { value ->
            Priority.fromStored(value)
                ?: throw IllegalArgumentException("Una tarea guardada tiene una prioridad inválida.")
        },
        location = obj.optionalString("location").orEmpty(),
        dependsOn = obj.optionalString("dependsOn"),
        state = TaskState.fromStored(obj.optionalString("state")) ?: TaskState.PENDING,
        dependsOnProject = obj.optionalString("dependsOnProject"),
        dependsOnList = obj.optionalString("dependsOnList"),
    )

    private fun listFromJson(obj: JsonObject): TaskList = TaskList(
        id = obj.requiredString("id", "lista"),
        title = obj.requiredString("title", "lista"),
        projectId = obj.optionalString("projectId"),
        parentId = obj.optionalString("parentId"),
        position = obj.optionalInt("position") ?: 0,
        createdAt = obj.requiredInstant("createdAt", "lista"),
        updatedAt = obj.optionalInstant("updatedAt") ?: obj.requiredInstant("createdAt", "lista"),
        items = obj.array("items").map { itemFromJson(it.asObject("ítem")) },
    )

    private fun itemFromJson(obj: JsonObject): ListItem = ListItem(
        id = obj.requiredString("id", "ítem"),
        title = obj.requiredString("title", "ítem"),
        done = obj.optionalBoolean("done") ?: false,
        position = obj.optionalInt("position") ?: 0,
    )

    // Ayudas

    private fun parse(payload: String): JsonObject = try {
        JsonParser.parseString(payload).asJsonObject
    } catch (error: Exception) {
        throw IllegalArgumentException("El elemento guardado está dañado.", error)
    }

    private fun JsonObject.array(name: String): List<JsonElement> {
        val element = get(name) ?: return emptyList()
        if (!element.isJsonArray) return emptyList()
        return element.asJsonArray.toList()
    }

    private fun JsonElement.asObject(label: String): JsonObject {
        if (!isJsonObject) throw IllegalArgumentException("Un $label guardado está dañado.")
        return asJsonObject
    }

    private fun JsonObject.requiredString(name: String, label: String): String =
        optionalString(name)?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("A un $label guardado le falta «$name».")

    private fun JsonObject.optionalString(name: String): String? {
        val element = get(name) ?: return null
        if (element.isJsonNull || !element.isJsonPrimitive || !element.asJsonPrimitive.isString) {
            return null
        }
        return element.asString
    }

    private fun JsonObject.optionalBoolean(name: String): Boolean? {
        val element = get(name) ?: return null
        if (element.isJsonNull || !element.isJsonPrimitive || !element.asJsonPrimitive.isBoolean) {
            return null
        }
        return element.asBoolean
    }

    private fun JsonObject.optionalInt(name: String): Int? {
        val element = get(name) ?: return null
        if (element.isJsonNull || !element.isJsonPrimitive || !element.asJsonPrimitive.isNumber) {
            return null
        }
        return element.asInt
    }

    private fun JsonObject.requiredInstant(name: String, label: String): Instant =
        optionalInstant(name) ?: throw IllegalArgumentException(
            "A un $label guardado le falta «$name».",
        )

    private fun JsonObject.optionalInstant(name: String): Instant? {
        val raw = optionalString(name) ?: return null
        return runCatching { Instant.parse(raw) }.getOrNull()
    }
}
