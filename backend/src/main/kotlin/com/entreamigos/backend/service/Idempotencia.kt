package com.entreamigos.backend.service

import com.entreamigos.backend.db.DatabaseFactory.consulta
import com.entreamigos.backend.db.esViolacionDeUnicidad

suspend fun <T> crearIdempotente(clave: String?, buscar: (String) -> T?, crear: () -> T): Creado<T> {
    if (clave == null) return Creado(consulta { crear() }, nuevo = true)
    consulta { buscar(clave) }?.let { return Creado(it, nuevo = false) }
    return try {
        Creado(consulta { crear() }, nuevo = true)
    } catch (e: Exception) {
        if (!e.esViolacionDeUnicidad()) throw e
        consulta { buscar(clave) }?.let { Creado(it, nuevo = false) } ?: throw e
    }
}
