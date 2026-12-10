package ar.matias.listmaster.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DescubrimientoTest {
    @Test
    fun `solo las redes privadas se recorren, sin repetir`() {
        assertEquals(
            listOf("192.168.1.", "10.0.0.", "172.20.5."),
            Descubrimiento.subredes(listOf("192.168.1.37", "192.168.1.40", "8.8.8.8", "10.0.0.9", "172.20.5.2", "172.40.1.1", "127.0.0.1")),
        )
    }

    @Test
    fun `reconoce la respuesta de salud de Segundo Cerebro`() {
        assertTrue(Descubrimiento.esServidor("""{"ok":true,"app":"segundo-cerebro","equipo":"PC","notas":696}"""))
        assertFalse(Descubrimiento.esServidor("""{"ok":true}"""))
        assertFalse(Descubrimiento.esServidor("""{"ok":true,"app":"otra-cosa"}"""))
        assertFalse(Descubrimiento.esServidor("<html>"))
    }
}
