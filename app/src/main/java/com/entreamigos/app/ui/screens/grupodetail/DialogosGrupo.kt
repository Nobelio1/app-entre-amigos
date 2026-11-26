package com.entreamigos.app.ui.screens.grupodetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.entreamigos.app.data.local.entity.GrupoIcono
import com.entreamigos.app.ui.components.IconoCircular
import com.entreamigos.app.ui.components.estiloGrupo
import com.entreamigos.app.viewmodel.ICONOS_GRUPO

/** Diálogos abiertos desde el menú ⋮ del grupo. */
enum class DialogoGrupo { AGREGAR_MIEMBRO, EDITAR, SALIR, ELIMINAR }

@Composable
fun DialogoAgregarMiembro(ocupado: Boolean, error: String?, onConfirmar: (String) -> Unit, onCancelar: () -> Unit) {
    var nombre by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!ocupado) onCancelar() },
        title = { Text("Agregar integrante") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Podrá unirse con su propia cuenta usando el código de invitación del grupo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it.take(80) },
                    label = { Text("Nombre del integrante") },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth()
                )
                MensajeError(error)
            }
        },
        confirmButton = { BotonConfirmar("Agregar", ocupado) { onConfirmar(nombre) } },
        dismissButton = { TextButton(onClick = onCancelar, enabled = !ocupado) { Text("Cancelar") } }
    )
}

@Composable
fun DialogoEditarGrupo(
    nombreInicial: String,
    iconoInicial: GrupoIcono,
    ocupado: Boolean,
    error: String?,
    onConfirmar: (String, GrupoIcono) -> Unit,
    onCancelar: () -> Unit
) {
    var nombre by rememberSaveable { mutableStateOf(nombreInicial) }
    var icono by rememberSaveable { mutableStateOf(iconoInicial) }
    AlertDialog(
        onDismissRequest = { if (!ocupado) onCancelar() },
        title = { Text("Editar grupo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it.take(120) },
                    label = { Text("Nombre del grupo") },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Ícono", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ICONOS_GRUPO) { opcion ->
                        val seleccionado = opcion == icono
                        Card(
                            onClick = { icono = opcion },
                            shape = CircleShape,
                            colors = CardDefaults.cardColors(
                                containerColor = if (seleccionado) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            ),
                            modifier = Modifier.semantics {
                                selected = seleccionado
                                contentDescription = "Ícono ${opcion.name.lowercase()}"
                            }
                        ) {
                            IconoCircular(
                                estilo = estiloGrupo(opcion),
                                relleno = seleccionado,
                                tamano = 40.dp,
                                modifier = Modifier.padding(3.dp)
                            )
                        }
                    }
                }
                MensajeError(error)
            }
        },
        confirmButton = { BotonConfirmar("Guardar", ocupado) { onConfirmar(nombre, icono) } },
        dismissButton = { TextButton(onClick = onCancelar, enabled = !ocupado) { Text("Cancelar") } }
    )
}

@Composable
fun DialogoConfirmacion(
    titulo: String,
    texto: String,
    accion: String,
    ocupado: Boolean,
    error: String?,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!ocupado) onCancelar() },
        title = { Text(titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(texto)
                MensajeError(error)
            }
        },
        confirmButton = { BotonConfirmar(accion, ocupado, color = MaterialTheme.colorScheme.error, onClick = onConfirmar) },
        dismissButton = { TextButton(onClick = onCancelar, enabled = !ocupado) { Text("Cancelar") } }
    )
}

@Composable
private fun BotonConfirmar(texto: String, ocupado: Boolean, color: Color = Color.Unspecified, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = !ocupado) {
        if (ocupado) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(texto, color = if (ocupado) Color.Unspecified else color)
    }
}

@Composable
private fun MensajeError(error: String?) {
    if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}
