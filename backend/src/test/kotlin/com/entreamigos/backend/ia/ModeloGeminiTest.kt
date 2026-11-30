package com.entreamigos.backend.ia

import com.entreamigos.backend.service.IaService
import com.entreamigos.backend.service.ServicioNoDisponibleException
import com.entreamigos.backend.service.SolicitudInvalidaException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.net.ServerSocket
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ModeloGeminiTest {

    private val servidor = MockWebServer().apply { start() }

    @AfterTest
    fun cerrar() = servidor.shutdown()

    private fun modelo(url: String = servidor.url("/").toString()) =
        ModeloGemini(apiKey = "clave-de-prueba", urlBase = url)

    private fun respuesta(codigo: Int, cuerpo: String) =
        MockResponse().setResponseCode(codigo).setHeader("Content-Type", "application/json").setBody(cuerpo)

    private fun texto(json: String) = JsonPrimitive(json).toString()

    private fun llamar(partes: List<ParteMensaje> = listOf(ParteMensaje.Texto("t"))) = runBlocking {
        modelo().generarJson("instrucciones", partes, IaService.ESQUEMA_TEXTO)
    }

    @Test
    fun `envia imagen, instrucciones y esquema e ignora el razonamiento`() = runBlocking {
        val json = """{"descripcion":"Pollería","monto":105.4,"categoria":"COMIDA","aviso":null}"""
        servidor.enqueue(
            respuesta(
                200,
                """{"id":"v1_abc","object":"interaction","model":"gemini-3.5-flash-lite","status":"completed",
                   "steps":[
                     {"type":"user_input","content":[{"type":"text","text":"Extrae"}]},
                     {"type":"thought","signature":"firma","summary":[{"type":"text","text":"pensando"}]},
                     {"type":"model_output","content":[{"type":"text","text":${texto(json)}}]}
                   ],
                   "usage":{"total_tokens":1600}}"""
            )
        )

        val salida = modelo().generarJson(
            "instrucciones",
            listOf(ParteMensaje.Imagen("QUJD", "image/png"), ParteMensaje.Texto("Extrae los datos")),
            IaService.ESQUEMA_BOLETA
        )
        assertEquals(json, salida)

        val peticion = servidor.takeRequest()
        assertEquals("/v1beta/interactions", peticion.path)
        assertEquals("clave-de-prueba", peticion.getHeader("x-goog-api-key"))
        val cuerpo = Json.parseToJsonElement(peticion.body.readUtf8()).jsonObject
        assertEquals("gemini-3.5-flash-lite", cuerpo["model"]!!.jsonPrimitive.content)
        assertEquals("instrucciones", cuerpo["system_instruction"]!!.jsonPrimitive.content)
        assertEquals("false", cuerpo["store"]!!.jsonPrimitive.content)
        assertTrue("temperature" !in cuerpo.toString(), "Los modelos recientes no aceptan temperature")

        val entrada = cuerpo["input"]!!.jsonArray.map { it.jsonObject }
        assertEquals("image", entrada[0]["type"]!!.jsonPrimitive.content)
        assertEquals("QUJD", entrada[0]["data"]!!.jsonPrimitive.content)
        assertEquals("image/png", entrada[0]["mime_type"]!!.jsonPrimitive.content)
        assertEquals("text", entrada[1]["type"]!!.jsonPrimitive.content)
        assertEquals("Extrae los datos", entrada[1]["text"]!!.jsonPrimitive.content)

        val formato = cuerpo["response_format"]!!.jsonObject
        assertEquals("application/json", formato["mime_type"]!!.jsonPrimitive.content)
        val esquema = formato["schema"]!!.jsonObject
        assertEquals("object", esquema["type"]!!.jsonPrimitive.content)
        assertEquals(4, (esquema["required"] as JsonArray).size)
        val monto = (esquema["properties"] as JsonObject)["monto"]!!.jsonObject
        assertEquals(listOf("number", "null"), monto["type"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun `acepta la salida como outputs o como output_text`() {
        servidor.enqueue(respuesta(200, """{"status":"completed","outputs":[{"type":"text","text":"{\"a\":1}"}]}"""))
        assertEquals("""{"a":1}""", llamar())
        servidor.enqueue(respuesta(200, """{"status":"completed","output_text":"{\"b\":2}"}"""))
        assertEquals("""{"b":2}""", llamar())
    }

    @Test
    fun `respuesta incompleta o vacia da error controlado`() {
        servidor.enqueue(respuesta(200, """{"status":"incomplete","steps":[]}"""))
        assertFailsWith<ServicioNoDisponibleException> { llamar() }
        servidor.enqueue(respuesta(200, """{"status":"completed","steps":[{"type":"thought","signature":"x"}]}"""))
        assertFailsWith<SolicitudInvalidaException> { llamar() }
    }

    @Test
    fun `errores de clave, cuota y verificacion se explican`() {
        val casos = listOf(
            respuesta(401, """{"error":{"code":"authentication","message":"The API key is missing, invalid, or expired."}}""") to "GEMINI_API_KEY",
            respuesta(429, """{"error":{"code":"quota_exceeded","message":"Quota exceeded"}}""") to "cuota gratuita",
            respuesta(400, """{"error":{"code":400,"status":"INVALID_ARGUMENT","message":"API key not valid. Please pass a valid API key."}}""") to "GEMINI_API_KEY",
            respuesta(429, """{"error":{"code":429,"status":"RESOURCE_EXHAUSTED","message":"Resource has been exhausted"}}""") to "cuota gratuita",
            respuesta(403, """{"error":{"code":403,"status":"PERMISSION_DENIED","message":"FREE_TIER_VERIFICATION_REQUIRED"}}""") to "verificación",
            respuesta(403, """{"error":{"code":403,"status":"PERMISSION_DENIED","message":"Your API key was reported as leaked. Please use another API key."}}""") to "filtrada",
            respuesta(503, """{"error":{"code":"service_unavailable","message":"overloaded"}}""") to "no está disponible"
        )
        casos.forEach { (mock, pista) ->
            servidor.enqueue(mock)
            val e = assertFailsWith<ServicioNoDisponibleException>(pista) { llamar() }
            assertTrue(pista in e.message!!, "'${e.message}' debería mencionar '$pista'")
        }
    }

    @Test
    fun `contenido rechazado es solicitud invalida`() {
        servidor.enqueue(respuesta(400, """{"error":{"code":"invalid_request","message":"Unable to process input image."}}"""))
        assertFailsWith<SolicitudInvalidaException> { llamar(listOf(ParteMensaje.Imagen("QUJD", "image/jpeg"))) }
        servidor.enqueue(respuesta(400, """{"error":{"code":"safety","message":"Blocked"}}"""))
        assertFailsWith<SolicitudInvalidaException> { llamar() }
    }

    @Test
    fun `sin conexion es servicio no disponible`() {
        val puertoCerrado = ServerSocket(0).use { it.localPort }
        assertFailsWith<ServicioNoDisponibleException> {
            runBlocking { modelo("http://127.0.0.1:$puertoCerrado/").generarJson("i", listOf(ParteMensaje.Texto("t")), IaService.ESQUEMA_TEXTO) }
        }
    }
}
