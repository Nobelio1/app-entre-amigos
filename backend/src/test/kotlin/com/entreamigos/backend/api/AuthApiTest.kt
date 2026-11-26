package com.entreamigos.backend.api

import com.entreamigos.backend.model.ActualizarPerfilRequest
import com.entreamigos.backend.model.LoginRequest
import com.entreamigos.backend.model.RegistroRequest
import com.entreamigos.backend.model.SesionDto
import com.entreamigos.backend.model.UsuarioDto
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals

class AuthApiTest {

    @Test
    fun `registro y login devuelven un token valido para auth-yo`() = ApiDePrueba.probar { cliente ->
        val registro = cliente.registrar("Ana Pérez")

        val login = cliente.post("/auth/login") { json(LoginRequest(registro.usuario.email, PASSWORD_PRUEBA)) }
        assertEquals(HttpStatusCode.OK, login.status)
        val sesion = login.body<SesionDto>()

        val yo = cliente.get("/auth/yo") { bearerAuth(sesion.token) }
        assertEquals(HttpStatusCode.OK, yo.status)
        assertEquals("Ana Pérez", yo.body<UsuarioDto>().nombre)
    }

    @Test
    fun `email repetido responde 409 sin distinguir mayusculas`() = ApiDePrueba.probar { cliente ->
        val sesion = cliente.registrar()
        val respuesta = cliente.post("/auth/registro") {
            json(RegistroRequest("Otra", sesion.usuario.email.uppercase(), PASSWORD_PRUEBA))
        }
        assertEquals(HttpStatusCode.Conflict, respuesta.status)
    }

    @Test
    fun `contrasena incorrecta o corta`() = ApiDePrueba.probar { cliente ->
        val sesion = cliente.registrar()
        val login = cliente.post("/auth/login") { json(LoginRequest(sesion.usuario.email, "otra-clave-123")) }
        assertEquals(HttpStatusCode.Unauthorized, login.status)

        val corta = cliente.post("/auth/registro") { json(RegistroRequest("X", "x@prueba.test", "123")) }
        assertEquals(HttpStatusCode.BadRequest, corta.status)
    }

    @Test
    fun `sin token las rutas protegidas responden 401`() = ApiDePrueba.probar { cliente ->
        assertEquals(HttpStatusCode.Unauthorized, cliente.get("/grupos").status)
        assertEquals(HttpStatusCode.Unauthorized, cliente.get("/auth/yo") { bearerAuth("token-falso") }.status)
    }

    @Test
    fun `editar perfil cambia nombre y color`() = ApiDePrueba.probar { cliente ->
        val sesion = cliente.registrar("Nombre Viejo")

        val respuesta = cliente.patch("/auth/yo") {
            bearerAuth(sesion.token)
            json(ActualizarPerfilRequest(nombre = "  Nombre Nuevo ", colorAvatarHex = "#42A5F5"))
        }
        assertEquals(HttpStatusCode.OK, respuesta.status)
        val usuario = respuesta.body<UsuarioDto>()
        assertEquals("Nombre Nuevo", usuario.nombre)
        assertEquals("#42A5F5", usuario.colorAvatarHex)
        assertEquals(sesion.usuario.email, usuario.email)

        val invalido = cliente.patch("/auth/yo") {
            bearerAuth(sesion.token)
            json(ActualizarPerfilRequest(colorAvatarHex = "azul"))
        }
        assertEquals(HttpStatusCode.BadRequest, invalido.status)
    }
}
