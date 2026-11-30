package com.entreamigos.app.ui.screens.registrargasto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.entreamigos.app.viewmodel.IaMensaje
import com.entreamigos.app.viewmodel.IaTarea

@Composable
fun AsistenteIaCard(
    procesando: IaTarea?,
    mensaje: IaMensaje?,
    onElegirDeGaleria: () -> Unit,
    onTomarFoto: () -> Unit,
    onInterpretarTexto: (String) -> Unit,
    onDescartarMensaje: () -> Unit
) {
    var menuBoleta by rememberSaveable { mutableStateOf(false) }
    var dialogoTexto by rememberSaveable { mutableStateOf(false) }
    val ocupado = procesando != null

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Asistente de IA", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Completa el formulario desde una boleta o una frase",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { menuBoleta = true },
                        enabled = !ocupado,
                        modifier = Modifier.fillMaxWidth().testTag("ia_escanear_boleta")
                    ) {
                        Icon(Icons.Outlined.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Escanear boleta")
                    }
                    DropdownMenu(expanded = menuBoleta, onDismissRequest = { menuBoleta = false }) {
                        DropdownMenuItem(
                            text = { Text("Elegir de la galería") },
                            leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                            onClick = { menuBoleta = false; onElegirDeGaleria() }
                        )
                        DropdownMenuItem(
                            text = { Text("Tomar foto") },
                            leadingIcon = { Icon(Icons.Outlined.PhotoCamera, contentDescription = null) },
                            onClick = { menuBoleta = false; onTomarFoto() }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { dialogoTexto = true },
                    enabled = !ocupado,
                    modifier = Modifier.weight(1f).testTag("ia_describir_gasto")
                ) {
                    Icon(Icons.Outlined.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Describir gasto")
                }
            }

            if (procesando != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        if (procesando == IaTarea.BOLETA) "Leyendo la boleta…" else "Interpretando el gasto…",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (mensaje != null) MensajeIa(mensaje, onDescartarMensaje)
        }
    }

    if (dialogoTexto) {
        DialogoDescribirGasto(
            onConfirmar = { texto -> dialogoTexto = false; onInterpretarTexto(texto) },
            onCancelar = { dialogoTexto = false }
        )
    }
}

@Composable
private fun MensajeIa(mensaje: IaMensaje, onDescartar: () -> Unit) {
    Surface(
        color = if (mensaje.esError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().testTag("ia_mensaje")
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (mensaje.esError) Icons.Outlined.ErrorOutline else Icons.Outlined.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (mensaje.esError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary
            )
            Text(
                mensaje.texto,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 10.dp)
            )
            IconButton(onClick = onDescartar) {
                Icon(Icons.Outlined.Close, contentDescription = "Cerrar mensaje", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DialogoDescribirGasto(onConfirmar: (String) -> Unit, onCancelar: () -> Unit) {
    var texto by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancelar,
        icon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null) },
        title = { Text("Describe el gasto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Escríbelo como se lo dirías a un amigo. Ej.: \"Pagué 120 de la cena entre Moisés, Maciel y yo\".",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = texto,
                    onValueChange = { if (it.length <= 500) texto = it },
                    placeholder = { Text("¿Qué se pagó, cuánto y entre quiénes?") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).testTag("ia_texto_gasto"),
                    maxLines = 5
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirmar(texto) }, enabled = texto.trim().length >= 3) { Text("Completar") }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } }
    )
}
