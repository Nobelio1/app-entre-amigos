package com.entreamigos.backend.model

import kotlinx.serialization.Serializable

enum class CategoriaGasto { COMIDA, TRANSPORTE, HOSPEDAJE, ENTRETENIMIENTO, SERVICIOS, OTROS }

@Serializable
data class ErrorResponse(val error: String)

@Serializable
data class RegistroRequest(val nombre: String, val email: String, val password: String)

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class UsuarioDto(
    val id: Long,
    val nombre: String,
    val email: String,
    val colorAvatarHex: String,
    val fotoUrl: String? = null,
    val conGoogle: Boolean = false
)

@Serializable
data class LoginGoogleRequest(val idToken: String)

@Serializable
data class ActualizarPerfilRequest(val nombre: String? = null, val colorAvatarHex: String? = null)

@Serializable
data class SesionDto(val token: String, val expiraEn: Long, val usuario: UsuarioDto)

@Serializable
data class UnirseGrupoRequest(val codigo: String, val miembroId: Long? = null)

@Serializable
data class MiembroInvitacionDto(val id: Long, val nombre: String, val colorAvatarHex: String, val vinculado: Boolean)

@Serializable
data class InvitacionDto(
    val grupoId: Long,
    val nombre: String,
    val icono: String,
    val colorHex: String,
    val codigo: String,
    val miembros: List<MiembroInvitacionDto>
)

@Serializable
data class CrearMiembroRequest(
    val nombre: String,
    val esUsuarioActual: Boolean = false,
    val colorAvatarHex: String? = null
)

@Serializable
data class CrearGrupoRequest(
    val nombre: String,
    val icono: String = "GENERAL",
    val colorHex: String = "#1B5E4F",
    val miembros: List<CrearMiembroRequest> = emptyList(),
    val fechaCreacion: Long? = null
)

@Serializable
data class ActualizarGrupoRequest(
    val nombre: String? = null,
    val icono: String? = null,
    val colorHex: String? = null
)

@Serializable
data class CrearGastoRequest(
    val descripcion: String,
    val monto: Double,
    val pagadoPorId: Long,
    val categoria: String = CategoriaGasto.OTROS.name,
    val participantes: List<Long>,
    val fecha: Long? = null
)

@Serializable
data class CrearPagoRequest(
    val deudorId: Long,
    val acreedorId: Long,
    val monto: Double,
    val fecha: Long? = null
)

@Serializable
data class MiembroDto(
    val id: Long,
    val grupoId: Long,
    val nombre: String,
    val esUsuarioActual: Boolean,
    val colorAvatarHex: String,
    val usuarioId: Long? = null
)

@Serializable
data class GrupoDto(
    val id: Long,
    val nombre: String,
    val icono: String,
    val colorHex: String,
    val fechaCreacion: Long,
    val codigoInvitacion: String,
    val miembros: List<MiembroDto>,
    val creadoPor: Long? = null
)

@Serializable
data class ParticipanteDto(val miembroId: Long, val montoAsignado: Double)

@Serializable
data class GastoDto(
    val id: Long,
    val grupoId: Long,
    val descripcion: String,
    val monto: Double,
    val pagadoPorId: Long,
    val categoria: String,
    val fecha: Long,
    val participantes: List<ParticipanteDto>,
    val fechaActualizacion: Long? = null
)

@Serializable
data class PagoDto(
    val id: Long,
    val grupoId: Long,
    val deudorId: Long,
    val acreedorId: Long,
    val monto: Double,
    val fecha: Long
)

@Serializable
data class BalanceMiembroDto(val miembroId: Long, val nombre: String, val balance: Double)

@Serializable
data class DeudaDto(
    val deudorId: Long,
    val deudorNombre: String,
    val acreedorId: Long,
    val acreedorNombre: String,
    val monto: Double
)

@Serializable
data class SaldosDto(val balances: List<BalanceMiembroDto>, val deudas: List<DeudaDto>)

@Serializable
data class EstadisticaCategoriaDto(val categoria: String, val monto: Double, val porcentaje: Double)

@Serializable
data class EstadisticasDto(val total: Double, val categorias: List<EstadisticaCategoriaDto>)

@Serializable
data class ActividadDto(
    val tipo: String,
    val id: Long,
    val fecha: Long,
    val monto: Double,
    val descripcion: String,
    val miembroId: Long,
    val miembroNombre: String,
    val acreedorId: Long? = null,
    val acreedorNombre: String? = null,
    val categoria: String? = null,
    val numeroParticipantes: Int? = null
)

@Serializable
data class LeerBoletaRequest(val imagenBase64: String, val tipoMime: String = "image/jpeg")

@Serializable
data class BoletaLeidaDto(
    val descripcion: String,
    val monto: Double?,
    val categoria: String,
    val aviso: String? = null
)

@Serializable
data class MiembroIaDto(val id: Long, val nombre: String, val esUsuarioActual: Boolean = false)

@Serializable
data class InterpretarGastoRequest(val texto: String, val miembros: List<MiembroIaDto>)

@Serializable
data class GastoInterpretadoDto(
    val descripcion: String,
    val monto: Double?,
    val categoria: String,
    val pagadoPorId: Long?,
    val participantesIds: List<Long>,
    val aviso: String? = null
)
