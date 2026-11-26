package com.entreamigos.app

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.entreamigos.app.data.local.entity.GrupoIcono
import com.entreamigos.app.data.model.Resource
import com.entreamigos.app.data.remote.NetworkModule
import com.entreamigos.app.data.remote.dto.CrearGastoRequest
import com.entreamigos.app.data.remote.dto.CrearGrupoRequest
import com.entreamigos.app.data.remote.dto.CrearMiembroRequest
import com.entreamigos.app.data.remote.dto.GrupoDto
import com.entreamigos.app.data.remote.dto.PagoDto
import com.entreamigos.app.data.remote.dto.RegistroRequest
import com.entreamigos.app.data.remote.dto.SesionDto
import com.entreamigos.app.data.local.entity.CategoriaGasto
import com.entreamigos.app.data.sync.SincronizacionWorker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Este emulador es "el dispositivo de Ana"; las llamadas HTTP directas hacen de "el teléfono
 * de Bea". Verifica contra el backend real lo que una sola pantalla no muestra: que los gastos
 * de otros llegan y se notifican en segundo plano, y que deshacer pagos y salir de un grupo
 * se reflejan en el servidor.
 */
@RunWith(AndroidJUnit4::class)
class SincronizacionEntreDispositivosTest {

    @get:Rule
    val permisos: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
        else GrantPermissionRule.grant()

    private val app: EntreAmigosApp = ApplicationProvider.getApplicationContext()
    private val container get() = app.container
    private val http = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()
    private val json = NetworkModule.json

    @Before
    fun preparar() = runBlocking {
        val disponible = runCatching { llamar("GET", "health", null, null); true }.getOrDefault(false)
        assumeTrue("El backend no responde en ${BuildConfig.API_BASE_URL}", disponible)
        container.authRepository.cerrarSesion()
        container.preferencias.cambiarNotificaciones(true)
        container.preferencias.cambiarSincronizacionSegundoPlano(false)
    }

    @Test
    fun gastoRegistradoEnOtroDispositivoLlegaYSeNotifica() = runBlocking {
        // Bea crea el grupo en su teléfono e invita a Ana
        val bea = registrarPorHttp("Bea")
        val nombreGrupo = "Paseo ${UUID.randomUUID().toString().take(5)}"
        val grupo: GrupoDto = json.decodeFromString(
            llamar(
                "POST", "grupos", bea.token,
                json.encodeToString(
                    CrearGrupoRequest(
                        nombre = nombreGrupo, icono = "SALIDAS", colorHex = "#1B5E4F",
                        miembros = listOf(CrearMiembroRequest("Bea", true), CrearMiembroRequest("Ana"))
                    )
                )
            )
        )
        val ana = grupo.miembros.single { it.nombre == "Ana" }

        // Ana entra en este dispositivo y se une con el código
        assertTrue(container.authRepository.registrarse("Ana", emailUnico(), CLAVE) is Resource.Success)
        val unido = container.authRepository.unirseAGrupo(grupo.codigoInvitacion!!, ana.id)
        assertTrue("No se pudo unir: $unido", unido is Resource.Success)

        // Bea registra un gasto desde su teléfono
        llamar(
            "POST", "grupos/${grupo.id}/gastos", bea.token,
            json.encodeToString(
                CrearGastoRequest("Pizza", 48.0, grupo.miembros.first().id, "COMIDA", grupo.miembros.map { it.id })
            )
        )

        // El worker de segundo plano lo descarga y avisa
        val resultado = TestListenableWorkerBuilder<SincronizacionWorker>(app).build().doWork()
        assertEquals(ListenableWorker.Result.success(), resultado)

        val gastos = container.gastoRepository.observarGastosDeGrupo((unido as Resource.Success).data).first()
        assertEquals(listOf("Pizza"), gastos.map { it.descripcion })
        val titulos = app.getSystemService(NotificationManager::class.java).activeNotifications
            .map { it.notification.extras.getString(Notification.EXTRA_TITLE) }
        assertTrue("Notificaciones: $titulos", "Nuevo gasto en $nombreGrupo" in titulos)
    }

    @Test
    fun deshacerPagoYSalirDelGrupoSeReflejanEnElServidor() = runBlocking {
        assertTrue(container.authRepository.registrarse("Carlos", emailUnico(), CLAVE) is Resource.Success)
        val grupoId = container.grupoRepository.crearGrupo("Depa ${UUID.randomUUID().toString().take(5)}", GrupoIcono.CASA, "#1B5E4F", listOf("Carlos", "Dani"))
        val miembros = container.grupoRepository.observarMiembros(grupoId).first()
        val (carlos, dani) = miembros
        container.gastoRepository.registrarGasto(grupoId, "Luz", 80.0, carlos.id, CategoriaGasto.SERVICIOS, miembros.map { it.id })
        container.gastoRepository.liquidarDeuda(grupoId, dani.id, carlos.id, 40.0)
        assertTrue(container.sincronizacionRepository.sincronizar() is Resource.Success)

        val grupoRemoto = container.grupoRepository.observarGrupo(grupoId).first()!!.remoteId!!
        val token = container.sesionManager.token
        assertEquals(1, pagosEnServidor(grupoRemoto, token).size)

        // Deshacer el pago: desaparece aquí y, al sincronizar, también en el servidor
        val pago = container.gastoRepository.observarPagosDeGrupo(grupoId).first().single()
        container.gastoRepository.deshacerPago(pago.id)
        assertTrue(container.gastoRepository.observarPagosDeGrupo(grupoId).first().isEmpty())
        assertTrue(container.sincronizacionRepository.sincronizar() is Resource.Success)
        assertTrue(pagosEnServidor(grupoRemoto, token).isEmpty())

        // Salir del grupo: era la única cuenta, así que el servidor lo elimina
        assertTrue(container.grupoRepository.salirDelGrupo(grupoId) is Resource.Success)
        assertEquals(null, container.grupoRepository.observarGrupo(grupoId).first())
        val grupos: List<GrupoDto> = json.decodeFromString(llamar("GET", "grupos", token, null))
        assertTrue(grupos.none { it.id == grupoRemoto })
    }

    // ---- "El otro dispositivo": HTTP directo contra la API ----

    private fun registrarPorHttp(nombre: String): SesionDto =
        json.decodeFromString(llamar("POST", "auth/registro", null, json.encodeToString(RegistroRequest(nombre, emailUnico(), CLAVE))))

    private fun pagosEnServidor(grupoRemoto: Long, token: String?): List<PagoDto> =
        json.decodeFromString(llamar("GET", "grupos/$grupoRemoto/pagos", token, null))

    private fun llamar(metodo: String, ruta: String, token: String?, cuerpo: String?): String {
        val peticion = Request.Builder()
            .url(BuildConfig.API_BASE_URL + ruta)
            .method(metodo, cuerpo?.toRequestBody("application/json".toMediaType()))
            .apply { if (token != null) header("Authorization", "Bearer $token") }
            .build()
        http.newCall(peticion).execute().use { respuesta ->
            val texto = respuesta.body?.string().orEmpty()
            check(respuesta.isSuccessful) { "$metodo $ruta → ${respuesta.code}: $texto" }
            return texto
        }
    }

    private fun emailUnico() = "sync-${UUID.randomUUID().toString().take(8)}@prueba.test"

    private companion object {
        const val CLAVE = "clave-segura-123"
    }
}
