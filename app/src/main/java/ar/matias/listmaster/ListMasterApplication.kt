package ar.matias.listmaster

import android.app.Application
import ar.matias.listmaster.data.AppPreferences
import ar.matias.listmaster.data.ListMasterRepository
import ar.matias.listmaster.data.backup.RespaldoAutomatico
import ar.matias.listmaster.data.reminders.ReminderScheduler
import ar.matias.listmaster.data.local.ListMasterDatabase
import ar.matias.listmaster.data.remote.WebSession
import ar.matias.listmaster.data.sync.SyncAlmacen
import ar.matias.listmaster.data.sync.DIRECCION_LOCAL
import ar.matias.listmaster.data.sync.SyncApiHttp
import ar.matias.listmaster.data.sync.SyncApiLocal
import ar.matias.listmaster.data.sync.SyncCoordinador
import ar.matias.listmaster.data.sync.SyncMotor
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ListMasterApplication : Application() {

    val database: ListMasterDatabase by lazy {
        ListMasterDatabase.create(this)
    }

    val repository: ListMasterRepository by lazy {
        ListMasterRepository(database)
    }

    val preferences: AppPreferences by lazy {
        AppPreferences(this)
    }

    /** Trabajo que tiene que sobrevivir a la pantalla (p. ej. la copia al cerrar la app). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val respaldoAutomatico: RespaldoAutomatico by lazy {
        RespaldoAutomatico(this, repository, preferences)
    }

    override fun onCreate() {
        super.onCreate()
        // La alarma no sobrevive a todo (actualizar la app, forzar detención): se rearma al abrir.
        val r = preferences.recordatorios.value
        ReminderScheduler.sync(this, r.activos, r.minutos)
    }

    /** La sesión web vive en la app, no en una pantalla: sigue abierta aunque
     *  se navegue. */
    val webSession: WebSession by lazy {
        WebSession(this, repository)
    }

    /** Conexión opcional con Segundo Cerebro. Apagada por defecto: no se usa la red. */
    val syncAlmacen: SyncAlmacen by lazy { SyncAlmacen(database, preferences) }

    val sincronizador: SyncCoordinador by lazy {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ahora = { Instant.now().truncatedTo(ChronoUnit.MILLIS).toString() }
        SyncCoordinador(
            scope = scope,
            ronda = {
                val c = preferences.conexion.value
                SyncMotor(
                    almacen = syncAlmacen,
                    api = if (c.url == DIRECCION_LOCAL) SyncApiLocal(this@ListMasterApplication, c.token) else SyncApiHttp(c.url, c.token),
                    ahora = ahora,
                    revGuardado = { preferences.conexion.value.rev },
                    guardarRev = { rev ->
                        val actual = preferences.conexion.value
                        preferences.guardarEstadoSync(rev, actual.ultimaSync, actual.ultimoError)
                    },
                ).sincronizar()
            },
            activa = preferences.conexion
                .map { it.activa && it.url.isNotBlank() }
                .stateIn(scope, SharingStarted.Eagerly, false),
            cambios = repository.observeData().map { }.drop(1),
            alTerminar = { r ->
                val actual = preferences.conexion.value
                preferences.guardarEstadoSync(actual.rev, if (r.ok) ahora() else actual.ultimaSync, r.error)
            },
        )
    }
}
