package com.entreamigos.backend.api

import com.entreamigos.backend.model.ActividadDto
import com.entreamigos.backend.model.CrearGastoRequest
import com.entreamigos.backend.model.CrearPagoRequest
import com.entreamigos.backend.model.EstadisticasDto
import com.entreamigos.backend.model.GastoDto
import com.entreamigos.backend.model.PagoDto
import com.entreamigos.backend.model.SaldosDto
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.http.HttpStatusCode
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GastoApiTest {

    @Test
    fun `registrar gasto reparte sin perder centimos y calcula saldos`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar()
        val grupo = cliente.crearGrupo(ana)
        val (yo, a, l) = grupo.miembros.map { it.id }

        val respuesta = cliente.post("/grupos/${grupo.id}/gastos") {
            bearerAuth(ana.token)
            json(CrearGastoRequest("Cena", 100.0, yo, "comida", listOf(yo, a, l)))
        }
        assertEquals(HttpStatusCode.Created, respuesta.status)
        val gasto = respuesta.body<GastoDto>()
        assertEquals("COMIDA", gasto.categoria)
        assertEquals(listOf(33.34, 33.33, 33.33), gasto.participantes.map { it.montoAsignado })

        val saldos = cliente.get("/grupos/${grupo.id}/saldos") { bearerAuth(ana.token) }.body<SaldosDto>()
        assertEquals(66.66, saldos.balances.single { it.miembroId == yo }.balance)
        assertEquals(2, saldos.deudas.size)
        assertTrue(saldos.deudas.all { it.acreedorId == yo })

        val estadisticas = cliente.get("/grupos/${grupo.id}/estadisticas") { bearerAuth(ana.token) }.body<EstadisticasDto>()
        assertEquals(100.0, estadisticas.total)
        assertEquals(100.0, estadisticas.categorias.single().porcentaje)
    }

    @Test
    fun `validaciones del gasto`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar()
        val grupo = cliente.crearGrupo(ana)
        val yo = grupo.miembros.first().id
        val casos = listOf(
            CrearGastoRequest("", 10.0, yo, "OTROS", listOf(yo)),
            CrearGastoRequest("Taxi", 0.0, yo, "OTROS", listOf(yo)),
            CrearGastoRequest("Taxi", 10.0, yo, "OTROS", emptyList()),
            CrearGastoRequest("Taxi", 10.0, yo, "VIAJES", listOf(yo)),
            CrearGastoRequest("Taxi", 10.0, 999_999, "OTROS", listOf(yo))
        )
        for (caso in casos) {
            val r = cliente.post("/grupos/${grupo.id}/gastos") { bearerAuth(ana.token); json(caso) }
            assertEquals(HttpStatusCode.BadRequest, r.status, "Debía rechazar $caso")
        }
    }

    @Test
    fun `reintento con la misma clave no duplica el gasto`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar()
        val grupo = cliente.crearGrupo(ana)
        val yo = grupo.miembros.first().id
        val clave = UUID.randomUUID().toString()
        val cuerpo = CrearGastoRequest("Taxi", 20.0, yo, "TRANSPORTE", grupo.miembros.map { it.id })

        repeat(2) {
            cliente.post("/grupos/${grupo.id}/gastos") { bearerAuth(ana.token); header("Idempotency-Key", clave); json(cuerpo) }
        }
        val gastos = cliente.get("/grupos/${grupo.id}/gastos") { bearerAuth(ana.token) }.body<List<GastoDto>>()
        assertEquals(1, gastos.size)
    }

    @Test
    fun `editar y eliminar gasto`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar()
        val grupo = cliente.crearGrupo(ana)
        val (yo, a) = grupo.miembros.map { it.id }
        val gasto = cliente.post("/grupos/${grupo.id}/gastos") {
            bearerAuth(ana.token)
            json(CrearGastoRequest("Hotel", 90.0, yo, "HOSPEDAJE", grupo.miembros.map { it.id }))
        }.body<GastoDto>()

        val editado = cliente.put("/grupos/${grupo.id}/gastos/${gasto.id}") {
            bearerAuth(ana.token)
            json(CrearGastoRequest("Hotel 2 noches", 50.0, a, "HOSPEDAJE", listOf(yo, a)))
        }
        assertEquals(HttpStatusCode.OK, editado.status)
        val dto = editado.body<GastoDto>()
        assertEquals(listOf(25.0, 25.0), dto.participantes.map { it.montoAsignado })
        assertEquals(gasto.fecha, dto.fecha)

        assertEquals(HttpStatusCode.NoContent, cliente.delete("/grupos/${grupo.id}/gastos/${gasto.id}") { bearerAuth(ana.token) }.status)
        assertEquals(HttpStatusCode.NotFound, cliente.delete("/grupos/${grupo.id}/gastos/${gasto.id}") { bearerAuth(ana.token) }.status)
    }

    @Test
    fun `liquidar y deshacer un pago restaura los saldos`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar()
        val grupo = cliente.crearGrupo(ana, miembros = listOf("Ana", "Luis"))
        val (yo, luis) = grupo.miembros.map { it.id }
        cliente.post("/grupos/${grupo.id}/gastos") {
            bearerAuth(ana.token)
            json(CrearGastoRequest("Entradas", 40.0, yo, "ENTRETENIMIENTO", listOf(yo, luis)))
        }

        val pago = cliente.post("/grupos/${grupo.id}/pagos") {
            bearerAuth(ana.token)
            json(CrearPagoRequest(deudorId = luis, acreedorId = yo, monto = 20.0))
        }.body<PagoDto>()
        val saldado = cliente.get("/grupos/${grupo.id}/saldos") { bearerAuth(ana.token) }.body<SaldosDto>()
        assertTrue(saldado.deudas.isEmpty())

        val actividad = cliente.get("/grupos/${grupo.id}/actividad") { bearerAuth(ana.token) }.body<List<ActividadDto>>()
        assertEquals(setOf("GASTO", "PAGO"), actividad.map { it.tipo }.toSet())

        assertEquals(HttpStatusCode.NoContent, cliente.delete("/grupos/${grupo.id}/pagos/${pago.id}") { bearerAuth(ana.token) }.status)
        val restaurado = cliente.get("/grupos/${grupo.id}/saldos") { bearerAuth(ana.token) }.body<SaldosDto>()
        assertEquals(20.0, restaurado.deudas.single().monto)
        assertEquals(HttpStatusCode.NotFound, cliente.delete("/grupos/${grupo.id}/pagos/${pago.id}") { bearerAuth(ana.token) }.status)
    }

    @Test
    fun `pagos invalidos`() = ApiDePrueba.probar { cliente ->
        val ana = cliente.registrar()
        val grupo = cliente.crearGrupo(ana)
        val (yo, a) = grupo.miembros.map { it.id }
        val mismo = cliente.post("/grupos/${grupo.id}/pagos") { bearerAuth(ana.token); json(CrearPagoRequest(yo, yo, 5.0)) }
        val negativo = cliente.post("/grupos/${grupo.id}/pagos") { bearerAuth(ana.token); json(CrearPagoRequest(a, yo, -1.0)) }
        assertEquals(HttpStatusCode.BadRequest, mismo.status)
        assertEquals(HttpStatusCode.BadRequest, negativo.status)
    }
}
