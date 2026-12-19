package ar.matias.listmaster.data.sync

import androidx.room.withTransaction
import ar.matias.listmaster.data.local.ListEntity
import ar.matias.listmaster.data.local.ListItemEntity
import ar.matias.listmaster.data.local.ListMasterDatabase
import ar.matias.listmaster.data.local.ProjectEntity
import ar.matias.listmaster.data.local.SyncFotoEntity
import ar.matias.listmaster.data.local.TaskEntity
import ar.matias.listmaster.data.local.TrashEntryEntity

/** Las preferencias que viajan: sólo las que el usuario ya cambió alguna vez. */
interface PreferenciasSync {
    /** Clave → valor serializado como texto, sólo de las claves sincronizables que están definidas. */
    fun leer(): Map<String, String>

    fun escribir(clave: String, valor: String)
}

object Tablas {
    const val PROYECTOS = "proyectos"
    const val TAREAS = "tareas"
    const val LISTAS = "listas"
    const val ITEMS = "items"
    const val PAPELERA = "papelera"
    const val PREFERENCIAS = "preferencias"
}

/** Lee la base Room como filas de sincronización y aplica lo que llega del servidor. */
class SyncAlmacen(
    private val db: ListMasterDatabase,
    private val preferencias: PreferenciasSync,
) {
    suspend fun leerLocales(): List<FilaSync> {
        val filas = mutableListOf<FilaSync>()
        db.projectDao().getAll().mapTo(filas) {
            FilaSync(Tablas.PROYECTOS, it.id, it.updatedAt, false, linkedMapOf(
                "title" to it.title, "status" to it.status, "parent_id" to it.parentId,
                "priority" to it.priority, "created_at" to it.createdAt,
                "icon" to it.icon, "description" to it.description, "cover" to it.cover,
            ))
        }
        db.taskDao().getAll().mapTo(filas) {
            FilaSync(Tablas.TAREAS, it.id, it.updatedAt, false, linkedMapOf(
                "title" to it.title, "done" to it.done, "project_id" to it.projectId,
                "due_date" to it.dueDate, "created_at" to it.createdAt,
                "description" to it.description, "priority" to it.priority,
                "location" to it.location, "depends_on" to it.dependsOn,
                "state" to it.state, "depends_on_project" to it.dependsOnProject,
                "depends_on_list" to it.dependsOnList,
            ))
        }
        db.listDao().getAll().mapTo(filas) {
            FilaSync(Tablas.LISTAS, it.id, it.updatedAt, false, linkedMapOf(
                "title" to it.title, "project_id" to it.projectId, "parent_id" to it.parentId,
                "position" to it.position, "created_at" to it.createdAt,
            ))
        }
        db.listItemDao().getAll().mapTo(filas) {
            FilaSync(Tablas.ITEMS, it.id, it.updatedAt, false, linkedMapOf(
                "list_id" to it.listId, "title" to it.title, "done" to it.done,
                "position" to it.position,
            ))
        }
        db.trashDao().getAll().mapTo(filas) {
            FilaSync(Tablas.PAPELERA, it.id, it.deletedAt, false, linkedMapOf(
                "kind" to it.kind, "title" to it.title, "deleted_at" to it.deletedAt,
                "payload" to it.payload,
            ))
        }
        preferencias.leer().forEach { (clave, valor) ->
            filas += FilaSync(Tablas.PREFERENCIAS, clave, "", false, linkedMapOf("valor" to valor))
        }
        return filas
    }

    suspend fun fotos(): Map<Clave, Foto> =
        db.syncDao().todas().associate { (it.tabla to it.id) to Foto(it.hash, it.updatedAt) }

    suspend fun guardarFotos(nuevas: List<Pair<Clave, Foto>>, olvidar: List<Clave>) {
        db.withTransaction {
            db.syncDao().guardar(nuevas.map { (k, f) -> SyncFotoEntity(k.first, k.second, f.hash, f.updatedAt) })
            olvidar.forEach { db.syncDao().borrar(it.first, it.second) }
        }
    }

    suspend fun borrarFotos() = db.syncDao().borrarTodas()

    /**
     * Aplica lo que llegó, todo o nada. Sólo `upsert` (con REPLACE las claves foráneas en
     * cascada borrarían los hijos) y los padres antes que los hijos.
     */
    suspend fun aplicar(filas: List<FilaSync>) {
        if (filas.isEmpty()) return
        db.withTransaction {
            val vivas = filas.filter { !it.deleted }
            val borradas = filas.filter { it.deleted }

            padresPrimero(vivas.filter { it.tabla == Tablas.PROYECTOS }, "parent_id").forEach {
                db.projectDao().upsert(ProjectEntity(
                    id = it.id, title = texto(it, "title") ?: "", status = texto(it, "status") ?: "",
                    parentId = texto(it, "parent_id"), priority = texto(it, "priority"),
                    createdAt = texto(it, "created_at") ?: it.updatedAt, updatedAt = it.updatedAt,
                    icon = texto(it, "icon"), description = texto(it, "description"),
                    cover = texto(it, "cover"),
                ))
            }
            vivas.filter { it.tabla == Tablas.TAREAS }.forEach {
                db.taskDao().upsert(TaskEntity(
                    id = it.id, title = texto(it, "title") ?: "", done = booleano(it, "done"),
                    projectId = texto(it, "project_id") ?: "", dueDate = texto(it, "due_date"),
                    createdAt = texto(it, "created_at") ?: it.updatedAt, updatedAt = it.updatedAt,
                    description = texto(it, "description"), priority = texto(it, "priority"),
                    location = texto(it, "location"), dependsOn = texto(it, "depends_on"),
                    state = texto(it, "state") ?: "pendiente",
                    dependsOnProject = texto(it, "depends_on_project"),
                    dependsOnList = texto(it, "depends_on_list"),
                ))
            }
            padresPrimero(vivas.filter { it.tabla == Tablas.LISTAS }, "parent_id").forEach {
                db.listDao().upsert(ListEntity(
                    id = it.id, title = texto(it, "title") ?: "", projectId = texto(it, "project_id"),
                    parentId = texto(it, "parent_id"), position = entero(it, "position"),
                    createdAt = texto(it, "created_at") ?: it.updatedAt, updatedAt = it.updatedAt,
                ))
            }
            vivas.filter { it.tabla == Tablas.ITEMS }.forEach {
                db.listItemDao().upsert(ListItemEntity(
                    id = it.id, listId = texto(it, "list_id") ?: "", title = texto(it, "title") ?: "",
                    done = booleano(it, "done"), position = entero(it, "position"),
                    updatedAt = it.updatedAt,
                ))
            }
            vivas.filter { it.tabla == Tablas.PAPELERA }.forEach {
                db.trashDao().upsert(TrashEntryEntity(
                    id = it.id, kind = texto(it, "kind") ?: "", title = texto(it, "title") ?: "",
                    deletedAt = texto(it, "deleted_at") ?: it.updatedAt, payload = texto(it, "payload") ?: "",
                ))
            }
            vivas.filter { it.tabla == Tablas.PREFERENCIAS }.forEach {
                texto(it, "valor")?.let { valor -> preferencias.escribir(it.id, valor) }
            }

            // Los borrados al final: borrar un padre arrastra a sus hijos (CASCADE), que el
            // servidor también manda como lápidas.
            borradas.filter { it.tabla == Tablas.ITEMS }.forEach { db.listItemDao().delete(it.id) }
            borradas.filter { it.tabla == Tablas.LISTAS }.forEach { db.listDao().delete(it.id) }
            borradas.filter { it.tabla == Tablas.TAREAS }.forEach { db.taskDao().delete(it.id) }
            borradas.filter { it.tabla == Tablas.PROYECTOS }.forEach { db.projectDao().delete(it.id) }
            borradas.filter { it.tabla == Tablas.PAPELERA }.forEach { db.trashDao().delete(it.id) }
        }
    }

    private fun padresPrimero(filas: List<FilaSync>, columnaPadre: String): List<FilaSync> {
        val ids = filas.map { it.id }.toSet()
        val salida = mutableListOf<FilaSync>()
        val puestos = HashSet<String>()
        var pendientes = filas
        while (pendientes.isNotEmpty()) {
            val (listas, esperan) = pendientes.partition {
                val padre = texto(it, columnaPadre)
                padre == null || padre !in ids || padre in puestos
            }
            if (listas.isEmpty()) {  // ciclo imposible: se aplican igual y que falle la base
                salida += esperan
                break
            }
            salida += listas
            puestos += listas.map { it.id }
            pendientes = esperan
        }
        return salida
    }

    private fun texto(fila: FilaSync, columna: String): String? = fila.datos[columna] as? String
    private fun booleano(fila: FilaSync, columna: String): Boolean = fila.datos[columna] as? Boolean ?: false
    private fun entero(fila: FilaSync, columna: String): Int = (fila.datos[columna] as? Number)?.toInt() ?: 0
}
