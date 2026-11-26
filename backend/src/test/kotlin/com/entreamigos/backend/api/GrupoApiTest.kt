package com.entreamigos.backend.api

import com.entreamigos.backend.model.ActualizarGrupoRequest
import com.entreamigos.backend.model.CrearGrupoRequest
import com.entreamigos.backend.model.CrearMiembroRequest
import com.entreamigos.backend.model.GrupoDto
import com.entreamigos.backend.model.InvitacionDto
import com.entreamigos.backend.model.MiembroDto
import com.entreamigos.backend.model.UnirseGrupoRequest
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GrupoApiTest {

    @Test
    fun `crear grupo vincula al creador y lo lista solo para sus miembros`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar("Ana")
        val extrano = cliente.registrar("Extraño")
        val grupo = cliente.crearGrupo(ana, miembros = listOf("Ana", "Luis"))

        assertEquals(ana.usuario.id, grupo.creadoPor)
        assertEquals(listOf(true, false), grupo.miembros.map { it.esUsuarioActual })
        assertEquals(6, grupo.codigoInvitacion.length)

        val deAna = cliente.get("/grupos") { bearerAuth(ana.token) }.body<List<GrupoDto>>()
        assertTrue(deAna.any { it.id == grupo.id })
        val delExtrano = cliente.get("/grupos") { bearerAuth(extrano.token) }.body<List<GrupoDto>>()
        assertTrue(delExtrano.none { it.id == grupo.id })
        assertEquals(HttpStatusCode.Forbidden, cliente.get("/grupos/${grupo.id}") { bearerAuth(extrano.token) }.status)
    }

    @Test
    fun `validaciones al crear grupo`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar()
        val unMiembro = cliente.post("/grupos") {
            bearerAuth(ana.token)
            json(CrearGrupoRequest(nombre = "Solo", miembros = listOf(CrearMiembroRequest("Ana"))))
        }
        assertEquals(HttpStatusCode.BadRequest, unMiembro.status)

        val sinNombre = cliente.post("/grupos") {
            bearerAuth(ana.token)
            json(CrearGrupoRequest(nombre = "  ", miembros = listOf(CrearMiembroRequest("A"), CrearMiembroRequest("B"))))
        }
        assertEquals(HttpStatusCode.BadRequest, sinNombre.status)
    }

    @Test
    fun `el mismo Idempotency-Key no duplica el grupo`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar()
        val clave = UUID.randomUUID().toString()
        val cuerpo = CrearGrupoRequest(nombre = "Reintento", miembros = listOf(CrearMiembroRequest("Ana", true), CrearMiembroRequest("Bea")))

        val primera = cliente.post("/grupos") { bearerAuth(ana.token); header("Idempotency-Key", clave); json(cuerpo) }
        val segunda = cliente.post("/grupos") { bearerAuth(ana.token); header("Idempotency-Key", clave); json(cuerpo) }

        assertEquals(HttpStatusCode.Created, primera.status)
        assertEquals(HttpStatusCode.OK, segunda.status)
        assertEquals("true", segunda.headers["Idempotent-Replayed"])
        assertEquals(primera.body<GrupoDto>().id, segunda.body<GrupoDto>().id)
    }

    @Test
    fun `unirse con codigo vincula la cuenta al integrante elegido`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar("Ana")
        val luis = cliente.registrar("Luis")
        val grupo = cliente.crearGrupo(ana, miembros = listOf("Ana", "Luis"))

        val invitacion = cliente.get("/grupos/invitacion/${grupo.codigoInvitacion.lowercase()}") { bearerAuth(luis.token) }
            .body<InvitacionDto>()
        val libre = invitacion.miembros.single { !it.vinculado }

        val union = cliente.post("/grupos/unirse") {
            bearerAuth(luis.token)
            json(UnirseGrupoRequest(grupo.codigoInvitacion, libre.id))
        }
        assertEquals(HttpStatusCode.Created, union.status)
        val visto = union.body<GrupoDto>()
        assertEquals(libre.id, visto.miembros.single { it.esUsuarioActual }.id)

        // Otro intento de vincular el mismo integrante: 409
        val otro = cliente.registrar("Otro")
        val choque = cliente.post("/grupos/unirse") {
            bearerAuth(otro.token)
            json(UnirseGrupoRequest(grupo.codigoInvitacion, libre.id))
        }
        assertEquals(HttpStatusCode.Conflict, choque.status)
    }

    @Test
    fun `agregar integrante y rechazar nombre repetido`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar()
        val grupo = cliente.crearGrupo(ana, miembros = listOf("Ana", "Luis"))

        val nuevo = cliente.post("/grupos/${grupo.id}/miembros") { bearerAuth(ana.token); json(CrearMiembroRequest("Carla")) }
        assertEquals(HttpStatusCode.Created, nuevo.status)
        assertNull(nuevo.body<MiembroDto>().usuarioId)

        val repetido = cliente.post("/grupos/${grupo.id}/miembros") { bearerAuth(ana.token); json(CrearMiembroRequest("luis")) }
        assertEquals(HttpStatusCode.BadRequest, repetido.status)
    }

    @Test
    fun `editar grupo cambia solo los campos enviados`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar()
        val grupo = cliente.crearGrupo(ana, nombre = "Antes")

        val editado = cliente.patch("/grupos/${grupo.id}") {
            bearerAuth(ana.token)
            json(ActualizarGrupoRequest(nombre = "Después", icono = "casa"))
        }
        assertEquals(HttpStatusCode.OK, editado.status)
        val dto = editado.body<GrupoDto>()
        assertEquals("Después", dto.nombre)
        assertEquals("CASA", dto.icono)
        assertEquals(grupo.colorHex, dto.colorHex)

        val vacio = cliente.patch("/grupos/${grupo.id}") { bearerAuth(ana.token); json(ActualizarGrupoRequest(nombre = "")) }
        assertEquals(HttpStatusCode.BadRequest, vacio.status)
    }

    @Test
    fun `solo el creador puede eliminar el grupo`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar("Ana")
        val luis = cliente.registrar("Luis")
        val grupo = cliente.crearGrupo(ana, miembros = listOf("Ana", "Luis"))
        cliente.post("/grupos/unirse") { bearerAuth(luis.token); json(UnirseGrupoRequest(grupo.codigoInvitacion)) }

        assertEquals(HttpStatusCode.Forbidden, cliente.delete("/grupos/${grupo.id}") { bearerAuth(luis.token) }.status)
        assertEquals(HttpStatusCode.NoContent, cliente.delete("/grupos/${grupo.id}") { bearerAuth(ana.token) }.status)
        assertEquals(HttpStatusCode.NotFound, cliente.get("/grupos/${grupo.id}") { bearerAuth(ana.token) }.status)
    }

    @Test
    fun `salir del grupo conserva al integrante y borra el grupo cuando no queda nadie`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar("Ana")
        val luis = cliente.registrar("Luis")
        val grupo = cliente.crearGrupo(ana, miembros = listOf("Ana", "Luis"))
        cliente.post("/grupos/unirse") { bearerAuth(luis.token); json(UnirseGrupoRequest(grupo.codigoInvitacion)) }

        assertEquals(HttpStatusCode.NoContent, cliente.post("/grupos/${grupo.id}/salir") { bearerAuth(luis.token) }.status)
        assertEquals(HttpStatusCode.Forbidden, cliente.get("/grupos/${grupo.id}") { bearerAuth(luis.token) }.status)
        val paraAna = cliente.get("/grupos/${grupo.id}") { bearerAuth(ana.token) }.body<GrupoDto>()
        assertEquals(2, paraAna.miembros.size)
        assertNull(paraAna.miembros.single { it.nombre == "Luis" }.usuarioId)

        assertEquals(HttpStatusCode.NoContent, cliente.post("/grupos/${grupo.id}/salir") { bearerAuth(ana.token) }.status)
        val invitacion = cliente.get("/grupos/invitacion/${grupo.codigoInvitacion}") { bearerAuth(ana.token) }
        assertEquals(HttpStatusCode.NotFound, invitacion.status)
    }
}
