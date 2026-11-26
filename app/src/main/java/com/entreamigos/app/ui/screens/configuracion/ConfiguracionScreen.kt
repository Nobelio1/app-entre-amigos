package com.entreamigos.app.ui.screens.configuracion

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.entreamigos.app.BuildConfig
import com.entreamigos.app.data.local.PreferenciasUsuario
import com.entreamigos.app.data.local.TemaApp
import com.entreamigos.app.data.model.EstadoConexion
import com.entreamigos.app.data.model.Resource
import com.entreamigos.app.data.repository.SincronizacionRepository
import com.entreamigos.app.data.sync.SincronizacionWorker
import com.entreamigos.app.notification.NotificationHelper
import com.entreamigos.app.ui.components.TarjetaEntreAmigos
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfiguracionScreen(
    preferencias: PreferenciasUsuario,
    sincronizacionRepository: SincronizacionRepository,
    onVolver: () -> Unit
) {
    val tema by preferencias.tema.collectAsStateWithLifecycle()
    val notificaciones by preferencias.notificaciones.collectAsStateWithLifecycle()
    val segundoPlano by preferencias.sincronizacionSegundoPlano.collectAsStateWithLifecycle()
    val conexion by sincronizacionRepository.estadoConexion.collectAsStateWithLifecycle(EstadoConexion())
    val contexto = LocalContext.current
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        preferencias.cambiarNotificaciones(concedido)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Configuración") },
            navigationIcon = {
                IconButton(onClick = onVolver) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
            }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Seccion("Apariencia") {
                Column(Modifier.selectableGroup()) {
                    TemaApp.entries.forEach { opcion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = tema == opcion,
                                    onClick = { preferencias.cambiarTema(opcion) },
                                    role = Role.RadioButton
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = tema == opcion, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(opcion.titulo)
                        }
                    }
                }
            }

            Seccion("Notificaciones y sincronización") {
                FilaInterruptor(
                    titulo = "Notificaciones",
                    descripcion = "Avisar al registrar un gasto y cuando otro integrante agrega uno.",
                    activo = notificaciones,
                    onCambio = { activar ->
                        if (activar && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !NotificationHelper.tienePermiso(contexto)
                        ) {
                            pedirPermiso.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            preferencias.cambiarNotificaciones(activar)
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FilaInterruptor(
                    titulo = "Sincronizar en segundo plano",
                    descripcion = "Cada ${SincronizacionWorker.INTERVALO_MINUTOS} minutos con conexión, aunque la app esté cerrada.",
                    activo = segundoPlano,
                    onCambio = preferencias::cambiarSincronizacionSegundoPlano
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(textoEstado(conexion), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(
                        onClick = sincronizacionRepository::sincronizarEnSegundoPlano,
                        enabled = !conexion.sincronizando,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (conexion.sincronizando) "Sincronizando…" else "Sincronizar ahora")
                    }
                }
            }

            Seccion("Acerca de") {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("EntreAmigos ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Servidor: ${BuildConfig.API_BASE_URL}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Gestión y control de gastos compartidos",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun textoEstado(conexion: EstadoConexion): String {
    val base = when {
        conexion.sincronizando -> "Sincronizando…"
        conexion.sinConexion -> "Sin conexión con el servidor"
        conexion.mensajeError != null -> "Error: ${conexion.mensajeError}"
        else -> (conexion.sincronizacion as? Resource.Success)?.data?.let {
            "Última sincronización: " + SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "PE")).format(Date(it))
        } ?: "Aún no se sincroniza"
    }
    return if (conexion.cambiosPendientes > 0) "$base · ${conexion.cambiosPendientes} cambio(s) por subir" else base
}

@Composable
private fun Seccion(titulo: String, contenido: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(titulo, style = MaterialTheme.typography.titleMedium)
        TarjetaEntreAmigos(modifier = Modifier.fillMaxWidth()) { contenido() }
    }
}

@Composable
private fun FilaInterruptor(titulo: String, descripcion: String, activo: Boolean, onCambio: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = activo, onValueChange = onCambio, role = Role.Switch)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge)
            Text(descripcion, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = activo, onCheckedChange = null)
    }
}
