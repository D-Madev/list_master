package ar.matias.listmaster.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "projects",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("parent_id")],
)
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val status: String,
    @ColumnInfo(name = "parent_id") val parentId: String?,
    val priority: String?,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    val icon: String? = null,
    val description: String? = null,
    val cover: String? = null,
)

@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("project_id")],
)
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val done: Boolean,
    @ColumnInfo(name = "project_id") val projectId: String,
    @ColumnInfo(name = "due_date") val dueDate: String?,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    val description: String? = null,
    val priority: String? = null,
    val location: String? = null,
    @ColumnInfo(name = "depends_on") val dependsOn: String? = null,
    @ColumnInfo(name = "state", defaultValue = "'pendiente'") val state: String = "pendiente",
    @ColumnInfo(name = "depends_on_project") val dependsOnProject: String? = null,
    @ColumnInfo(name = "depends_on_list") val dependsOnList: String? = null,
)

@Entity(
    tableName = "lists",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = ListEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("project_id"), Index("parent_id")],
)
data class ListEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "project_id") val projectId: String?,
    @ColumnInfo(name = "parent_id") val parentId: String? = null,
    val position: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
)

@Entity(
    tableName = "list_items",
    foreignKeys = [
        ForeignKey(
            entity = ListEntity::class,
            parentColumns = ["id"],
            childColumns = ["list_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["list_id", "position"])],
)
data class ListItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "list_id") val listId: String,
    val title: String,
    val done: Boolean,
    val position: Int,
    /** Cuándo se tocó por última vez. Lo usa la sincronización con Segundo Cerebro. */
    @ColumnInfo(name = "updated_at") val updatedAt: String = "",
)

/**
 * Papelera. No tiene claves foráneas a propósito: guarda una copia JSON de lo
 * eliminado y debe sobrevivir aunque el proyecto o la lista ya no existan.
 */
@Entity(tableName = "trash")
data class TrashEntryEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val title: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String,
    val payload: String,
)

/**
 * Foto de cada fila en la última sincronización con Segundo Cerebro: un hash de su
 * contenido. Comparando contra ella se sabe qué cambió o se borró sin tener que
 * avisar desde cada lugar donde la app escribe. Vacía mientras no se conecta.
 */
@Entity(tableName = "sync_foto", primaryKeys = ["tabla", "id"])
data class SyncFotoEntity(
    val tabla: String,
    val id: String,
    val hash: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
)
