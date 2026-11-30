package com.entreamigos.backend.routes

import com.entreamigos.backend.model.InterpretarGastoRequest
import com.entreamigos.backend.model.LeerBoletaRequest
import com.entreamigos.backend.service.IaService
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route

fun Route.rutasIa(iaService: IaService) {
    route("/ia") {
        post("/boleta") { call.respond(iaService.leerBoleta(call.receive<LeerBoletaRequest>())) }
        post("/gasto-texto") { call.respond(iaService.interpretarGasto(call.receive<InterpretarGastoRequest>())) }
    }
}
