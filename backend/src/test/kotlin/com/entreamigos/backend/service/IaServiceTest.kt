package com.entreamigos.backend.service

import com.entreamigos.backend.ia.ModeloIa
import com.entreamigos.backend.ia.ParteMensaje
import com.entreamigos.backend.model.InterpretarGastoRequest
import com.entreamigos.backend.model.LeerBoletaRequest
import com.entreamigos.backend.model.MiembroIaDto
import kotlinx.coroutines.runBlocking
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IaServiceTest {

    private class ModeloFalso(var respuesta: String) : ModeloIa {
        var partes: List<ParteMensaje> = emptyList()
        var esquema: Map<String, Any> = emptyMap()

        override suspend fun generarJson(instrucciones: String, partes: List<ParteMensaje>, esquema: Map<String, Any>): String {
            this.partes = partes
            this.esquema = esquema
            return respuesta
        }
    }

    private val imagen = Base64.getEncoder().encodeToString(ByteArray(64) { it.toByte() })
    private val miembros = listOf(
        MiembroIaDto(10, "Gino", esUsuarioActual = true),
        MiembroIaDto(11, "Moisés"),
        MiembroIaDto(12, "Marycielo")
    )

    @Test
    fun `boleta legible devuelve monto redondeado y categoria valida`() = runBlocking {
        val modelo = ModeloFalso("""{"descripcion":"  Pizza   Hut ","monto":89.905,"categoria":"comida","aviso":null}""")
        val leida = IaService(modelo).leerBoleta(LeerBoletaRequest(imagen, "image/jpeg"))

        assertEquals("Pizza Hut", leida.descripcion)
        assertEquals(89.91, leida.monto)
        assertEquals("COMIDA", leida.categoria)
        assertNull(leida.aviso)
        val parteImagen = modelo.partes.filterIsInstance<ParteMensaje.Imagen>().single()
        assertEquals("image/jpeg", parteImagen.tipoMime)
        assertEquals(imagen, parteImagen.base64)
        assertEquals(false, modelo.esquema["additionalProperties"])
    }

    @Test
    fun `boleta sin total avisa y categoria desconocida pasa a OTROS`() = runBlocking {
        val modelo = ModeloFalso("""{"descripcion":"","monto":null,"categoria":"VIAJES","aviso":null}""")
        val leida = IaService(modelo).leerBoleta(LeerBoletaRequest("data:image/png;base64,$imagen", "image/png"))

        assertNull(leida.monto)
        assertEquals("Compra", leida.descripcion)
        assertEquals("OTROS", leida.categoria)
        assertNotNull(leida.aviso)
        Unit
    }

    @Test
    fun `boleta con montos negativos o cero se descartan`() = runBlocking {
        val modelo = ModeloFalso("""{"descripcion":"Tienda","monto":-5,"categoria":"OTROS","aviso":"Revisa"}""")
        val leida = IaService(modelo).leerBoleta(LeerBoletaRequest(imagen))
        assertNull(leida.monto)
        assertEquals("Revisa", leida.aviso)
    }

    @Test
    fun `validaciones de la imagen`() {
        val servicio = IaService(ModeloFalso("{}"))
        val grande = Base64.getEncoder().encodeToString(ByteArray(IaService.MAX_BYTES_IMAGEN + 1))
        listOf(
            LeerBoletaRequest(imagen, "application/pdf"),
            LeerBoletaRequest("", "image/jpeg"),
            LeerBoletaRequest("esto no es base64!!", "image/jpeg"),
            LeerBoletaRequest(grande, "image/jpeg")
        ).forEach { request ->
            assertFailsWith<SolicitudInvalidaException>(request.tipoMime) { runBlocking { servicio.leerBoleta(request) } }
        }
    }

    @Test
    fun `texto libre se traduce a ids del grupo`() = runBlocking {
        val modelo = ModeloFalso(
            """{"descripcion":"Cena","monto":120,"categoria":"COMIDA","pagadoPorId":10,"participantesIds":[10,11,11],"aviso":null}"""
        )
        val gasto = IaService(modelo).interpretarGasto(InterpretarGastoRequest("Pagué 120 de la cena entre Moi y yo", miembros))

        assertEquals("Cena", gasto.descripcion)
        assertEquals(120.0, gasto.monto)
        assertEquals("COMIDA", gasto.categoria)
        assertEquals(10, gasto.pagadoPorId)
        assertEquals(listOf(10L, 11L), gasto.participantesIds)
        val mensaje = (modelo.partes.single() as ParteMensaje.Texto).texto
        assertTrue("id 10: Gino (es quien escribe" in mensaje)
        assertTrue("<texto>\nPagué 120 de la cena entre Moi y yo\n</texto>" in mensaje)
    }

    @Test
    fun `ids inventados por el modelo se descartan`() = runBlocking {
        val modelo = ModeloFalso(
            """{"descripcion":"Taxi","monto":30,"categoria":"TRANSPORTE","pagadoPorId":99,"participantesIds":[98,99],"aviso":null}"""
        )
        val gasto = IaService(modelo).interpretarGasto(InterpretarGastoRequest("taxi 30", miembros))

        assertEquals(10, gasto.pagadoPorId)
        assertEquals(listOf(10L, 11L, 12L), gasto.participantesIds)
    }

    @Test
    fun `texto sin monto avisa`() = runBlocking {
        val modelo = ModeloFalso(
            """{"descripcion":"Entradas al cine","monto":null,"categoria":"ENTRETENIMIENTO","pagadoPorId":11,"participantesIds":[],"aviso":null}"""
        )
        val gasto = IaService(modelo).interpretarGasto(InterpretarGastoRequest("Moisés pagó el cine", miembros))
        assertNull(gasto.monto)
        assertEquals(11, gasto.pagadoPorId)
        assertNotNull(gasto.aviso)
        Unit
    }

    @Test
    fun `validaciones del texto`() {
        val servicio = IaService(ModeloFalso("{}"))
        listOf(
            InterpretarGastoRequest("hi", miembros),
            InterpretarGastoRequest("x".repeat(IaService.MAX_CARACTERES_TEXTO + 1), miembros),
            InterpretarGastoRequest("Pagué 20 de taxi", emptyList()),
            InterpretarGastoRequest("Pagué 20 de taxi", listOf(MiembroIaDto(1, "A"), MiembroIaDto(1, "B")))
        ).forEach { request ->
            assertFailsWith<SolicitudInvalidaException> { runBlocking { servicio.interpretarGasto(request) } }
        }
    }

    @Test
    fun `respuesta que no es JSON da error controlado`() {
        val servicio = IaService(ModeloFalso("lo siento, no puedo"))
        assertFailsWith<ServicioNoDisponibleException> {
            runBlocking { servicio.interpretarGasto(InterpretarGastoRequest("Pagué 20 de taxi", miembros)) }
        }
    }

    @Test
    fun `sin clave configurada responde servicio no disponible`() {
        assertFailsWith<ServicioNoDisponibleException> {
            runBlocking { IaService(null).interpretarGasto(InterpretarGastoRequest("Pagué 20 de taxi", miembros)) }
        }
    }
}
