package com.entreamigos.backend.api

import com.entreamigos.backend.db.ConfigBaseDatos
import com.entreamigos.backend.db.DatabaseFactory
import com.entreamigos.backend.model.CrearGrupoRequest
import com.entreamigos.backend.model.CrearMiembroRequest
import com.entreamigos.backend.model.GrupoDto
import com.entreamigos.backend.model.RegistroRequest
import com.entreamigos.backend.model.SesionDto
import com.entreamigos.backend.moduloApi
import com.entreamigos.backend.service.ConfigJwt
import com.entreamigos.backend.service.ServicioTokens
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.testcontainers.DockerClientFactory
import org.testcontainers.containers.PostgreSQLContainer
import java.util.UUID
import kotlin.test.assertEquals

/**
 * Levanta una sola vez (para toda la corrida) un PostgreSQL en Docker con Testcontainers,
 * aplica las migraciones reales de Flyway y monta la API sobre él. Si no hay Docker las
 * pruebas de integración se omiten en lugar de fallar.
 */
object ApiDePrueba {

    private val tokens = ServicioTokens(
        ConfigJwt(secreto = "secreto-de-pruebas", emisor = "entreamigos-api", audiencia = "entreamigos-app", validezDias = 1)
    )

    private val baseDeDatos: Boolean by lazy {
        if (!runCatching { DockerClientFactory.instance().isDockerAvailable }.getOrDefault(false)) return@lazy false
        val contenedor = PostgreSQLContainer("postgres:16-alpine")
        contenedor.start()
        DatabaseFactory.inicializar(
            ConfigBaseDatos(
                url = contenedor.jdbcUrl,
                usuario = contenedor.username,
                password = contenedor.password,
                maxPoolSize = 4,
                cargarSeed = false
            )
        )
        true
    }

    /** Ejecuta [bloque] contra la API con un cliente que ya serializa JSON. */
    fun probar(bloque: suspend ApplicationTestBuilder.(HttpClient) -> Unit) {
        assumeTrue(baseDeDatos, "Docker no está disponible: se omiten las pruebas de integración")
        testApplication {
            // Sin esto se cargaría application.conf, cuyo módulo se conecta a la base de desarrollo
            environment { config = MapApplicationConfig() }
            application { moduloApi(tokens) }
            val cliente = createClient { install(ContentNegotiation) { json() } }
            bloque(cliente)
        }
    }
}

inline fun <reified T> HttpRequestBuilder.json(cuerpo: T) {
    contentType(ContentType.Application.Json)
    setBody(cuerpo)
}

const val PASSWORD_PRUEBA = "clave-segura-123"

/** Registra una cuenta nueva con email único y devuelve su sesión. */
suspend fun HttpClient.registrar(nombre: String = "Persona Prueba"): SesionDto {
    val respuesta = post("/auth/registro") {
        json(RegistroRequest(nombre, "${UUID.randomUUID()}@prueba.test", PASSWORD_PRUEBA))
    }
    assertEquals(HttpStatusCode.Created, respuesta.status)
    return respuesta.body()
}

suspend fun HttpClient.crearGrupo(
    sesion: SesionDto,
    nombre: String = "Grupo de prueba",
    miembros: List<String> = listOf("Yo", "Ana", "Luis")
): GrupoDto {
    val respuesta = post("/grupos") {
        bearerAuth(sesion.token)
        json(
            CrearGrupoRequest(
                nombre = nombre,
                icono = "VIAJE",
                miembros = miembros.mapIndexed { i, n -> CrearMiembroRequest(n, esUsuarioActual = i == 0) }
            )
        )
    }
    assertEquals(HttpStatusCode.Created, respuesta.status)
    return respuesta.body()
}
