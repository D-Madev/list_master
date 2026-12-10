package ar.matias.listmaster

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import ar.matias.listmaster.ui.ListMasterApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ListMasterApp()
        }
    }

    // La sincronización con Segundo Cerebro (si el usuario la activó) sólo corre con la app a la vista.
    override fun onStart() {
        super.onStart()
        (application as ListMasterApplication).sincronizador.alIniciar()
    }

    override fun onStop() {
        (application as ListMasterApplication).sincronizador.alDetener()
        super.onStop()
    }
}
