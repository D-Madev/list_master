package ar.matias.listmaster.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY created_at ASC, id ASC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY created_at ASC, id ASC")
    suspend fun getAll(): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getById(id: String): ProjectEntity?

    @Upsert
    suspend fun upsert(project: ProjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(projects: List<ProjectEntity>)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM projects")
    suspend fun deleteAll()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY created_at ASC, id ASC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY created_at ASC, id ASC")
    suspend fun getAll(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: String): TaskEntity?

    @Upsert
    suspend fun upsert(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<TaskEntity>)

    @Query("UPDATE tasks SET done = :done, updated_at = :updatedAt WHERE id = :id")
    suspend fun setDone(id: String, done: Boolean, updatedAt: String)

    /** Al borrar una tarea, las que dependían de ella vuelven a estar libres. */
    @Query("UPDATE tasks SET depends_on = NULL, updated_at = :updatedAt WHERE depends_on = :id")
    suspend fun clearDependents(id: String, updatedAt: String)

    /** Limpia dependencias huérfanas que hayan quedado por borrados en cascada. */
    @Query("UPDATE tasks SET depends_on = NULL WHERE depends_on NOT IN (SELECT id FROM tasks)")
    suspend fun clearOrphanDependencies()

    @Query("UPDATE tasks SET depends_on_project = NULL WHERE depends_on_project NOT IN (SELECT id FROM projects)")
    suspend fun clearOrphanProjectDependencies()

    @Query("UPDATE tasks SET depends_on_list = NULL WHERE depends_on_list NOT IN (SELECT id FROM lists)")
    suspend fun clearOrphanListDependencies()

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()
}

@Dao
interface ListDao {
    @Query("SELECT * FROM lists ORDER BY created_at ASC, id ASC")
    fun observeAll(): Flow<List<ListEntity>>

    @Query("SELECT * FROM lists ORDER BY created_at ASC, id ASC")
    suspend fun getAll(): List<ListEntity>

    @Query("SELECT * FROM lists WHERE id = :id")
    suspend fun getById(id: String): ListEntity?

    @Upsert
    suspend fun upsert(list: ListEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(lists: List<ListEntity>)

    @Query("UPDATE lists SET position = :position WHERE id = :id")
    suspend fun updatePosition(id: String, position: Int)

    @Query("DELETE FROM lists WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM lists")
    suspend fun deleteAll()
}

@Dao
interface ListItemDao {
    @Query("SELECT * FROM list_items ORDER BY list_id ASC, position ASC, id ASC")
    fun observeAll(): Flow<List<ListItemEntity>>

    @Query("SELECT * FROM list_items ORDER BY list_id ASC, position ASC, id ASC")
    suspend fun getAll(): List<ListItemEntity>

    @Query("SELECT * FROM list_items WHERE id = :id")
    suspend fun getById(id: String): ListItemEntity?

    @Upsert
    suspend fun upsert(item: ListItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ListItemEntity>)

    @Query("UPDATE list_items SET done = :done WHERE id = :id")
    suspend fun setDone(id: String, done: Boolean)

    @Query("UPDATE list_items SET title = :title WHERE id = :id")
    suspend fun setTitle(id: String, title: String)

    @Query("UPDATE list_items SET position = :position WHERE id = :id")
    suspend fun updatePosition(id: String, position: Int)

    @Query("UPDATE list_items SET list_id = :listId, position = :position WHERE id = :id")
    suspend fun moveToList(id: String, listId: String, position: Int)

    @Query("DELETE FROM list_items WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM list_items")
    suspend fun deleteAll()
}

@Dao
interface TrashDao {
    @Query("SELECT * FROM trash ORDER BY deleted_at DESC, id ASC")
    fun observeAll(): Flow<List<TrashEntryEntity>>

    @Query("SELECT * FROM trash ORDER BY deleted_at DESC, id ASC")
    suspend fun getAll(): List<TrashEntryEntity>

    @Query("SELECT * FROM trash WHERE id = :id")
    suspend fun getById(id: String): TrashEntryEntity?

    @Upsert
    suspend fun upsert(entry: TrashEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<TrashEntryEntity>)

    @Query("DELETE FROM trash WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM trash WHERE deleted_at < :cutoff")
    suspend fun deleteOlderThan(cutoff: String)

    @Query("DELETE FROM trash")
    suspend fun deleteAll()
}

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_foto")
    suspend fun todas(): List<SyncFotoEntity>

    @Upsert
    suspend fun guardar(fotos: List<SyncFotoEntity>)

    @Query("DELETE FROM sync_foto WHERE tabla = :tabla AND id = :id")
    suspend fun borrar(tabla: String, id: String)

    @Query("DELETE FROM sync_foto")
    suspend fun borrarTodas()
}
