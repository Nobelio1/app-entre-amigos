package com.entreamigos.app.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.entreamigos.app.EntreAmigosApp
import com.entreamigos.app.data.model.Resource
import com.entreamigos.app.data.model.TipoError
import com.entreamigos.app.data.repository.GastoNuevo
import com.entreamigos.app.notification.NotificationHelper
import com.entreamigos.app.util.CurrencyFormatter
import java.util.concurrent.TimeUnit

/**
 * Sincroniza cada [INTERVALO_MINUTOS] aunque la app esté cerrada: sube los cambios hechos sin
 * conexión y descarga lo que registraron los demás integrantes, avisando con una notificación
 * de los gastos nuevos de otros (si el usuario las tiene activadas).
 */
class SincronizacionWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as EntreAmigosApp).container
        if (container.sesionManager.token == null) return Result.success()

        val resultado = container.sincronizacionRepository.sincronizar { nuevos ->
            if (container.preferencias.notificaciones.value) notificar(nuevos)
        }
        return when {
            resultado is Resource.Success -> Result.success()
            // Sin red o servidor caído: WorkManager reintenta con espera exponencial
            resultado is Resource.Error && (resultado.tipo == TipoError.SIN_CONEXION || resultado.tipo == TipoError.SERVIDOR) ->
                Result.retry()
            else -> Result.success()
        }
    }

    private fun notificar(nuevos: List<GastoNuevo>) {
        if (nuevos.size == 1) {
            val gasto = nuevos.single()
            NotificationHelper.notificar(
                applicationContext,
                titulo = "Nuevo gasto en ${gasto.grupo}",
                mensaje = "${gasto.pagadoPor} registró \"${gasto.descripcion}\" por ${CurrencyFormatter.formatear(gasto.monto)}"
            )
        } else {
            val grupos = nuevos.map { it.grupo }.distinct()
            NotificationHelper.notificar(
                applicationContext,
                titulo = "${nuevos.size} gastos nuevos",
                mensaje = "En " + grupos.joinToString() + ". Abre EntreAmigos para ver tus saldos."
            )
        }
    }

    companion object {
        private const val NOMBRE = "sincronizacion-periodica"
        const val INTERVALO_MINUTOS = 15L

        fun programar(contexto: Context) {
            val solicitud = PeriodicWorkRequestBuilder<SincronizacionWorker>(INTERVALO_MINUTOS, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(contexto)
                .enqueueUniquePeriodicWork(NOMBRE, ExistingPeriodicWorkPolicy.KEEP, solicitud)
        }

        fun cancelar(contexto: Context) {
            WorkManager.getInstance(contexto).cancelUniqueWork(NOMBRE)
        }
    }
}
