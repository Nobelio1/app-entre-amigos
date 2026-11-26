package com.entreamigos.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Update
import androidx.room.Query
import com.entreamigos.app.data.local.entity.PagoEliminadoEntity
import com.entreamigos.app.data.local.entity.PagoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PagoDao {

    @Query("SELECT * FROM pagos WHERE grupoId = :grupoId ORDER BY fecha DESC")
    fun observarPagos(grupoId: Long): Flow<List<PagoEntity>>

    @Query("SELECT * FROM pagos")
    fun observarTodosLosPagos(): Flow<List<PagoEntity>>

    @Insert
    suspend fun insertar(pago: PagoEntity): Long

    @Update
    suspend fun actualizar(pago: PagoEntity)

    @Delete
    suspend fun eliminar(pago: PagoEntity)

    @Query("SELECT * FROM pagos WHERE id = :pagoId")
    suspend fun obtener(pagoId: Long): PagoEntity?

    /** Quita los pagos ya sincronizados que el servidor dejó de devolver (alguien los deshizo). */
    @Query("DELETE FROM pagos WHERE grupoId = :grupoId AND sincronizado = 1 AND remoteId IS NOT NULL AND remoteId NOT IN (:remoteIdsVigentes)")
    suspend fun eliminarAusentes(grupoId: Long, remoteIdsVigentes: List<Long>)

    @Query("DELETE FROM pagos WHERE grupoId = :grupoId AND sincronizado = 1 AND remoteId IS NOT NULL")
    suspend fun eliminarSincronizadosDeGrupo(grupoId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun registrarEliminacion(eliminacion: PagoEliminadoEntity)

    @Query("SELECT * FROM pagos_eliminados")
    suspend fun obtenerEliminacionesPendientes(): List<PagoEliminadoEntity>

    @Query("SELECT remoteId FROM pagos_eliminados")
    suspend fun obtenerRemoteIdsEliminados(): List<Long>

    @Query("DELETE FROM pagos_eliminados WHERE remoteId = :remoteId")
    suspend fun confirmarEliminacion(remoteId: Long)

    @Query("SELECT * FROM pagos WHERE remoteId = :remoteId")
    suspend fun buscarPorRemoteId(remoteId: Long): PagoEntity?

    @Query("SELECT * FROM pagos WHERE sincronizado = 0 ORDER BY id ASC")
    suspend fun obtenerPendientes(): List<PagoEntity>

    @Query("UPDATE pagos SET remoteId = :remoteId, sincronizado = 1 WHERE id = :pagoId")
    suspend fun marcarSincronizado(pagoId: Long, remoteId: Long)

    @Query(
        "SELECT (SELECT COUNT(*) FROM grupos WHERE sincronizado = 0) + " +
            "(SELECT COUNT(*) FROM miembros WHERE sincronizado = 0) + " +
            "(SELECT COUNT(*) FROM gastos WHERE sincronizado = 0) + " +
            "(SELECT COUNT(*) FROM pagos WHERE sincronizado = 0) + " +
            "(SELECT COUNT(*) FROM gastos_eliminados) + " +
            "(SELECT COUNT(*) FROM pagos_eliminados)"
    )
    fun observarCambiosPendientes(): Flow<Int>
}
