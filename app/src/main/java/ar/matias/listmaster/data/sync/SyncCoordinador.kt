package ar.matias.listmaster.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/**
 * Decide cuándo sincronizar. Sólo mientras la app está a la vista y la conexión está
 * activa: al abrirla, poco después de cada cambio local y cada tanto. Nunca dos rondas
 * a la vez. Con la conexión apagada no hace nada (y no toca la red).
 */
@OptIn(FlowPreview::class)
class SyncCoordinador(
    private val scope: CoroutineScope,
    private val ronda: suspend () -> ResultadoSync,
    private val activa: StateFlow<Boolean>,
    private val cambios: Flow<Unit>,
    private val alTerminar: (ResultadoSync) -> Unit,
    private val pausaTrasCambioMs: Long = 3_000,
    private val intervaloMs: Long = 60_000,
) {
    private val cerrojo = Mutex()
    private val _sincronizando = MutableStateFlow(false)
    val sincronizando: StateFlow<Boolean> = _sincronizando.asStateFlow()
    private var vigilando: Job? = null

    fun alIniciar() {
        if (vigilando != null) return
        vigilando = scope.launch {
            launch {
                activa.collectLatest { encendida ->
                    if (!encendida) return@collectLatest
                    ahora()
                    while (true) {
                        delay(intervaloMs)
                        ahora()
                    }
                }
            }
            launch {
                activa.collectLatest { encendida ->
                    if (encendida) cambios.debounce(pausaTrasCambioMs).collect { ahora() }
                }
            }
        }
    }

    fun alDetener() {
        vigilando?.cancel()
        vigilando = null
    }

    /** Una ronda ya, si la conexión está activa y no hay otra corriendo. */
    suspend fun ahora(): ResultadoSync {
        if (!activa.value) return ResultadoSync(ok = false, error = "La conexión está apagada")
        if (!cerrojo.tryLock()) return ResultadoSync(ok = false, error = "Ya hay una sincronización en curso")
        _sincronizando.value = true
        try {
            val resultado = try {
                ronda()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ResultadoSync(ok = false, error = e.message ?: e.javaClass.simpleName)
            }
            alTerminar(resultado)
            return resultado
        } finally {
            _sincronizando.value = false
            cerrojo.unlock()
        }
    }
}
