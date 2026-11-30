package com.entreamigos.backend.ia

import com.entreamigos.backend.service.ServicioNoDisponibleException
import com.entreamigos.backend.service.SolicitudInvalidaException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.slf4j.LoggerFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

class ModeloGemini(
    private val apiKey: String,
    private val modelo: String = MODELO_POR_DEFECTO,
    private val urlBase: String = URL_BASE,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : ModeloIa {

    private val log = LoggerFactory.getLogger(ModeloGemini::class.java)
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun generarJson(
        instrucciones: String,
        partes: List<ParteMensaje>,
        esquema: Map<String, Any>
    ): String = withContext(Dispatchers.IO) {
        val cuerpo = buildJsonObject {
            put("model", modelo)
            put("system_instruction", instrucciones)
            put("input", buildJsonArray { partes.forEach { add(it.aJson()) } })
            put("response_format", buildJsonObject {
                put("type", "text")
                put("mime_type", "application/json")
                put("schema", aJson(esquema))
            })
            put("generation_config", buildJsonObject { put("max_output_tokens", 4096) })
            put("store", false)
        }
        val peticion = Request.Builder()
            .url(urlBase.trimEnd('/') + "/v1beta/interactions")
            .header("x-goog-api-key", apiKey)
            .header("Api-Revision", API_REVISION)
            .post(cuerpo.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val (codigo, texto) = try {
            http.newCall(peticion).execute().use { it.code to it.body?.string().orEmpty() }
        } catch (e: IOException) {
            log.warn("No se pudo contactar la API de Gemini: {}", e.message)
            throw ServicioNoDisponibleException(
                "No se pudo contactar al servicio de IA. Revisa que el servidor tenga conexión a internet."
            )
        }
        if (codigo !in 200..299) throw traducirError(codigo, texto)

        val respuesta = runCatching { json.parseToJsonElement(texto).jsonObject }
            .getOrElse { throw ServicioNoDisponibleException("El servicio de IA respondió en un formato inesperado.") }
        respuesta["error"]?.let { throw traducirError(codigo, texto) }
        when (respuesta.texto("status")) {
            "incomplete" -> throw ServicioNoDisponibleException("El asistente no terminó de responder. Intenta de nuevo.")
            "failed", "cancelled" -> throw ServicioNoDisponibleException("El asistente no pudo completar la respuesta. Intenta de nuevo.")
        }
        val salida = textoGenerado(respuesta)
        if (salida.isBlank()) {
            log.warn("Gemini respondió sin texto: {}", texto.take(500))
            throw SolicitudInvalidaException("El asistente no pudo procesar este contenido.")
        }
        salida
    }

    private fun textoGenerado(respuesta: JsonObject): String {
        respuesta.texto("output_text")?.takeIf { it.isNotBlank() }?.let { return it }
        val pasos = (respuesta["steps"] as? JsonArray).orEmpty().map { it.jsonObject }
        val desdePasos = pasos.filter { it.texto("type") == "model_output" }
            .flatMap { (it["content"] as? JsonArray).orEmpty() }
            .mapNotNull { parte -> parte.jsonObject.takeIf { it.texto("type") == "text" }?.texto("text") }
        if (desdePasos.isNotEmpty()) return desdePasos.joinToString("")
        return (respuesta["outputs"] as? JsonArray).orEmpty()
            .mapNotNull { parte -> parte.jsonObject.takeIf { it.texto("type") == "text" }?.texto("text") }
            .joinToString("")
    }

    private fun traducirError(codigo: Int, cuerpo: String): RuntimeException {
        log.warn("La API de Gemini respondió {}: {}", codigo, cuerpo.take(500))
        val error = runCatching { json.parseToJsonElement(cuerpo).jsonObject["error"]?.jsonObject }.getOrNull()
        val detalle = listOfNotNull(error?.texto("code"), error?.texto("status"), error?.texto("message"))
            .joinToString(" ").lowercase()
        return when {
            "verification" in detalle -> ServicioNoDisponibleException(
                "El proyecto de Google necesita verificación para usar la capa gratuita de Gemini (revísalo en aistudio.google.com)."
            )
            "leaked" in detalle -> ServicioNoDisponibleException(
                "Google bloqueó la clave de Gemini por filtrada: crea una nueva en aistudio.google.com/apikey."
            )
            codigo == 401 || "api key" in detalle || "api_key" in detalle || "authentication" in detalle ->
                ServicioNoDisponibleException("La clave de Gemini no es válida. Revisa GEMINI_API_KEY en el servidor.")
            codigo == 429 || "quota" in detalle || "rate_limit" in detalle || "resource_exhausted" in detalle ->
                ServicioNoDisponibleException(
                    "Se agotó por ahora la cuota gratuita de Gemini (límite por minuto o por día). Espera un momento e intenta de nuevo."
                )
            codigo == 404 -> ServicioNoDisponibleException("El modelo de IA '$modelo' no está disponible para esta clave.")
            codigo == 403 -> ServicioNoDisponibleException("La clave de Gemini no tiene permiso para usar la API.")
            codigo == 402 -> ServicioNoDisponibleException("La cuenta de Gemini requiere un método de pago para este modelo.")
            listOf("safety", "prohibited", "recitation", "spii").any { it in detalle } ->
                SolicitudInvalidaException("El asistente no pudo procesar este contenido.")
            codigo in 400..499 -> SolicitudInvalidaException("El servicio de IA rechazó el contenido (¿imagen dañada o demasiado grande?).")
            else -> ServicioNoDisponibleException("El servicio de IA no está disponible en este momento. Intenta de nuevo.")
        }
    }

    private fun ParteMensaje.aJson(): JsonObject = when (this) {
        is ParteMensaje.Texto -> buildJsonObject { put("type", "text"); put("text", texto) }
        is ParteMensaje.Imagen -> buildJsonObject { put("type", "image"); put("data", base64); put("mime_type", tipoMime) }
    }

    private fun JsonObject.texto(clave: String): String? = (this[clave] as? JsonPrimitive)?.contentOrNull

    companion object {
        const val MODELO_POR_DEFECTO = "gemini-3.5-flash-lite"
        const val URL_BASE = "https://generativelanguage.googleapis.com"
        private const val API_REVISION = "2026-05-20"

        fun aJson(valor: Any?): JsonElement = when (valor) {
            null -> JsonNull
            is JsonElement -> valor
            is String -> JsonPrimitive(valor)
            is Number -> JsonPrimitive(valor)
            is Boolean -> JsonPrimitive(valor)
            is Map<*, *> -> JsonObject(valor.entries.associate { (k, v) -> k.toString() to aJson(v) })
            is Iterable<*> -> JsonArray(valor.map { aJson(it) })
            else -> throw IllegalArgumentException("Tipo no soportado en el esquema: ${valor::class}")
        }
    }
}
