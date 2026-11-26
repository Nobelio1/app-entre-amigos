package com.entreamigos.app.ui.screens.grupodetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.entreamigos.app.data.model.Deuda
import com.entreamigos.app.data.model.Pago
import com.entreamigos.app.ui.components.AvatarMiembro
import com.entreamigos.app.ui.components.colorDeBalance
import com.entreamigos.app.ui.theme.VerdeSaldoPositivo
import com.entreamigos.app.util.CurrencyFormatter
import com.entreamigos.app.util.DateFormatter
import com.entreamigos.app.viewmodel.GrupoDetailUiState

@Composable
fun SaldosTab(uiState: GrupoDetailUiState, onLiquidar: (Deuda) -> Unit, onDeshacerPago: (Pago) -> Unit) {
    var deudaSeleccionada by remember { mutableStateOf<Deuda?>(null) }
    var pagoADeshacer by remember { mutableStateOf<Pago?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (uiState.deudas.isEmpty()) {
            item(key = "sin-deudas") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.TaskAlt,
                        contentDescription = null,
                        tint = VerdeSaldoPositivo,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        "¡Todos los saldos están en cero!",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    Text(
                        "Nadie le debe nada a nadie en este grupo.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            item(key = "titulo-deudas") {
                Text("Deudas pendientes en el grupo", style = MaterialTheme.typography.titleMedium)
            }
            items(uiState.deudas, key = { "deuda-${it.deudor.id}-${it.acreedor.id}" }) { deuda ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarMiembro(miembro = deuda.deudor)
                    Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("${deuda.deudor.nombre} → ${deuda.acreedor.nombre}")
                        Text(
                            CurrencyFormatter.formatear(deuda.monto),
                            color = colorDeBalance(-deuda.monto),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    TextButton(onClick = { deudaSeleccionada = deuda }) {
                        Text("Marcar pagada", color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
            item(key = "liquidar") {
                Button(
                    onClick = { uiState.deudas.firstOrNull()?.let { deudaSeleccionada = it } },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) {
                    Text("Liquidar deudas")
                }
            }
        }

        if (uiState.pagos.isNotEmpty()) {
            item(key = "titulo-pagos") {
                Text(
                    "Pagos registrados",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 20.dp)
                )
                Text(
                    "Si marcaste un pago por error, puedes deshacerlo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(uiState.pagos, key = { "pago-${it.id}" }) { pago ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarMiembro(miembro = pago.deudor)
                    Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("${pago.deudor.nombre} le pagó a ${pago.acreedor.nombre}")
                        Text(
                            "${CurrencyFormatter.formatear(pago.monto)} · ${DateFormatter.formatear(pago.fecha)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { pagoADeshacer = pago }) {
                        Text("Deshacer", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    pagoADeshacer?.let { pago ->
        AlertDialog(
            onDismissRequest = { pagoADeshacer = null },
            title = { Text("¿Deshacer este pago?") },
            text = {
                Text(
                    "Se quitará el pago de ${CurrencyFormatter.formatear(pago.monto)} de ${pago.deudor.nombre} " +
                        "a ${pago.acreedor.nombre} y los saldos volverán a como estaban."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeshacerPago(pago)
                    pagoADeshacer = null
                }) { Text("Deshacer pago", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pagoADeshacer = null }) { Text("Cancelar") } }
        )
    }

    val deuda = deudaSeleccionada
    if (deuda != null) {
        AlertDialog(
            onDismissRequest = { deudaSeleccionada = null },
            title = { Text("Confirmar pago") },
            text = {
                Text(
                    "¿Confirmas que ${deuda.deudor.nombre} le pagó " +
                        "${CurrencyFormatter.formatear(deuda.monto)} a ${deuda.acreedor.nombre}?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onLiquidar(deuda)
                        deudaSeleccionada = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) { Text("Sí, marcar como pagada") }
            },
            dismissButton = {
                OutlinedButton(onClick = { deudaSeleccionada = null }) { Text("Cancelar") }
            }
        )
    }
}
