package com.entreamigos.app

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.entreamigos.app.util.CurrencyFormatter
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Recorrido completo de un grupo: crear → registrar gasto → ver balance → liquidar y deshacer
 * el pago → agregar integrante → editar → eliminar.
 */
@RunWith(AndroidJUnit4::class)
class FlujoGrupoTest : PruebaConApp() {

    @Test
    fun cicloDeVidaCompletoDeUnGrupo() {
        registrarCuenta("Tester Uno")
        val nombreGrupo = "Viaje ${sufijo()}"

        // 1. Crear el grupo con 3 integrantes
        compose.onNodeWithContentDescription("Crear grupo").performClick()
        esperarTexto("Nombre del grupo (ej. Viaje a Punta Cana)")
        escribir("Nombre del grupo (ej. Viaje a Punta Cana)", nombreGrupo)
        escribir("Integrante 2", "Ana")
        tocar("+ Agregar integrante")
        escribir("Integrante 3", "Luis")
        compose.onAllNodes(hasText("Crear grupo") and hasClickAction()).onFirst().performClick()
        esperarTexto("3 miembros")

        // 2. Registrar un gasto de S/ 90 pagado por mí entre los tres
        tocar("Registrar nuevo gasto")
        esperarTexto("Monto (S/)")
        escribir("Descripción (ej. Cena en restaurante)", "Cena de bienvenida")
        escribir("Monto (S/)", "90")
        // La lista del formulario (no las filas horizontales de categorías ni de "¿Quién pagó?")
        compose.onNode(hasScrollAction() and hasAnyDescendant(hasText("Monto (S/)")))
            .performScrollToNode(hasText("Guardar gasto"))
        tocar("Guardar gasto")
        // Cada fila de gasto expone una sola descripción accesible ("Gasto Cena…, S/ 90.00, …")
        esperar(hasContentDescription("Gasto Cena de bienvenida", substring = true))

        // 3. Me deben 60 (30 cada uno)
        val teDeben = CurrencyFormatter.formatear(60.0)
        esperar(hasContentDescription(teDeben, substring = true) and hasContentDescription("te deben", substring = true))

        // 4. Liquidar la deuda de Ana y deshacer el pago
        tocar("Saldos")
        esperarTexto("Ana → Tester Uno")
        assertEquals(2, compose.onAllNodesWithText("Marcar pagada").fetchSemanticsNodes().size)
        tocar("Marcar pagada")
        tocar("Sí, marcar como pagada")
        esperarTexto("Ana le pagó a Tester Uno")
        assertEquals(1, compose.onAllNodesWithText("Marcar pagada").fetchSemanticsNodes().size)

        tocar("Deshacer")
        compose.onNode(hasText("Deshacer pago") and hasAnyAncestor(isDialog())).performClick()
        esperarQueDesaparezca("Ana le pagó a Tester Uno")
        assertEquals(2, compose.onAllNodesWithText("Marcar pagada").fetchSemanticsNodes().size)

        // 5. Agregar un integrante desde el menú
        abrirMenu()
        tocar("Agregar integrante")
        escribir("Nombre del integrante", "Carla")
        compose.onNode(hasText("Agregar") and hasAnyAncestor(isDialog())).performClick()
        esperarTexto("4 miembros")

        // 6. Editar el nombre del grupo
        val nuevoNombre = "$nombreGrupo editado"
        abrirMenu()
        tocar("Editar grupo")
        reemplazar("Nombre del grupo", nuevoNombre)
        compose.onNode(hasText("Guardar") and hasAnyAncestor(isDialog())).performClick()
        esperarTexto(nuevoNombre)

        // 7. Eliminar el grupo y volver al inicio
        abrirMenu()
        tocar("Eliminar grupo")
        compose.onNode(hasText("Eliminar") and hasAnyAncestor(isDialog())).performClick()
        esperarTexto("Mis grupos")
        esperarQueDesaparezca(nuevoNombre)
    }

    @Test
    fun validacionesAlAgregarIntegranteRepetido() {
        registrarCuenta("Tester Dos")
        compose.onNodeWithContentDescription("Crear grupo").performClick()
        esperarTexto("Nombre del grupo (ej. Viaje a Punta Cana)")
        escribir("Nombre del grupo (ej. Viaje a Punta Cana)", "Casa ${sufijo()}")
        escribir("Integrante 2", "Bruno")
        compose.onAllNodes(hasText("Crear grupo") and hasClickAction()).onFirst().performClick()
        esperarTexto("2 miembros")

        abrirMenu()
        tocar("Agregar integrante")
        escribir("Nombre del integrante", "bruno")
        compose.onNode(hasText("Agregar") and hasAnyAncestor(isDialog())).performClick()
        esperarTexto("Ya hay un integrante llamado bruno")
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithText("2 miembros").assertExists()
    }

    private fun abrirMenu() {
        compose.onNodeWithContentDescription("Más opciones").performClick()
        esperarTexto("Editar grupo")
    }
}
