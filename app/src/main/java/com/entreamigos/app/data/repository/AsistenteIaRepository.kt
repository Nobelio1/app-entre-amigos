package com.entreamigos.app.data.repository

import com.entreamigos.app.data.local.entity.CategoriaGasto
import com.entreamigos.app.data.local.entity.MiembroEntity
import com.entreamigos.app.data.model.Resource
import com.entreamigos.app.data.remote.RemoteDataSource
import com.entreamigos.app.data.remote.dto.InterpretarGastoRequest
import com.entreamigos.app.data.remote.dto.LeerBoletaRequest
import com.entreamigos.app.data.remote.dto.MiembroIaDto

data class SugerenciaGasto(
    val descripcion: String,
    val monto: Double?,
    val categoria: CategoriaGasto,
    val pagadoPorId: Long? = null,
    val participantesIds: Set<Long>? = null,
    val aviso: String? = null
)

class AsistenteIaRepository(private val remoto: RemoteDataSource) {

    suspend fun leerBoleta(imagenBase64: String): Resource<SugerenciaGasto> =
        when (val r = remoto.llamar { leerBoleta(LeerBoletaRequest(imagenBase64, "image/jpeg")) }) {
            is Resource.Success -> Resource.Success(
                SugerenciaGasto(
                    descripcion = r.data.descripcion,
                    monto = r.data.monto,
                    categoria = categoria(r.data.categoria),
                    aviso = r.data.aviso
                )
            )
            is Resource.Error -> r
            Resource.Loading -> Resource.Loading
        }

    suspend fun interpretarGasto(texto: String, miembros: List<MiembroEntity>): Resource<SugerenciaGasto> {
        val request = InterpretarGastoRequest(
            texto = texto.trim(),
            miembros = miembros.map { MiembroIaDto(it.id, it.nombre, it.esUsuarioActual) }
        )
        return when (val r = remoto.llamar { interpretarGasto(request) }) {
            is Resource.Success -> {
                val ids = miembros.map { it.id }.toSet()
                Resource.Success(
                    SugerenciaGasto(
                        descripcion = r.data.descripcion,
                        monto = r.data.monto,
                        categoria = categoria(r.data.categoria),
                        pagadoPorId = r.data.pagadoPorId?.takeIf { it in ids },
                        participantesIds = r.data.participantesIds.filter { it in ids }.toSet().takeIf { it.isNotEmpty() },
                        aviso = r.data.aviso
                    )
                )
            }
            is Resource.Error -> r
            Resource.Loading -> Resource.Loading
        }
    }

    private fun categoria(valor: String): CategoriaGasto =
        CategoriaGasto.values().firstOrNull { it.name.equals(valor, ignoreCase = true) } ?: CategoriaGasto.OTROS
}
