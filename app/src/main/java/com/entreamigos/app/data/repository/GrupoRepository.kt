package com.entreamigos.app.data.repository

import androidx.room.withTransaction
import com.entreamigos.app.data.local.AppDatabase
import com.entreamigos.app.data.local.SesionManager
import com.entreamigos.app.data.local.dao.GastoDao
import com.entreamigos.app.data.local.dao.GrupoDao
import com.entreamigos.app.data.local.dao.MiembroDao
import com.entreamigos.app.data.local.dao.PagoDao
import com.entreamigos.app.data.local.entity.GastoEntity
import com.entreamigos.app.data.local.entity.GastoParticipanteEntity
import com.entreamigos.app.data.local.entity.GrupoEntity
import com.entreamigos.app.data.local.entity.GrupoIcono
import com.entreamigos.app.data.local.entity.MiembroEntity
import com.entreamigos.app.data.local.entity.PagoEntity
import com.entreamigos.app.data.model.Resource
import com.entreamigos.app.data.model.ResumenGeneral
import com.entreamigos.app.data.model.ResumenGrupo
import com.entreamigos.app.data.model.TipoError
import com.entreamigos.app.data.remote.EntreAmigosApi
import com.entreamigos.app.data.remote.RemoteDataSource
import com.entreamigos.app.data.remote.dto.ActualizarGrupoRequest
import com.entreamigos.app.util.BalanceCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class GrupoRepository(
    private val database: AppDatabase,
    private val grupoDao: GrupoDao,
    private val miembroDao: MiembroDao,
    private val gastoDao: GastoDao,
    private val pagoDao: PagoDao,
    private val sincronizacion: SincronizacionRepository,
    private val sesion: SesionManager,
    private val remoto: RemoteDataSource
) {

    fun observarGrupos(): Flow<List<GrupoEntity>> = grupoDao.observarGrupos()

    fun observarGrupo(grupoId: Long): Flow<GrupoEntity?> = grupoDao.observarGrupo(grupoId)

    fun observarMiembros(grupoId: Long): Flow<List<MiembroEntity>> = miembroDao.observarMiembros(grupoId)

    suspend fun crearGrupo(nombre: String, icono: GrupoIcono, colorHex: String, nombresMiembros: List<String>): Long {
        val grupoId = database.withTransaction {
            val id = grupoDao.insertar(GrupoEntity(nombre = nombre, icono = icono, colorHex = colorHex))
            val miembros = nombresMiembros.mapIndexed { index, nombreMiembro ->
                MiembroEntity(
                    grupoId = id,
                    nombre = nombreMiembro,
                    esUsuarioActual = index == 0,
                    usuarioId = sesion.sesion.value?.usuarioId.takeIf { index == 0 },
                    colorAvatarHex = PALETA_AVATARES[index % PALETA_AVATARES.size]
                )
            }
            miembroDao.insertarTodos(miembros)
            id
        }
        sincronizacion.subirPendientesEnSegundoPlano()
        return grupoId
    }

    /**
     * Agrega un integrante (sin cuenta) a un grupo existente. Funciona sin conexión: queda
     * pendiente y se sube con `POST /grupos/{id}/miembros`.
     */
    suspend fun agregarMiembro(grupoId: Long, nombre: String): Resource<Unit> {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return Resource.Error("Escribe el nombre del integrante", TipoError.SOLICITUD_INVALIDA)
        if (limpio.length > 80) return Resource.Error("El nombre no puede superar 80 caracteres", TipoError.SOLICITUD_INVALIDA)
        database.withTransaction {
            if (miembroDao.contarConNombre(grupoId, limpio) > 0) return@withTransaction false
            val existentes = miembroDao.obtenerMiembros(grupoId).size
            miembroDao.insertar(
                MiembroEntity(
                    grupoId = grupoId,
                    nombre = limpio,
                    colorAvatarHex = PALETA_AVATARES[existentes % PALETA_AVATARES.size]
                )
            )
            true
        }.let { agregado ->
            if (!agregado) return Resource.Error("Ya hay un integrante llamado $limpio", TipoError.SOLICITUD_INVALIDA)
        }
        sincronizacion.subirPendientesEnSegundoPlano()
        return Resource.Success(Unit)
    }

    /**
     * Cambia nombre e ícono. Si el grupo aún no llegó al servidor basta con editarlo aquí (el
     * POST pendiente llevará los datos nuevos); si ya está, el cambio necesita conexión.
     */
    suspend fun actualizarGrupo(grupoId: Long, nombre: String, icono: GrupoIcono): Resource<Unit> {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return Resource.Error("El nombre del grupo es obligatorio", TipoError.SOLICITUD_INVALIDA)
        if (limpio.length > 120) return Resource.Error("El nombre no puede superar 120 caracteres", TipoError.SOLICITUD_INVALIDA)
        val grupo = grupoDao.obtener(grupoId) ?: return Resource.Error("El grupo ya no existe", TipoError.NO_ENCONTRADO)
        val remoteId = grupo.remoteId
        if (remoteId == null) {
            grupoDao.actualizar(grupo.copy(nombre = limpio, icono = icono))
            return Resource.Success(Unit)
        }
        return when (val r = remoto.llamar { actualizarGrupo(remoteId, ActualizarGrupoRequest(nombre = limpio, icono = icono.name)) }) {
            is Resource.Success -> {
                grupoDao.obtener(grupoId)?.let {
                    grupoDao.actualizar(it.copy(nombre = r.data.nombre, icono = GrupoIcono.desdeNombre(r.data.icono)))
                }
                Resource.Success(Unit)
            }
            is Resource.Error -> r.conMensajeSinConexion("Necesitas conexión para editar el grupo")
            Resource.Loading -> Resource.Loading
        }
    }

    /** Solo quien creó el grupo puede eliminarlo (los grupos que aún no se subieron, siempre). */
    fun puedeEliminar(grupo: GrupoEntity): Boolean =
        grupo.remoteId == null || grupo.creadoPor == null || grupo.creadoPor == sesion.sesion.value?.usuarioId

    /** Elimina el grupo para todos sus integrantes, con sus gastos y pagos. */
    suspend fun eliminarGrupo(grupoId: Long): Resource<Unit> =
        quitarGrupo(grupoId, "Necesitas conexión para eliminar el grupo") { eliminarGrupo(it) }

    /**
     * Sale del grupo: en el servidor tu integrante se conserva (sin cuenta) para no alterar los
     * saldos del resto, y el grupo desaparece de este dispositivo.
     */
    suspend fun salirDelGrupo(grupoId: Long): Resource<Unit> =
        quitarGrupo(grupoId, "Necesitas conexión para salir del grupo") { salirDelGrupo(it) }

    private suspend fun quitarGrupo(
        grupoId: Long,
        mensajeSinConexion: String,
        llamada: suspend EntreAmigosApi.(Long) -> Unit
    ): Resource<Unit> = sincronizacion.sinSincronizarALaVez {
        val grupo = grupoDao.obtener(grupoId) ?: return@sinSincronizarALaVez Resource.Success(Unit)
        val remoteId = grupo.remoteId
        if (remoteId != null) {
            val r = remoto.llamar { llamada(remoteId) }
            // 404: el grupo ya no existe en el servidor, el objetivo se cumplió igual
            if (r is Resource.Error && r.tipo != TipoError.NO_ENCONTRADO) {
                return@sinSincronizarALaVez r.conMensajeSinConexion(mensajeSinConexion)
            }
        }
        grupoDao.eliminar(grupo)
        Resource.Success(Unit)
    }

    private fun Resource.Error.conMensajeSinConexion(mensaje: String) =
        if (tipo == TipoError.SIN_CONEXION) copy(mensaje = mensaje) else this

    fun observarResumenGrupos(): Flow<List<ResumenGrupo>> =
        combine(
            grupoDao.observarGrupos(),
            miembroDao.observarTodosLosMiembros(),
            gastoDao.observarTodosLosGastos(),
            gastoDao.observarTodosLosParticipantes(),
            pagoDao.observarTodosLosPagos()
        ) { grupos: List<GrupoEntity>,
            todosMiembros: List<MiembroEntity>,
            todosGastos: List<GastoEntity>,
            todasParticipaciones: List<GastoParticipanteEntity>,
            todosPagos: List<PagoEntity> ->

            grupos.map { grupo ->
                val miembrosDelGrupo = todosMiembros.filter { it.grupoId == grupo.id }
                val gastosDelGrupo = todosGastos.filter { it.grupoId == grupo.id }
                val idsGastos = gastosDelGrupo.map { it.id }.toSet()
                val participacionesDelGrupo = todasParticipaciones.filter { it.gastoId in idsGastos }
                val pagosDelGrupo = todosPagos.filter { it.grupoId == grupo.id }

                val balances = BalanceCalculator.calcularBalancesNetos(
                    miembrosDelGrupo, gastosDelGrupo, participacionesDelGrupo, pagosDelGrupo
                )
                val usuarioActual = miembrosDelGrupo.firstOrNull { it.esUsuarioActual }
                val balanceUsuario = usuarioActual?.let { balances[it.id] } ?: 0.0

                ResumenGrupo(
                    grupoId = grupo.id,
                    nombre = grupo.nombre,
                    icono = grupo.icono,
                    colorHex = grupo.colorHex,
                    numeroMiembros = miembrosDelGrupo.size,
                    balanceUsuarioActual = BalanceCalculator.redondear(balanceUsuario)
                )
            }
        }

    fun observarResumenGeneral(): Flow<ResumenGeneral> =
        combine(
            gastoDao.observarTodosLosGastos(),
            observarResumenGrupos()
        ) { gastos, resumenes ->
            val totalGastado = gastos.sumOf { it.monto }
            val totalTeDeben = resumenes.filter { it.balanceUsuarioActual > 0 }
                .sumOf { it.balanceUsuarioActual }
            val totalDebes = resumenes.filter { it.balanceUsuarioActual < 0 }
                .sumOf { -it.balanceUsuarioActual }
            ResumenGeneral(
                totalGastado = BalanceCalculator.redondear(totalGastado),
                totalTeDeben = BalanceCalculator.redondear(totalTeDeben),
                totalDebes = BalanceCalculator.redondear(totalDebes)
            )
        }

    /** Primer nombre del usuario autenticado, para el saludo de inicio. */
    fun observarNombreUsuarioActual(): Flow<String?> = sesion.sesion.map { it?.primerNombre }

    /** Nombre con el que el usuario aparece por defecto al crear un grupo. */
    fun nombreUsuarioActual(): String? = sesion.sesion.value?.nombre

    companion object {
        val PALETA_AVATARES = listOf("#EF5350", "#42A5F5", "#66BB6A", "#AB47BC", "#FFA726", "#26C6DA")
    }
}
