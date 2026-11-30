package com.entreamigos.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pagos_eliminados")
data class PagoEliminadoEntity(
    @PrimaryKey val remoteId: Long,
    val grupoRemoteId: Long
)
