package com.entreamigos.app

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.rule.GrantPermissionRule
import com.entreamigos.app.data.local.TemaApp
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Base de las pruebas de extremo a extremo: la app real (Room + Retrofit) contra el backend
 * de `docker compose up -d` (en el emulador, `http://10.0.2.2:8080/`). Cada prueba empieza
 * sin sesión y crea su propia cuenta, así no depende de los datos semilla ni de otras pruebas.
 * Si el backend no responde, las pruebas se omiten.
 */
abstract class PruebaConApp {

    @get:Rule
    val compose: ComposeTestRule = createEmptyComposeRule()

    @get:Rule
    val permisos: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
        else GrantPermissionRule.grant()

    protected val app: EntreAmigosApp get() = ApplicationProvider.getApplicationContext()

    private lateinit var escenario: ActivityScenario<MainActivity>

    @Before
    fun prepararApp() {
        assumeTrue("El backend no responde en ${BuildConfig.API_BASE_URL}", servidorDisponible())
        runBlocking { app.container.authRepository.cerrarSesion() }
        app.container.preferencias.apply {
            cambiarTema(TemaApp.CLARO)
            cambiarNotificaciones(true)
            // El worker periódico no debe interferir con lo que la prueba verifica
            cambiarSincronizacionSegundoPlano(false)
        }
        escenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun cerrarApp() {
        if (::escenario.isInitialized) escenario.close()
    }

    private fun servidorDisponible(): Boolean = runCatching {
        val cliente = OkHttpClient.Builder().callTimeout(3, TimeUnit.SECONDS).build()
        cliente.newCall(Request.Builder().url(BuildConfig.API_BASE_URL + "health").build()).execute().use { it.isSuccessful }
    }.getOrDefault(false)

    // ---- Ayudas ----

    protected fun esperarTexto(texto: String, substring: Boolean = false, timeout: Long = TIEMPO_ESPERA) =
        esperarCondicion("aparezca '$texto'", timeout) {
            compose.onAllNodesWithText(texto, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }

    protected fun esperarQueDesaparezca(texto: String, timeout: Long = TIEMPO_ESPERA) =
        esperarCondicion("desaparezca '$texto'", timeout) {
            compose.onAllNodesWithText(texto).fetchSemanticsNodes().isEmpty()
        }

    protected fun esperar(matcher: SemanticsMatcher, timeout: Long = TIEMPO_ESPERA) =
        esperarCondicion(matcher.description, timeout) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    /** Si la condición no se cumple, deja la pantalla en logcat (etiqueta PANTALLA) para diagnosticar. */
    private fun esperarCondicion(descripcion: String, timeout: Long, condicion: () -> Boolean) {
        try {
            compose.waitUntil(timeout, condicion)
        } catch (e: ComposeTimeoutException) {
            runCatching { compose.onAllNodes(isRoot()).onFirst().printToLog("PANTALLA") }
            throw AssertionError("Pasaron ${timeout / 1000} s esperando que $descripcion", e)
        }
    }

    /**
     * Toca el primer nodo *visible* con ese texto: el menú lateral cerrado sigue en el árbol de
     * semántica (p. ej. su "Perfil" fuera de pantalla), y tocarlo no haría nada.
     */
    protected fun tocar(texto: String) {
        val nodos = compose.onAllNodesWithText(texto)
        val total = nodos.fetchSemanticsNodes().size
        val visible = (0 until total).firstOrNull { runCatching { nodos[it].assertIsDisplayed() }.isSuccess } ?: 0
        nodos[visible].performClick()
    }

    /** Campo de texto identificado por su etiqueta. */
    protected fun campo(etiqueta: String) = compose.onNode(hasText(etiqueta) and hasSetTextAction())

    protected fun escribir(etiqueta: String, valor: String) = campo(etiqueta).performTextInput(valor)

    protected fun reemplazar(etiqueta: String, valor: String) = campo(etiqueta).performTextReplacement(valor)

    /** Registra una cuenta nueva desde la pantalla de login y espera a llegar al inicio. */
    protected fun registrarCuenta(nombre: String): String {
        val email = "ui-${UUID.randomUUID().toString().take(8)}@prueba.test"
        esperarTexto("¿No tienes cuenta? Regístrate")
        tocar("¿No tienes cuenta? Regístrate")
        escribir("Nombre", nombre)
        escribir("Email", email)
        escribir("Contraseña", "clave-segura-123")
        tocar("Crear cuenta")
        esperarTexto("Mis grupos")
        return email
    }

    protected fun sufijo(): String = UUID.randomUUID().toString().take(5).uppercase()

    companion object {
        const val TIEMPO_ESPERA = 15_000L
    }
}
