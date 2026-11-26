package com.entreamigos.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.entreamigos.app.data.local.entity.GrupoEntity
import com.entreamigos.app.data.local.entity.GrupoIcono
import com.entreamigos.app.data.local.entity.MiembroEntity
import com.entreamigos.app.data.model.Deuda
import com.entreamigos.app.data.model.EstadoConexion
import com.entreamigos.app.data.model.Resource
import com.entreamigos.app.data.model.EstadisticaCategoria
import com.entreamigos.app.data.model.Gasto
import com.entreamigos.app.data.model.Pago
import com.entreamigos.app.data.repository.GastoRepository
import com.entreamigos.app.data.repository.GrupoRepository
import com.entreamigos.app.data.repository.SincronizacionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GrupoDetailUiState(
    val grupo: GrupoEntity? = null,
    val miembros: List<MiembroEntity> = emptyList(),
    val gastos: List<Gasto> = emptyList(),
    val deudas: List<Deuda> = emptyList(),
    val estadisticas: List<EstadisticaCategoria> = emptyList(),
    val pagos: List<Pago> = emptyList(),
    /** Solo quien creó el grupo puede eliminarlo. */
    val puedeEliminar: Boolean = false
) {
    val balanceUsuarioActual: Double
        get() {
            val usuario = miembros.firstOrNull { it.esUsuarioActual } ?: return 0.0
            val leDeben = deudas.filter { it.acreedor.id == usuario.id }.sumOf { it.monto }
            val debe = deudas.filter { it.deudor.id == usuario.id }.sumOf { it.monto }
            return leDeben - debe
        }

    val deudasQueLeDebenAlUsuario: List<Deuda>
        get() {
            val usuarioId = miembros.firstOrNull { it.esUsuarioActual }?.id ?: return emptyList()
            return deudas.filter { it.acreedor.id == usuarioId }
        }

    val deudasQueElUsuarioDebe: List<Deuda>
        get() {
            val usuarioId = miembros.firstOrNull { it.esUsuarioActual }?.id ?: return emptyList()
            return deudas.filter { it.deudor.id == usuarioId }
        }
}

data class AccionesGrupoState(
    val ocupado: Boolean = false,
    val error: String? = null,
    /** La última acción terminó bien (para cerrar su diálogo). */
    val completada: Boolean = false,
    /** Saliste del grupo o lo eliminaste: hay que volver atrás. */
    val grupoCerrado: Boolean = false
)

class GrupoDetailViewModel(
    private val grupoId: Long,
    private val grupoRepository: GrupoRepository,
    private val gastoRepository: GastoRepository,
    private val sincronizacion: SincronizacionRepository
) : ViewModel() {

    val uiState: StateFlow<Resource<GrupoDetailUiState>> = combine(
        combine(
            grupoRepository.observarGrupo(grupoId),
            grupoRepository.observarMiembros(grupoId),
            gastoRepository.observarGastosDeGrupo(grupoId),
            gastoRepository.observarDeudasDeGrupo(grupoId),
            gastoRepository.observarEstadisticasDeGrupo(grupoId)
        ) { grupo, miembros, gastos, deudas, estadisticas ->
            grupo?.let {
                GrupoDetailUiState(
                    grupo = it,
                    miembros = miembros,
                    gastos = gastos,
                    deudas = deudas,
                    estadisticas = estadisticas,
                    puedeEliminar = grupoRepository.puedeEliminar(it)
                )
            }
        },
        gastoRepository.observarPagosDeGrupo(grupoId)
    ) { estado, pagos ->
        if (estado == null) Resource.Error("Este grupo ya no existe")
        else Resource.Success(estado.copy(pagos = pagos))
    }
        .catch { emit(Resource.Error("No se pudo cargar el grupo")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource.Loading)

    val conexion: StateFlow<EstadoConexion> = sincronizacion.estadoConexion
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoConexion())

    private val _acciones = MutableStateFlow(AccionesGrupoState())
    /** Estado de las acciones del menú (agregar integrante, editar, salir, eliminar). */
    val acciones: StateFlow<AccionesGrupoState> = _acciones.asStateFlow()

    fun refrescar() = sincronizacion.sincronizarEnSegundoPlano()

    fun agregarMiembro(nombre: String) = ejecutar { grupoRepository.agregarMiembro(grupoId, nombre) }

    fun actualizarGrupo(nombre: String, icono: GrupoIcono) =
        ejecutar { grupoRepository.actualizarGrupo(grupoId, nombre, icono) }

    fun salirDelGrupo() = ejecutar(alTerminar = { it.copy(grupoCerrado = true) }) { grupoRepository.salirDelGrupo(grupoId) }

    fun eliminarGrupo() = ejecutar(alTerminar = { it.copy(grupoCerrado = true) }) { grupoRepository.eliminarGrupo(grupoId) }

    fun deshacerPago(pago: Pago) {
        viewModelScope.launch { gastoRepository.deshacerPago(pago.id) }
    }

    /** La UI cerró el diálogo: se olvida el error y el "listo" de la última acción. */
    fun descartarResultado() = _acciones.update { it.copy(error = null, completada = false) }

    private fun ejecutar(
        alTerminar: (AccionesGrupoState) -> AccionesGrupoState = { it },
        accion: suspend () -> Resource<Unit>
    ) {
        if (_acciones.value.ocupado) return
        _acciones.update { it.copy(ocupado = true, error = null, completada = false) }
        viewModelScope.launch {
            when (val r = accion()) {
                is Resource.Error -> _acciones.update { it.copy(ocupado = false, error = r.mensaje) }
                else -> _acciones.update { alTerminar(it.copy(ocupado = false, completada = true)) }
            }
        }
    }

    fun liquidarDeuda(deuda: Deuda) {
        viewModelScope.launch {
            gastoRepository.liquidarDeuda(
                grupoId = grupoId,
                deudorId = deuda.deudor.id,
                acreedorId = deuda.acreedor.id,
                monto = deuda.monto
            )
        }
    }

    class Factory(
        private val grupoId: Long,
        private val grupoRepository: GrupoRepository,
        private val gastoRepository: GastoRepository,
        private val sincronizacion: SincronizacionRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GrupoDetailViewModel(grupoId, grupoRepository, gastoRepository, sincronizacion) as T
        }
    }
}
