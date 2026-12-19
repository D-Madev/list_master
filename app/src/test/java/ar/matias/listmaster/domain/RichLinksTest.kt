package ar.matias.listmaster.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichLinksTest {

    @Test
    fun `convierte el texto enlazado y la url suelta en links`() {
        val parts = RichLinks.parse("Mirá [la guía](https://ejemplo.com/guia) y https://ejemplo.com/x.")
        assertEquals(
            listOf(
                RichLinkPart("Mirá "),
                RichLinkPart("la guía", "https://ejemplo.com/guia"),
                RichLinkPart(" y "),
                RichLinkPart("https://ejemplo.com/x", "https://ejemplo.com/x"),
                RichLinkPart("."),
            ),
            parts,
        )
    }

    @Test
    fun `no inventa links con esquemas peligrosos y deja el texto tal cual`() {
        val parts = RichLinks.parse("Mal [click](javascript:alert(1)) y FTP ftp://host/archivo")
        assertTrue(parts.all { it.url == null })
        assertEquals("Mal [click](javascript:alert(1)) y FTP ftp://host/archivo", parts.joinToString("") { it.text })
        assertFalse(RichLinks.isSafeUrl("javascript:alert(1)"))
        assertFalse(RichLinks.isSafeUrl("data:text/html,hola"))
        assertTrue(RichLinks.isSafeUrl("https://ejemplo.com"))
    }

    @Test
    fun `conserva parentesis y signos del final`() {
        val parts = RichLinks.parse("(ver https://ejemplo.com/a(b))")
        assertEquals(RichLinkPart("(ver "), parts[0])
        assertEquals("https://ejemplo.com/a(b)", parts[1].url)
        assertEquals(RichLinkPart(")"), parts[2])

        val plain = RichLinks.parse("Sin links acá")
        assertEquals(listOf(RichLinkPart("Sin links acá")), plain)
        assertNull(plain.single().url)
        assertTrue(RichLinks.parse("").isEmpty())
    }

    @Test
    fun `el texto enlazado vacio usa la url como etiqueta`() {
        val parts = RichLinks.parse("[   ](https://ejemplo.com)")
        assertEquals(listOf(RichLinkPart("https://ejemplo.com", "https://ejemplo.com")), parts)
    }
}
