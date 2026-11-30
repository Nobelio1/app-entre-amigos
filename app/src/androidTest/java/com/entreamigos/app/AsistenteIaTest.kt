package com.entreamigos.app

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AsistenteIaTest : PruebaConApp() {

    @Test
    fun describirGastoCompletaElFormularioOAvisaSiNoHayIa() {
        registrarCuenta("Tester IA")
        compose.onNodeWithContentDescription("Crear grupo").performClick()
        esperarTexto("Nombre del grupo (ej. Viaje a Punta Cana)")
        escribir("Nombre del grupo (ej. Viaje a Punta Cana)", "IA ${sufijo()}")
        escribir("Integrante 2", "Ana")
        compose.onAllNodes(hasText("Crear grupo") and hasClickAction()).onFirst().performClick()
        esperarTexto("2 miembros")

        tocar("Registrar nuevo gasto")
        esperarTexto("Asistente de IA")
        compose.onNodeWithTag("ia_describir_gasto").performClick()
        esperarTexto("Describe el gasto")
        compose.onNodeWithTag("ia_texto_gasto").performTextInput("Ana pagó 45 soles del taxi entre las dos")
        tocar("Completar")

        esperar(hasTestTag("ia_mensaje"), timeout = 60_000)
        val sinIa = compose.onAllNodes(hasText("no está configurado", substring = true)).fetchSemanticsNodes().isNotEmpty()
        if (!sinIa) {
            esperarTexto("45.00")
        }
    }
}
