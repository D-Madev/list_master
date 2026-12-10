package ar.matias.listmaster.data.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.matias.listmaster.data.local.ListMasterDatabase
import ar.matias.listmaster.data.local.ProjectEntity
import ar.matias.listmaster.data.local.TaskEntity
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Dos celulares (Room real) sincronizando a través de un Segundo Cerebro de verdad.
 * Se salta salvo que exista LM_SERVIDOR (ej. `http://127.0.0.1:8420`); LM_TOKEN opcional.
 * Todo lo que crea lo borra con lápidas al final.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SyncServidorRealMotorTest {
    private class Celular(url: String, token: String?) {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(), ListMasterDatabase::class.java,
        ).allowMainThreadQueries().build()
        private var rev = 0
        val motor = SyncMotor(SyncAlmacen(db, PrefsFalsas()), SyncApiHttp(url, token),
            { java.time.Instant.now().toString() }, { rev }, { rev = it })
        fun sync() = runBlocking { motor.sincronizar() }
    }

    @Test
    fun `dos celulares convergen a traves del servidor real y el borrado en cascada llega`() {
        val url = System.getenv("LM_SERVIDOR")
        assumeTrue("define LM_SERVIDOR para correr esta prueba", !url.isNullOrBlank())
        val a = Celular(url!!, System.getenv("LM_TOKEN"))
        val b = Celular(url, System.getenv("LM_TOKEN"))
        val p = "prueba-" + UUID.randomUUID()
        val t = "prueba-" + UUID.randomUUID()
        val viejo = "2026-12-10T10:00:00Z"
        try {
            runBlocking {
                a.db.projectDao().upsert(ProjectEntity(p, "Desde A", "Activo", null, "Alta", viejo, viejo, "🔥", "obj"))
                a.db.taskDao().upsert(TaskEntity(t, "Tarea", true, p, "2026-12-24", viejo, viejo, "d", "Media", "Casa", null))
            }
            assertTrue(a.sync().also { assertTrue(it.error, it.ok) }.subidas >= 2)
            assertTrue(b.sync().ok)
            runBlocking {
                assertEquals("Desde A", b.db.projectDao().getById(p)!!.title)
                assertEquals("Casa", b.db.taskDao().getById(t)!!.location)
                assertEquals(true, b.db.taskDao().getById(t)!!.done)
            }

            // B edita (fecha de ahora, más nueva que todo) y A lo recibe.
            val ahora = java.time.Instant.now().toString()
            runBlocking { b.db.projectDao().upsert(b.db.projectDao().getById(p)!!.copy(title = "Editado en B", updatedAt = ahora)) }
            assertTrue(b.sync().ok)
            assertTrue(a.sync().ok)
            assertEquals("Editado en B", runBlocking { a.db.projectDao().getById(p)!!.title })

            // A borra el proyecto (Room borra la tarea en cascada) y B ve las dos lápidas.
            runBlocking { a.db.projectDao().delete(p) }
            assertTrue(a.sync().ok)
            assertTrue(b.sync().ok)
            runBlocking {
                assertNull(b.db.projectDao().getById(p))
                assertNull(b.db.taskDao().getById(t))
            }
            // Y no resucita: otra ronda en cada uno y siguen sin existir.
            a.sync(); b.sync()
            runBlocking { assertNull(a.db.projectDao().getById(p)); assertNull(b.db.projectDao().getById(p)) }
        } finally {
            // Por si algo falló a mitad de camino: el servidor no debe quedar con basura.
            runBlocking { a.db.projectDao().delete(p) }
            a.sync()
            a.db.close(); b.db.close()
        }
    }
}
