package com.entreamigos.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Pago deshecho localmente cuyo `DELETE` aún no llegó al servidor (igual que [GastoEliminadoEntity]). */
@Entity(tableName = "pagos_eliminados")
data class PagoEliminadoEntity(
    @PrimaryKey val remoteId: Long,
    val grupoRemoteId: Long
)
