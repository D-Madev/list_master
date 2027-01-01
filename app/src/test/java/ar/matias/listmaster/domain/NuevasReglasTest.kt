package ar.matias.listmaster.domain

import ar.matias.listmaster.domain.model.Priority
import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.ProjectStatus
import ar.matias.listmaster.domain.model.Task
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NuevasReglasTest {
    private val base = Instant.parse("2027-01-01T12:00:00Z")
    private var tick = 0L
    private val hoy = LocalDate.of(2027, 1, 10)

    private fun proyecto(id: String, parent: String? = null, status: ProjectStatus = ProjectStatus.ACTIVE) =
        Project(id, id, status, parent, null, base.plusSeconds(tick++), base)

    private fun tarea(
        id: String,
        proyecto: String,
        due: LocalDate? = null,
        done: Boolean = false,
        prioridad: Priority? = null,
    ) = Task(id, id, done, proyecto, due, base.plusSeconds(tick++), base, priority = prioridad)

    // --- compartir ---------------------------------------------------------

    @Test
    fun `compartir ordena subproyectos primero y despues las tareas`() {
        val projects = listOf(proyecto("P"), proyecto("A", "P"), proyecto("B", "P", ProjectStatus.DONE))
        val tasks = listOf(
            tarea("suelta", "P", due = LocalDate.of(2027, 2, 5)),
            tarea("hecha", "P", done = true),
            tarea("urgente", "P", prioridad = Priority.HIGH),
            tarea("de A", "A"),
        )
        val texto = ProjectShare.text("P", projects, tasks)
        assertEquals(
            """
            P
            1. A
               1.1. [ ] de A
            2. B (Terminado)
            3. [ ] urgente
            4. [ ] suelta — vence 05/02/2027
            5. [x] hecha
            """.trimIndent(),
            texto,
        )
    }

    @Test
    fun `compartir un proyecto inexistente da vacio y uno sin nada solo el titulo`() {
        assertEquals("", ProjectShare.text("x", emptyList(), emptyList()))
        assertEquals("P", ProjectShare.text("P", listOf(proyecto("P")), emptyList()))
    }

    // --- agenda ------------------------------------------------------------

    @Test
    fun `la agenda agrupa por vencimiento y deja afuera sin fecha hechas y proyectos cerrados`() {
        val projects = listOf(proyecto("P"), proyecto("C", status = ProjectStatus.CANCELLED))
        val tasks = listOf(
            tarea("atrasada", "P", hoy.minusDays(2)),
            tarea("hoy", "P", hoy),
            tarea("manana", "P", hoy.plusDays(1)),
            tarea("semana", "P", hoy.plusDays(7)),
            tarea("luego", "P", hoy.plusDays(8)),
            tarea("sin fecha", "P"),
            tarea("hecha", "P", hoy, done = true),
            tarea("cancelada", "C", hoy),
        )
        val s = Agenda.sections(tasks, projects, hoy)
        assertEquals(
            listOf(AgendaBucket.OVERDUE, AgendaBucket.TODAY, AgendaBucket.TOMORROW, AgendaBucket.THIS_WEEK, AgendaBucket.LATER),
            s.map { it.bucket },
        )
        assertEquals(listOf("atrasada"), s[0].tasks.map { it.id })
        assertEquals(listOf("hoy"), s[1].tasks.map { it.id })
    }

    @Test
    fun `una tarea recien hecha sigue en la agenda mientras dura la animacion`() {
        val tasks = listOf(tarea("t", "P", hoy, done = true))
        assertTrue(Agenda.sections(tasks, listOf(proyecto("P")), hoy).isEmpty())
        assertEquals(1, Agenda.sections(tasks, listOf(proyecto("P")), hoy, setOf("t")).size)
    }

    // --- recordatorios -----------------------------------------------------

    @Test
    fun `el resumen cuenta atrasadas y de hoy`() {
        val tasks = listOf(tarea("a", "P", hoy.minusDays(1)), tarea("b", "P", hoy), tarea("c", "P", hoy.plusDays(3)))
        val r = Reminders.summary(tasks, listOf(proyecto("P")), hoy)
        assertEquals(2, r.total)
        assertFalse(r.isEmpty)
        assertTrue(Reminders.summary(emptyList(), emptyList(), hoy).isEmpty)
    }

    @Test
    fun `la proxima alarma es hoy si la hora no paso y mañana si ya paso`() {
        val zona = ZoneId.of("America/Argentina/Buenos_Aires")
        val temprano = ZonedDateTime.of(2027, 1, 10, 8, 0, 0, 0, zona)
        assertEquals(ZonedDateTime.of(2027, 1, 10, 9, 30, 0, 0, zona), Reminders.nextTrigger(temprano, 9, 30))
        val justo = ZonedDateTime.of(2027, 1, 10, 9, 30, 0, 0, zona)
        assertEquals(ZonedDateTime.of(2027, 1, 11, 9, 30, 0, 0, zona), Reminders.nextTrigger(justo, 9, 30))
    }

    @Test
    fun `el texto del aviso cuenta y lista las tareas`() {
        val soloHoy = Reminders.Summary(emptyList(), listOf(tarea("a", "P")))
        assertEquals("Hoy tenés 1 tarea", ReminderText.title(soloHoy))
        val ambas = Reminders.Summary(listOf(tarea("x", "P"), tarea("y", "P")), listOf(tarea("a", "P")))
        assertEquals("Hoy: 1 tarea · 2 atrasadas", ReminderText.title(ambas))
        assertEquals("2 tareas atrasadas", ReminderText.title(Reminders.Summary(ambas.overdue, emptyList())))
        val muchas = Reminders.Summary(emptyList(), (1..7).map { tarea("t$it", "P") })
        assertEquals(6, ReminderText.body(muchas).lines().size)
        assertTrue(ReminderText.body(muchas).endsWith("y 2 más"))
    }

    // --- tiempo relativo ---------------------------------------------------

    @Test
    fun `tiempo relativo`() {
        val ahora = Instant.parse("2027-01-10T12:00:00Z")
        assertEquals("hace un momento", RelativeTime.format(ahora.minusSeconds(10), ahora))
        assertEquals("hace 5 min", RelativeTime.format(ahora.minusSeconds(300), ahora))
        assertEquals("hace 3 h", RelativeTime.format(ahora.minusSeconds(3 * 3600L), ahora))
        assertEquals("hace 1 día", RelativeTime.format(ahora.minusSeconds(86_400L), ahora))
        assertEquals("hace 2 días", RelativeTime.format(ahora.minusSeconds(2 * 86_400L), ahora))
        assertNull(RelativeTime.formatIso("basura", ahora))
        assertNull(RelativeTime.formatIso(null, ahora))
    }

    // --- respaldo ----------------------------------------------------------

    @Test
    fun `el respaldo automatico toca tras 20 horas y conserva solo los ultimos propios`() {
        val ahora = Instant.parse("2027-01-10T12:00:00Z")
        assertTrue(BackupPolicy.isDue(null, ahora))
        assertFalse(BackupPolicy.isDue(ahora.minusSeconds(19 * 3600L), ahora))
        assertTrue(BackupPolicy.isDue(ahora.minusSeconds(21 * 3600L), ahora))

        val nombres = listOf(
            "list-master-auto-2027-01-01-0900.json",
            "list-master-auto-2027-01-03-0900.json",
            "list-master-auto-2027-01-02-0900.json",
            "list-master-2027-01-01.json", // exportado a mano: no se toca
            "notas.txt",
        )
        assertEquals(
            listOf("list-master-auto-2027-01-01-0900.json"),
            BackupPolicy.toDelete(nombres, keep = 2),
        )
        val zona = ZoneId.of("UTC")
        assertEquals(
            "list-master-auto-2027-01-10-0930.json",
            BackupPolicy.fileName(ZonedDateTime.of(2027, 1, 10, 9, 30, 0, 0, zona)),
        )
    }
}
