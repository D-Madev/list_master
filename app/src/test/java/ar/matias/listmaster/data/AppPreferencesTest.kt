package ar.matias.listmaster.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.matias.listmaster.domain.model.ProjectFilter
import ar.matias.listmaster.domain.model.ProjectStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AppPreferencesTest {
    private lateinit var contexto: Context

    @Before
    fun limpiar() {
        contexto = ApplicationProvider.getApplicationContext()
        contexto.getSharedPreferences("list_master_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `por defecto la conexion esta apagada y no hay nada para sincronizar`() {
        val prefs = AppPreferences(contexto)
        assertEquals(Conexion(), prefs.conexion.value)
        assertFalse(prefs.conexion.value.activa)
        assertTrue(prefs.leer().isEmpty())
    }

    @Test
    fun `la url se normaliza`() {
        assertEquals("http://192.168.1.20:8420", AppPreferences.normalizarUrl("192.168.1.20"))
        assertEquals("http://pc:9000", AppPreferences.normalizarUrl("http://pc:9000/"))
        // «El Segundo Cerebro de este celular» no es una dirección de red: queda como está.
        assertEquals("app://segundocerebro", AppPreferences.normalizarUrl(" app://segundocerebro/ "))
        assertEquals("https://pc.ejemplo.ar", AppPreferences.normalizarUrl(" https://pc.ejemplo.ar/ "))
        assertEquals("", AppPreferences.normalizarUrl("  "))
    }

    @Test
    fun `la configuracion de conexion se guarda y sobrevive a reabrir`() {
        val prefs = AppPreferences(contexto)
        prefs.configurarConexion("192.168.1.20", " secreto ")
        prefs.activarConexion(true)
        prefs.guardarEstadoSync(7, "2026-12-10T10:00:00Z", null)
        val otra = AppPreferences(contexto).conexion.value
        assertEquals(Conexion(true, "http://192.168.1.20:8420", "secreto", 7, "2026-12-10T10:00:00Z", null), otra)
    }

    @Test
    fun `reiniciar la sincronizacion pone rev en cero`() {
        val prefs = AppPreferences(contexto)
        prefs.guardarEstadoSync(9, "2026-12-10T10:00:00Z", "algo")
        prefs.reiniciarSync()
        assertEquals(0, prefs.conexion.value.rev)
        assertEquals(null, prefs.conexion.value.ultimaSync)
    }

    @Test
    fun `escribir una clave sincronizable actualiza el estado y se vuelve a leer igual`() {
        val prefs = AppPreferences(contexto)
        prefs.escribir("show_done_tasks", "true")
        assertTrue(prefs.showDoneTasks.value)
        assertEquals("true", prefs.leer()["show_done_tasks"])
    }

    @Test
    fun `por defecto la portada del proyecto se ve`() {
        val prefs = AppPreferences(contexto)
        assertTrue(prefs.showProjectCover.value)
        prefs.setShowProjectCover(false)
        assertFalse(prefs.showProjectCover.value)
        assertFalse(AppPreferences(contexto).showProjectCover.value)
        assertEquals("false", prefs.leer()["show_project_cover"])
        prefs.escribir("show_project_cover", "true")
        assertTrue(prefs.showProjectCover.value)
    }

    @Test
    fun `un filtro viaja como lista ordenada y actualiza el filtro`() {
        val prefs = AppPreferences(contexto)
        prefs.escribir("filter_statuses", "[\"Pausa\"]")
        assertEquals(setOf(ProjectStatus.PAUSED), prefs.projectFilter.value.statuses)
        assertEquals("[\"Pausa\"]", prefs.leer()["filter_statuses"])
    }

    @Test
    fun `el tema no es sincronizable`() {
        val prefs = AppPreferences(contexto)
        prefs.setThemeMode(ThemeMode.DARK)
        assertFalse(prefs.leer().containsKey("theme_mode"))
        prefs.escribir("theme_mode", "LIGHT")
        assertEquals(ThemeMode.DARK, prefs.themeMode.value)
    }
}
