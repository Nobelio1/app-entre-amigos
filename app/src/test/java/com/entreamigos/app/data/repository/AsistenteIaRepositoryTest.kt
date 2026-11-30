package com.entreamigos.app.data.repository

import com.entreamigos.app.data.local.entity.CategoriaGasto
import com.entreamigos.app.data.local.entity.MiembroEntity
import com.entreamigos.app.data.model.Resource
import com.entreamigos.app.data.model.TipoError
import com.entreamigos.app.data.remote.EntreAmigosApi
import com.entreamigos.app.data.remote.NetworkModule
import com.entreamigos.app.data.remote.RemoteDataSource
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class AsistenteIaRepositoryTest {

    private lateinit var servidor: MockWebServer
    private lateinit var repositorio: AsistenteIaRepository

    private val miembros = listOf(
        MiembroEntity(id = 7, grupoId = 1, nombre = "Gino", esUsuarioActual = true),
        MiembroEntity(id = 8, grupoId = 1, nombre = "Moisés"),
        MiembroEntity(id = 9, grupoId = 1, nombre = "Maciel")
    )

    @Before
    fun setUp() {
        servidor = MockWebServer().apply { start() }
        val cliente = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build()
        val api = NetworkModule.crearRetrofit(servidor.url("/").toString(), cliente).create(EntreAmigosApi::class.java)
        repositorio = AsistenteIaRepository(RemoteDataSource(api))
    }

    @After
    fun tearDown() = servidor.shutdown()

    private fun json(codigo: Int, cuerpo: String) =
        MockResponse().setResponseCode(codigo).setHeader("Content-Type", "application/json").setBody(cuerpo)

    @Test
    fun `boleta se convierte en sugerencia sin tocar quien pago`() = runTest {
        servidor.enqueue(json(200, """{"descripcion":"Pollería","monto":64.5,"categoria":"COMIDA","aviso":null}"""))

        val r = repositorio.leerBoleta("QUJD") as Resource.Success
        assertEquals("Pollería", r.data.descripcion)
        assertEquals(64.5, r.data.monto!!, 0.0)
        assertEquals(CategoriaGasto.COMIDA, r.data.categoria)
        assertNull(r.data.pagadoPorId)
        assertNull(r.data.participantesIds)

        val peticion = servidor.takeRequest()
        assertEquals("/ia/boleta", peticion.path)
        val cuerpo = Json.parseToJsonElement(peticion.body.readUtf8()).jsonObject
        assertEquals("QUJD", cuerpo["imagenBase64"]!!.jsonPrimitive.content)
        assertEquals("image/jpeg", cuerpo["tipoMime"]!!.jsonPrimitive.content)
    }

    @Test
    fun `texto envia ids locales y descarta ids desconocidos`() = runTest {
        servidor.enqueue(
            json(200, """{"descripcion":"Cena","monto":120.0,"categoria":"comida","pagadoPorId":8,"participantesIds":[7,8,99],"aviso":null}""")
        )

        val r = repositorio.interpretarGasto("  Moi pagó 120 de la cena con Gino  ", miembros) as Resource.Success
        assertEquals(8L, r.data.pagadoPorId)
        assertEquals(setOf(7L, 8L), r.data.participantesIds)
        assertEquals(CategoriaGasto.COMIDA, r.data.categoria)

        val cuerpo = Json.parseToJsonElement(servidor.takeRequest().body.readUtf8()).jsonObject
        assertEquals("Moi pagó 120 de la cena con Gino", cuerpo["texto"]!!.jsonPrimitive.content)
        val enviados = cuerpo["miembros"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf(7L, 8L, 9L), enviados.map { it["id"]!!.jsonPrimitive.content.toLong() })
        assertTrue(enviados.first()["esUsuarioActual"]!!.jsonPrimitive.content.toBoolean())
    }

    @Test
    fun `servidor sin clave de IA devuelve su mensaje`() = runTest {
        servidor.enqueue(json(503, """{"error":"El asistente de IA no está configurado en el servidor (falta la clave de la API de IA en .env)."}"""))

        val r = repositorio.interpretarGasto("taxi 20", miembros) as Resource.Error
        assertEquals(TipoError.SERVIDOR, r.tipo)
        assertTrue("no está configurado" in r.mensaje)
    }
}
