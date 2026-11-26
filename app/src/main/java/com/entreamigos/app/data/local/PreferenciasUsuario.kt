package com.entreamigos.app.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TemaApp(val titulo: String) {
    SISTEMA("Según el sistema"),
    CLARO("Claro"),
    OSCURO("Oscuro")
}

/** Ajustes del dispositivo (no dependen de la cuenta) guardados en SharedPreferences. */
class PreferenciasUsuario(context: Context) {

    private val prefs = context.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    private val _ultimaVistaNotificaciones = MutableStateFlow(prefs.getLong(CLAVE_ULTIMA_VISTA, 0L))
    val ultimaVistaNotificaciones: StateFlow<Long> = _ultimaVistaNotificaciones.asStateFlow()

    private val _tema = MutableStateFlow(
        TemaApp.entries.firstOrNull { it.name == prefs.getString(CLAVE_TEMA, null) } ?: TemaApp.SISTEMA
    )
    val tema: StateFlow<TemaApp> = _tema.asStateFlow()

    private val _notificaciones = MutableStateFlow(prefs.getBoolean(CLAVE_NOTIFICACIONES, true))
    /** Avisos al registrar un gasto y cuando otro integrante agrega uno. */
    val notificaciones: StateFlow<Boolean> = _notificaciones.asStateFlow()

    private val _sincronizacionSegundoPlano = MutableStateFlow(prefs.getBoolean(CLAVE_SEGUNDO_PLANO, true))
    val sincronizacionSegundoPlano: StateFlow<Boolean> = _sincronizacionSegundoPlano.asStateFlow()

    fun marcarNotificacionesVistas(momento: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(CLAVE_ULTIMA_VISTA, momento).apply()
        _ultimaVistaNotificaciones.value = momento
    }

    fun cambiarTema(tema: TemaApp) {
        prefs.edit().putString(CLAVE_TEMA, tema.name).apply()
        _tema.value = tema
    }

    fun cambiarNotificaciones(activas: Boolean) {
        prefs.edit().putBoolean(CLAVE_NOTIFICACIONES, activas).apply()
        _notificaciones.value = activas
    }

    fun cambiarSincronizacionSegundoPlano(activa: Boolean) {
        prefs.edit().putBoolean(CLAVE_SEGUNDO_PLANO, activa).apply()
        _sincronizacionSegundoPlano.value = activa
    }

    private companion object {
        const val ARCHIVO = "entreamigos_preferencias"
        const val CLAVE_ULTIMA_VISTA = "ultima_vista_notificaciones"
        const val CLAVE_TEMA = "tema"
        const val CLAVE_NOTIFICACIONES = "notificaciones"
        const val CLAVE_SEGUNDO_PLANO = "sincronizacion_segundo_plano"
    }
}
