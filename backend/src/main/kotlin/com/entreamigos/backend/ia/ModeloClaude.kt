package com.entreamigos.backend.ia

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import com.entreamigos.backend.service.ServicioNoDisponibleException
import com.entreamigos.backend.service.SolicitudInvalidaException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.time.Duration

class ModeloClaude(
    apiKey: String,
    private val modelo: String = MODELO_POR_DEFECTO,
    private val cliente: AnthropicClient = AnthropicOkHttpClient.builder()
        .apiKey(apiKey)
        .timeout(Duration.ofSeconds(40))
        .maxRetries(1)
        .build()
) : ModeloIa {

    private val log = LoggerFactory.getLogger(ModeloClaude::class.java)

    override suspend fun generarJson(
        instrucciones: String,
        partes: List<ParteMensaje>,
        esquema: Map<String, Any>
    ): String = withContext(Dispatchers.IO) {
        val parametros = MessageCreateParams.builder()
            .model(modelo)
            .maxTokens(4096L)
            .system(instrucciones)
            .outputConfig(
                OutputConfig.builder()
                    .effort(OutputConfig.Effort.LOW)
                    .format(
                        JsonOutputFormat.builder()
                            .schema(
                                JsonOutputFormat.Schema.builder()
                                    .apply { esquema.forEach { (clave, valor) -> putAdditionalProperty(clave, JsonValue.from(valor)) } }
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .addUserMessageOfContentBlockParams(partes.map { it.aBloque() })
            .build()

        val respuesta = try {
            cliente.messages().create(parametros)
        } catch (e: AnthropicServiceException) {
            throw traducirError(e)
        } catch (e: AnthropicIoException) {
            log.warn("No se pudo contactar la API de Claude: {}", e.message)
            throw ServicioNoDisponibleException(
                "No se pudo contactar al servicio de IA. Revisa que el servidor tenga conexión a internet."
            )
        }

        when (respuesta.stopReason().orElse(null)) {
            StopReason.REFUSAL -> throw SolicitudInvalidaException("El asistente no pudo procesar este contenido.")
            StopReason.MAX_TOKENS -> throw ServicioNoDisponibleException("El asistente no terminó de responder. Intenta de nuevo.")
            else -> Unit
        }
        val texto = respuesta.content().mapNotNull { bloque -> bloque.text().orElse(null)?.text() }.joinToString("")
        if (texto.isBlank()) throw ServicioNoDisponibleException("El asistente respondió vacío. Intenta de nuevo.")
        texto
    }

    private fun ParteMensaje.aBloque(): ContentBlockParam = when (this) {
        is ParteMensaje.Texto -> ContentBlockParam.ofText(texto)
        is ParteMensaje.Imagen -> ContentBlockParam.ofImage(
            Base64ImageSource.builder()
                .data(base64)
                .mediaType(Base64ImageSource.MediaType.of(tipoMime))
                .build()
        )
    }

    private fun traducirError(e: AnthropicServiceException): RuntimeException {
        log.warn("La API de Claude respondió {}: {}", e.statusCode(), e.message)
        val detalle = "${e.message} ${e.body()}".lowercase()
        when {
            "credit balance" in detalle -> return ServicioNoDisponibleException(
                "La cuenta de Claude no tiene saldo. Compra créditos en platform.claude.com/settings/billing."
            )
            "usage limit" in detalle || "enforced_spend_limit" in detalle -> return ServicioNoDisponibleException(
                "La cuenta de Claude alcanzó su límite de gasto. Revísalo en platform.claude.com/settings/spend-limits."
            )
            "workspace" in detalle -> return ServicioNoDisponibleException(
                "La clave de la API no está asociada a un workspace: crea una nueva eligiendo un workspace."
            )
        }
        return when (e.statusCode()) {
            400 -> SolicitudInvalidaException("El servicio de IA rechazó el contenido (¿imagen dañada o demasiado grande?).")
            401, 403 -> ServicioNoDisponibleException(
                "La clave de la API de IA no es válida. Revisa ANTHROPIC_API_KEY en el servidor."
            )
            402 -> ServicioNoDisponibleException("La cuenta del servicio de IA no tiene saldo disponible.")
            404 -> ServicioNoDisponibleException("El modelo de IA '$modelo' no está disponible para esta cuenta.")
            429, 529 -> ServicioNoDisponibleException("El servicio de IA está saturado. Intenta en unos segundos.")
            else -> ServicioNoDisponibleException("El servicio de IA no está disponible en este momento.")
        }
    }

    companion object {
        const val MODELO_POR_DEFECTO = "claude-haiku-5-5"
    }
}
