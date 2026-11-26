package com.entreamigos.app

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.entreamigos.app.data.local.TemaApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PerfilYConfiguracionTest : PruebaConApp() {

    @Test
    fun editarPerfilActualizaElNombreEnElServidorYEnLaSesion() {
        registrarCuenta("Nombre Original")
        tocar("Perfil")
        esperarTexto("Nombre Original")

        compose.onNodeWithContentDescription("Editar perfil").performClick()
        reemplazar("Nombre", "Nombre Editado")
        compose.onNode(hasText("Guardar") and hasAnyAncestor(isDialog())).performClick()

        esperarTexto("Nombre Editado")
        assertEquals("Nombre Editado", app.container.sesionManager.sesion.value?.nombre)
    }

    @Test
    fun configuracionCambiaTemaYPreferencias() {
        registrarCuenta("Config Prueba")
        compose.onNodeWithContentDescription("Abrir menú").performClick()
        esperarTexto("Configuración")
        tocar("Configuración")
        esperarTexto("Apariencia")

        compose.onNode(hasText("Oscuro") and isSelectable()).performClick()
        compose.onNode(hasText("Oscuro") and isSelectable()).assertIsSelected()
        assertEquals(TemaApp.OSCURO, app.container.preferencias.tema.value)

        val segundoPlano = compose.onNode(hasText("Sincronizar en segundo plano") and isToggleable())
        segundoPlano.assertIsOff()
        segundoPlano.performClick()
        segundoPlano.assertIsOn()
        segundoPlano.performClick()
        assertFalse(app.container.preferencias.sincronizacionSegundoPlano.value)

        tocar("Sincronizar ahora")
        esperarTexto("Última sincronización", substring = true)
    }
}
