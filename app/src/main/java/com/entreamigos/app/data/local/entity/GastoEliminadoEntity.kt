package com.entreamigos.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "gastos_eliminados")
data class GastoEliminadoEntity(
    @PrimaryKey val remoteId: Long,
    val grupoRemoteId: Long
)
