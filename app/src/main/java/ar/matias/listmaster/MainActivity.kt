package ar.matias.listmaster

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import ar.matias.listmaster.ui.ListMasterApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Se prende al tocar el aviso de recordatorio: la app abre directo la Agenda. */
    private val abrirAgenda = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        abrirAgenda.value = intent?.getBooleanExtra(EXTRA_OPEN_AGENDA, false) == true
        setContent {
            ListMasterApp(
                openAgenda = abrirAgenda.value,
                onAgendaOpened = { abrirAgenda.value = false },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_AGENDA, false)) abrirAgenda.value = true
    }

    // La sincronización con Segundo Cerebro (si el usuario la activó) sólo corre con la app a la vista.
    override fun onStart() {
        super.onStart()
        val app = application as ListMasterApplication
        app.sincronizador.alIniciar()
        app.appScope.launch { app.respaldoAutomatico.ejecutar() }
    }

    override fun onStop() {
        val app = application as ListMasterApplication
        app.sincronizador.alDetener()
        // Lo último que se tocó queda respaldado aunque la app se cierre enseguida.
        app.appScope.launch { app.respaldoAutomatico.ejecutar() }
        super.onStop()
    }

    companion object {
        const val EXTRA_OPEN_AGENDA = "abrir_agenda"
    }
}
