package com.entreamigos.app

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoginTest : PruebaConApp() {

    @Test
    fun camposVaciosMuestranErroresSinLlamarAlServidor() {
        esperarTexto("Entrar")
        tocar("Entrar")
        compose.onNodeWithText("Escribe tu email").assertExists()
        compose.onNodeWithText("Escribe tu contraseña").assertExists()

        tocar("¿No tienes cuenta? Regístrate")
        escribir("Contraseña", "123")
        tocar("Crear cuenta")
        compose.onNodeWithText("Escribe tu nombre").assertExists()
        compose.onNodeWithText("Debe tener al menos 8 caracteres").assertExists()
    }

    @Test
    fun credencialesIncorrectasMuestranElMensajeDelServidor() {
        esperarTexto("Entrar")
        escribir("Email", "nadie-${sufijo()}@prueba.test")
        escribir("Contraseña", "clave-incorrecta")
        tocar("Entrar")
        esperarTexto("Email o contraseña incorrectos")
    }

    @Test
    fun registroSaludaAlUsuarioYCerrarSesionVuelveAlLogin() {
        registrarCuenta("Lucía Prueba")
        esperarTexto("Lucía", substring = true)

        compose.onNodeWithContentDescription("Abrir menú").performClick()
        esperarTexto("Cerrar sesión")
        tocar("Cerrar sesión")
        esperar(hasText("Cerrar sesión") and hasAnyAncestor(isDialog()))
        compose.onNode(hasText("Cerrar sesión") and hasAnyAncestor(isDialog())).performClick()

        esperarTexto("Inicia sesión")
    }
}
