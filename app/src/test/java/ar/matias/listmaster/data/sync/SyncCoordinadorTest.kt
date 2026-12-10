package ar.matias.listmaster.data.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncCoordinadorTest {
    private class Contexto(activa: Boolean) {
        val activa = MutableStateFlow(activa)
        val cambios = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
        var rondas = 0
        var enCurso = 0
        var maximoEnParalelo = 0
        var duracionMs = 0L
        var resultado = ResultadoSync(ok = true)
        val terminadas = mutableListOf<ResultadoSync>()
    }

    private fun kotlinx.coroutines.test.TestScope.coordinador(c: Contexto) = SyncCoordinador(
        scope = backgroundScope,
        ronda = {
            c.rondas++
            c.enCurso++
            c.maximoEnParalelo = maxOf(c.maximoEnParalelo, c.enCurso)
            if (c.duracionMs > 0) delay(c.duracionMs)
            c.enCurso--
            c.resultado
        },
        activa = c.activa,
        cambios = c.cambios,
        alTerminar = { c.terminadas += it },
    )

    @Test
    fun `no hace nada si la conexion esta apagada`() = runTest {
        val c = Contexto(activa = false)
        val coordinador = coordinador(c)
        coordinador.alIniciar()
        c.cambios.tryEmit(Unit)
        advanceTimeBy(10 * 60_000L)
        assertEquals(0, c.rondas)
        assertFalse(coordinador.ahora().ok)
        assertEquals(0, c.rondas)
    }

    @Test
    fun `sincroniza al iniciar y despues cada intervalo`() = runTest {
        val c = Contexto(activa = true)
        coordinador(c).alIniciar()
        runCurrent()
        assertEquals(1, c.rondas)
        advanceTimeBy(60_001L)
        assertEquals(2, c.rondas)
    }

    @Test
    fun `varios cambios seguidos hacen una sola ronda`() = runTest {
        val c = Contexto(activa = true)
        coordinador(c).alIniciar()
        runCurrent()
        repeat(5) { c.cambios.tryEmit(Unit); advanceTimeBy(200) }
        advanceTimeBy(3_100)
        assertEquals(2, c.rondas)  // la del arranque y una por la tanda de cambios
    }

    @Test
    fun `no solapa rondas`() = runTest {
        val c = Contexto(activa = true).also { it.duracionMs = 10_000 }
        val coordinador = coordinador(c)
        val primera = async { coordinador.ahora() }
        runCurrent()
        val segunda = coordinador.ahora()
        assertFalse(segunda.ok)
        assertEquals("Ya hay una sincronización en curso", segunda.error)
        advanceUntilIdle()
        assertTrue(primera.await().ok)
        assertEquals(1, c.rondas)
        assertEquals(1, c.maximoEnParalelo)
    }

    @Test
    fun `un error queda registrado y no se propaga`() = runTest {
        val c = Contexto(activa = true).also { it.resultado = ResultadoSync(ok = false, error = "sin conexión con la PC") }
        val coordinador = coordinador(c)
        val r = coordinador.ahora()
        assertFalse(r.ok)
        assertEquals(listOf("sin conexión con la PC"), c.terminadas.map { it.error })
        assertFalse(coordinador.sincronizando.value)
    }

    @Test
    fun `al detener deja de sincronizar`() = runTest {
        val c = Contexto(activa = true)
        val coordinador = coordinador(c)
        coordinador.alIniciar()
        runCurrent()
        coordinador.alDetener()
        c.cambios.tryEmit(Unit)
        advanceTimeBy(5 * 60_000L)
        assertEquals(1, c.rondas)
    }

    @Test
    fun `al encender la conexion sincroniza enseguida`() = runTest {
        val c = Contexto(activa = false)
        coordinador(c).alIniciar()
        runCurrent()
        assertEquals(0, c.rondas)
        c.activa.value = true
        runCurrent()
        assertEquals(1, c.rondas)
    }
}
