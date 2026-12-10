package ar.matias.listmaster.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AppSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun arrancaEnPendientesYPermiteCambiarDeSeccion() {
        composeRule.setContent {
            ListMasterApp()
        }

        composeRule.onNodeWithText("No tenés nada pendiente.").assertIsDisplayed()

        composeRule.onNodeWithText("Proyectos").performClick()
        composeRule.onNodeWithText("Mis Proyectos").assertIsDisplayed()
        composeRule.onNodeWithText("Todavía no tenés proyectos.").assertIsDisplayed()

        composeRule.onNodeWithText("Listas").performClick()
        composeRule.onNodeWithText("Mis Listas").assertIsDisplayed()
        composeRule.onNodeWithText("Todavía no tenés listas.").assertIsDisplayed()

        composeRule.onNodeWithText("Ajustes").performClick()
        composeRule.onNodeWithText("Tema").assertIsDisplayed()
        composeRule.onNodeWithText("Tus Datos").assertExists()
        // Conexión opcional con Segundo Cerebro: está, y arranca apagada.
        composeRule.onNodeWithText("Segundo Cerebro").assertExists()
        composeRule.onNodeWithText("Conectar con Segundo Cerebro").assertExists()
        composeRule.onNodeWithText("Acerca De").assertExists()
    }
}
