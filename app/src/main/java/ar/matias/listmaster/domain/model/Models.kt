package ar.matias.listmaster.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

const val MAX_TITLE_LENGTH = 120
const val MAX_ITEM_TITLE_LENGTH = 200
const val MAX_SUBPROJECT_DEPTH = 3
const val MAX_SUBLIST_DEPTH = 3
const val MAX_ICON_LENGTH = 32
const val MAX_DESCRIPTION_LENGTH = 2000
const val MAX_LOCATION_LENGTH = 200
/** Tamaño máximo de la portada ya codificada como data URI (base64). */
const val MAX_COVER_LENGTH = 1_500_000

enum class ProjectStatus(val storedValue: String) {
    ACTIVE("Activo"),
    PAUSED("Pausa"),
    POSTPONED("Postergado"),
    DONE("Terminado"),
    CANCELLED("Cancelado"),
    ;

    val isClosed: Boolean get() = this == DONE || this == CANCELLED

    companion object {
        fun fromStored(value: String): ProjectStatus? =
            entries.firstOrNull { it.storedValue == value }
    }
}

enum class Priority(val storedValue: String) {
    HIGH("Alta"),
    MEDIUM("Media"),
    LOW("Baja"),
    ;

    companion object {
        fun fromStored(value: String): Priority? =
            entries.firstOrNull { it.storedValue == value }
    }
}

enum class TaskState(val storedValue: String) {
    PENDING("pendiente"),
    IN_PROGRESS("en_curso"),
    PAUSED("en_pausa"),
    ;

    companion object {
        fun fromStored(value: String?): TaskState? =
            entries.firstOrNull { it.storedValue == value }
    }
}

/** Orden de los proyectos: Alta, Media, Baja y al final los que no tienen prioridad. */
val Priority?.sortRank: Int
    get() = when (this) {
        Priority.HIGH -> 0
        Priority.MEDIUM -> 1
        Priority.LOW -> 2
        null -> 3
    }

data class Project(
    val id: String,
    val title: String,
    val status: ProjectStatus,
    val parentId: String?,
    val priority: Priority?,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** Clave de un ícono incluido ("star", "bolt"…) o un emoji. Null = predeterminado. */
    val icon: String? = null,
    /** Para qué existe el proyecto: su objetivo, en texto libre. Opcional. */
    val description: String = "",
    /** Imagen de portada como data URI (`data:image/jpeg;base64,…`). Null = sin portada. */
    val cover: String? = null,
)

data class Task(
    val id: String,
    val title: String,
    val done: Boolean,
    val projectId: String,
    val dueDate: LocalDate?,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** Texto libre que solo se ve al abrir la tarea. */
    val description: String = "",
    /** Solo se ve y se edita al abrir la tarea; define el orden dentro del proyecto. */
    val priority: Priority? = null,
    /** Dónde hay que hacerla: casa, oficina, una dirección. Opcional. */
    val location: String = "",
    /**
     * Id de otra tarea que tiene que estar hecha antes. Puede ser de cualquier
     * proyecto o lista; no se permiten ciclos. Null = sin dependencia.
     */
    val dependsOn: String? = null,
    /** Estado de ejecución (pendiente, en curso, en pausa). "Hecha" sigue siendo [done]. */
    val state: TaskState = TaskState.PENDING,
    /** Proyecto que debe estar Terminado para habilitar esta tarea. */
    val dependsOnProject: String? = null,
    /** Lista cuyos ítems deben estar todos hechos para habilitar esta tarea. */
    val dependsOnList: String? = null,
)

/** Alta primero, después Media, Baja y sin prioridad; a igual prioridad, la más antigua. */
val TaskOrder: Comparator<Task> =
    compareBy<Task>({ it.priority.sortRank }, { it.createdAt }, { it.id })

data class TaskList(
    val id: String,
    val title: String,
    val projectId: String?,
    val parentId: String? = null,
    val position: Int = 0,
    val createdAt: Instant,
    val updatedAt: Instant,
    val items: List<ListItem>,
)

data class ListItem(
    val id: String,
    val title: String,
    val done: Boolean,
    val position: Int,
)

/** Todo lo que la app guarda y exporta. */
data class AppData(
    val projects: List<Project>,
    val tasks: List<Task>,
    val lists: List<TaskList>,
    /** Elementos eliminados que todavía se pueden recuperar. */
    val trash: List<TrashEntry> = emptyList(),
) {
    companion object {
        val EMPTY = AppData(emptyList(), emptyList(), emptyList())
    }
}

/** Días que un elemento eliminado queda recuperable. */
const val TRASH_RETENTION_DAYS = 30L
const val MAX_TRASH_ENTRIES = 100

enum class TrashKind(val storedValue: String) {
    TASK("task"),
    PROJECT("project"),
    LIST("list"),
    ITEM("item"),
    ;

    companion object {
        fun fromStored(value: String): TrashKind? = entries.firstOrNull { it.storedValue == value }
    }
}

/**
 * Elemento en la papelera. [payload] es el JSON con la copia completa de lo
 * eliminado; se guarda tal cual para poder restaurarlo sin tocar lo que sigue
 * en la base. Es el mismo formato que usa la PWA, así la sesión web y el
 * respaldo se entienden entre plataformas.
 */
data class TrashEntry(
    val id: String,
    val kind: TrashKind,
    val title: String,
    val deletedAt: Instant,
    val payload: String,
) {
    fun daysLeft(now: Instant = Instant.now()): Long {
        val expires = deletedAt.plus(TRASH_RETENTION_DAYS, ChronoUnit.DAYS)
        val millis = java.time.Duration.between(now, expires).toMillis()
        return if (millis <= 0) 0 else (millis + 86_399_999) / 86_400_000
    }

    fun isExpired(now: Instant = Instant.now()): Boolean = daysLeft(now) <= 0
}
