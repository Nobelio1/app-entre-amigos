package com.entreamigos.backend.ia

sealed interface ParteMensaje {
    data class Texto(val texto: String) : ParteMensaje

    data class Imagen(val base64: String, val tipoMime: String) : ParteMensaje
}

fun interface ModeloIa {
    suspend fun generarJson(instrucciones: String, partes: List<ParteMensaje>, esquema: Map<String, Any>): String
}
