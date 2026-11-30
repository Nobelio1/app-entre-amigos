package com.entreamigos.backend.api

import com.entreamigos.backend.ia.ModeloIa
import com.entreamigos.backend.model.BoletaLeidaDto
import com.entreamigos.backend.model.ErrorResponse
import com.entreamigos.backend.model.GastoInterpretadoDto
import com.entreamigos.backend.model.InterpretarGastoRequest
import com.entreamigos.backend.model.LeerBoletaRequest
import com.entreamigos.backend.model.MiembroIaDto
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IaApiTest {

    private val imagen = Base64.getEncoder().encodeToString(ByteArray(32))
    private val miembros = listOf(MiembroIaDto(1, "Gino", esUsuarioActual = true), MiembroIaDto(2, "Moisés"))

    private val modeloFalso = ModeloIa { _, partes, _ ->
        if (partes.any { it is com.entreamigos.backend.ia.ParteMensaje.Imagen }) {
            """{"descripcion":"Bembos","monto":45.5,"categoria":"COMIDA","aviso":null}"""
        } else {
            """{"descripcion":"Taxi","monto":30,"categoria":"TRANSPORTE","pagadoPorId":2,"participantesIds":[1,2],"aviso":null}"""
        }
    }

    @Test
    fun `leer boleta y gasto por texto con sesion`() = ApiDePrueba.probar(modeloFalso) { cliente ->
        val sesion = cliente.registrar()

        val boleta = cliente.post("/ia/boleta") { bearerAuth(sesion.token); json(LeerBoletaRequest(imagen)) }
        assertEquals(HttpStatusCode.OK, boleta.status)
        assertEquals(BoletaLeidaDto("Bembos", 45.5, "COMIDA"), boleta.body<BoletaLeidaDto>())

        val texto = cliente.post("/ia/gasto-texto") {
            bearerAuth(sesion.token)
            json(InterpretarGastoRequest("Moi pagó 30 del taxi", miembros))
        }
        assertEquals(HttpStatusCode.OK, texto.status)
        val gasto = texto.body<GastoInterpretadoDto>()
        assertEquals(2, gasto.pagadoPorId)
        assertEquals(listOf(1L, 2L), gasto.participantesIds)
        assertEquals(30.0, gasto.monto)
    }

    @Test
    fun `requiere sesion y valida la entrada`() = ApiDePrueba.probar(modeloFalso) { cliente ->
        val sinSesion = cliente.post("/ia/gasto-texto") { json(InterpretarGastoRequest("taxi 30", miembros)) }
        assertEquals(HttpStatusCode.Unauthorized, sinSesion.status)

        val sesion = cliente.registrar()
        val pdf = cliente.post("/ia/boleta") { bearerAuth(sesion.token); json(LeerBoletaRequest(imagen, "application/pdf")) }
        assertEquals(HttpStatusCode.BadRequest, pdf.status)
    }

    @Test
    fun `sin clave de IA responde 503 con mensaje claro`() = ApiDePrueba.probar(modeloIa = null) { cliente ->
        val sesion = cliente.registrar()
        val respuesta = cliente.post("/ia/gasto-texto") {
            bearerAuth(sesion.token)
            json(InterpretarGastoRequest("Pagué 20 del taxi", miembros))
        }
        assertEquals(HttpStatusCode.ServiceUnavailable, respuesta.status)
        assertTrue("no está configurado" in respuesta.body<ErrorResponse>().error)
    }
}
