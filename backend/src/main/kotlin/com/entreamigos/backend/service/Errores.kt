package com.entreamigos.backend.service

class RecursoNoEncontradoException(mensaje: String) : RuntimeException(mensaje)

class SolicitudInvalidaException(mensaje: String) : RuntimeException(mensaje)

class NoAutenticadoException(mensaje: String) : RuntimeException(mensaje)

class SinPermisoException(mensaje: String) : RuntimeException(mensaje)

class ServicioNoDisponibleException(mensaje: String) : RuntimeException(mensaje)

class ConflictoException(mensaje: String) : RuntimeException(mensaje)

inline fun validar(condicion: Boolean, mensaje: () -> String) {
    if (!condicion) throw SolicitudInvalidaException(mensaje())
}

data class Creado<T>(val valor: T, val nuevo: Boolean)
