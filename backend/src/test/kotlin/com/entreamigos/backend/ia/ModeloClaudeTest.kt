package com.entreamigos.backend.ia

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.entreamigos.backend.service.IaService
import com.entreamigos.backend.service.ServicioNoDisponibleException
import com.entreamigos.backend.service.SolicitudInvalidaException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.net.ServerSocket
import java.time.Duration
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ModeloClaudeTest {

    private val servidor = MockWebServer().apply { start() }

    @AfterTest
    fun cerrar() = servidor.shutdown()

    private fun modelo(url: String = servidor.url("/").toString()) = ModeloClaude(
        apiKey = "clave-de-prueba",
        cliente = AnthropicOkHttpClient.builder()
            .apiKey("clave-de-prueba")
            .baseUrl(url)
            .timeout(Duration.ofSeconds(5))
            .maxRetries(0)
            .build()
    )

    private fun respuestaClaude(stopReason: String, vararg bloques: String) = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody(
            """{"id":"msg_1","type":"message","role":"assistant","model":"claude-haiku-5-5",
               "content":[${bloques.joinToString(",")}],"stop_reason":"$stopReason","stop_sequence":null,
               "usage":{"input_tokens":1500,"output_tokens":60}}"""
        )

    private fun bloqueTexto(texto: String) = """{"type":"text","text":${Json.encodeToString(String.serializer(), texto)}}"""

    @Test
    fun `envia imagen, esquema y esfuerzo bajo, e ignora el razonamiento`() = runBlocking {
        val json = """{"descripcion":"Pizza Hut","monto":89.9,"categoria":"COMIDA","aviso":null}"""
        servidor.enqueue(
            respuestaClaude("end_turn", """{"type":"thinking","thinking":"","signature":"firma"}""", bloqueTexto(json))
        )

        val texto = modelo().generarJson(
            "instrucciones",
            listOf(ParteMensaje.Imagen("QUJD", "image/png"), ParteMensaje.Texto("Extrae los datos")),
            IaService.ESQUEMA_BOLETA
        )
        assertEquals(json, texto)

        val peticion = servidor.takeRequest()
        assertEquals("/v1/messages", peticion.path)
        val credencial = peticion.getHeader("x-api-key") ?: peticion.getHeader("Authorization")?.removePrefix("Bearer ")
        assertEquals("clave-de-prueba", credencial)
        val cuerpo = Json.parseToJsonElement(peticion.body.readUtf8()).jsonObject
        assertEquals("claude-haiku-5-5", cuerpo["model"]!!.jsonPrimitive.content)
        assertEquals("instrucciones", cuerpo["system"]!!.jsonPrimitive.content)
        val config = cuerpo["output_config"]!!.jsonObject
        assertEquals("low", config["effort"]!!.jsonPrimitive.content)
        assertEquals("json_schema", config["format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        val esquema = config["format"]!!.jsonObject["schema"]!!.jsonObject
        assertEquals(4, (esquema["required"] as JsonArray).size)

        val contenido = cuerpo["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonArray
        val imagen = contenido[0].jsonObject
        assertEquals("image", imagen["type"]!!.jsonPrimitive.content)
        val fuente = imagen["source"] as JsonObject
        assertEquals("base64", fuente["type"]!!.jsonPrimitive.content)
        assertEquals("image/png", fuente["media_type"]!!.jsonPrimitive.content)
        assertEquals("QUJD", fuente["data"]!!.jsonPrimitive.content)
        assertEquals("text", contenido[1].jsonObject["type"]!!.jsonPrimitive.content)
    }

    @Test
    fun `rechazo del modelo es una solicitud invalida`() {
        servidor.enqueue(respuestaClaude("refusal"))
        assertFailsWith<SolicitudInvalidaException> {
            runBlocking { modelo().generarJson("i", listOf(ParteMensaje.Texto("t")), IaService.ESQUEMA_TEXTO) }
        }
    }

    @Test
    fun `clave invalida y saturacion se informan como servicio no disponible`() {
        listOf(401 to "authentication_error", 429 to "rate_limit_error", 529 to "overloaded_error").forEach { (codigo, tipo) ->
            servidor.enqueue(
                MockResponse().setResponseCode(codigo).setHeader("Content-Type", "application/json")
                    .setBody("""{"type":"error","error":{"type":"$tipo","message":"x"}}""")
            )
            val error = assertFailsWith<ServicioNoDisponibleException>("HTTP $codigo") {
                runBlocking { modelo().generarJson("i", listOf(ParteMensaje.Texto("t")), IaService.ESQUEMA_TEXTO) }
            }
            if (codigo == 401) assertTrue("ANTHROPIC_API_KEY" in error.message!!)
        }
    }

    @Test
    fun `problemas de la cuenta se explican con su solucion`() {
        listOf(
            Triple(400, "invalid_request_error", "Your credit balance is too low to access the Anthropic API.") to "settings/billing",
            Triple(400, "invalid_request_error", "You have reached your specified API usage limits. You will regain access on 2026-12-01.") to "spend-limits",
            Triple(429, "rate_limit_error", "You have reached your API usage limits: your organization has crossed its monthly API usage threshold.") to "spend-limits",
            Triple(400, "invalid_request_error", "This API key is not scoped to a workspace, so this request must include the anthropic-workspace-id header.") to "workspace"
        ).forEach { (error, pista) ->
            val (codigo, tipo, mensaje) = error
            servidor.enqueue(
                MockResponse().setResponseCode(codigo).setHeader("Content-Type", "application/json")
                    .setBody("""{"type":"error","error":{"type":"$tipo","message":"$mensaje"}}""")
            )
            val e = assertFailsWith<ServicioNoDisponibleException>(mensaje) {
                runBlocking { modelo().generarJson("i", listOf(ParteMensaje.Texto("t")), IaService.ESQUEMA_TEXTO) }
            }
            assertTrue(pista in e.message!!, "'${e.message}' debería mencionar $pista")
        }
    }

    @Test
    fun `imagen rechazada por la API es solicitud invalida`() {
        servidor.enqueue(
            MockResponse().setResponseCode(400).setHeader("Content-Type", "application/json")
                .setBody("""{"type":"error","error":{"type":"invalid_request_error","message":"Could not process image"}}""")
        )
        assertFailsWith<SolicitudInvalidaException> {
            runBlocking { modelo().generarJson("i", listOf(ParteMensaje.Imagen("QUJD", "image/jpeg")), IaService.ESQUEMA_BOLETA) }
        }
    }

    @Test
    fun `sin conexion es servicio no disponible`() {
        val puertoCerrado = ServerSocket(0).use { it.localPort }
        assertFailsWith<ServicioNoDisponibleException> {
            runBlocking {
                modelo("http://127.0.0.1:$puertoCerrado/").generarJson("i", listOf(ParteMensaje.Texto("t")), IaService.ESQUEMA_TEXTO)
            }
        }
    }
}
