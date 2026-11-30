package com.entreamigos.app.ui.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.entreamigos.app.data.local.PreferenciasUsuario
import com.entreamigos.app.notification.NotificationHelper
import com.entreamigos.app.ui.screens.configuracion.ConfiguracionScreen
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.entreamigos.app.data.repository.AsistenteIaRepository
import com.entreamigos.app.data.repository.AuthRepository
import com.entreamigos.app.ui.screens.grupos.UnirseGrupoDialog
import kotlinx.coroutines.launch
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.entreamigos.app.data.repository.GastoRepository
import com.entreamigos.app.data.repository.GrupoRepository
import com.entreamigos.app.data.repository.SincronizacionRepository
import com.entreamigos.app.ui.screens.creargrupo.CrearGrupoScreen
import com.entreamigos.app.ui.screens.gastos.GastosGlobalScreen
import com.entreamigos.app.ui.screens.grupodetail.GrupoDetailScreen
import com.entreamigos.app.ui.screens.grupos.GruposScreen
import com.entreamigos.app.ui.screens.home.HomeScreen
import com.entreamigos.app.ui.screens.perfil.PerfilScreen
import com.entreamigos.app.ui.screens.registrargasto.RegistrarGastoScreen

@Composable
fun EntreAmigosNavGraph(
    grupoRepository: GrupoRepository,
    gastoRepository: GastoRepository,
    sincronizacionRepository: SincronizacionRepository,
    authRepository: AuthRepository,
    preferencias: PreferenciasUsuario,
    asistenteIaRepository: AsistenteIaRepository,
    navController: NavHostController = rememberNavController()
) {
    PedirPermisoNotificaciones(preferencias)

    val backStackEntry by navController.currentBackStackEntryAsState()
    val scope = rememberCoroutineScope()
    var dialogoUnirse by rememberSaveable { mutableIntStateOf(0) }
    var mostrarUnirse by rememberSaveable { mutableStateOf(false) }
    val abrirUnirse = {
        dialogoUnirse++
        mostrarUnirse = true
    }
    val cerrarSesion: () -> Unit = { scope.launch { authRepository.cerrarSesion() } }

    if (mostrarUnirse) {
        UnirseGrupoDialog(
            authRepository = authRepository,
            instancia = dialogoUnirse,
            onCerrar = { mostrarUnirse = false },
            onUnido = { grupoId ->
                mostrarUnirse = false
                navController.navigate(Screen.GrupoDetail.crearRuta(grupoId))
            }
        )
    }
    val rutaActual = backStackEntry?.destination?.route

    val mostrarBottomBar = rutaActual in setOf(
        Screen.Home.route, "grupos", "gastos", Screen.Perfil.route
    )

    Scaffold(
        contentWindowInsets = WindowInsets.navigationBars,
        bottomBar = {
            if (mostrarBottomBar) {
                EntreAmigosBottomBar(rutaActual = rutaActual) { destino ->
                    if (destino == BottomDestino.CREAR) {
                        navController.navigate(Screen.CrearGrupo.route)
                    } else {
                        navegarATab(navController, destino.ruta)
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = androidx.compose.ui.Modifier.padding(padding)
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    grupoRepository = grupoRepository,
                    gastoRepository = gastoRepository,
                    sincronizacionRepository = sincronizacionRepository,
                    onGrupoClick = { grupoId -> navController.navigate(Screen.GrupoDetail.crearRuta(grupoId)) },
                    onCrearGrupoClick = { navController.navigate(Screen.CrearGrupo.route) },
                    onVerTodosGastosClick = { navegarATab(navController, "gastos") },
                    onNotificacionesClick = { navegarATab(navController, "gastos") },
                    onPerfilClick = { navegarATab(navController, Screen.Perfil.route) },
                    onConfiguracionClick = { navController.navigate(Screen.Configuracion.route) },
                    onUnirseAGrupo = abrirUnirse,
                    onCerrarSesion = cerrarSesion
                )
            }

            composable("grupos") {
                GruposScreen(
                    grupoRepository = grupoRepository,
                    gastoRepository = gastoRepository,
                    sincronizacionRepository = sincronizacionRepository,
                    onGrupoClick = { grupoId -> navController.navigate(Screen.GrupoDetail.crearRuta(grupoId)) },
                    onUnirseAGrupo = abrirUnirse
                )
            }

            composable("gastos") {
                GastosGlobalScreen(gastoRepository = gastoRepository)
            }

            composable(Screen.Perfil.route) {
                PerfilScreen(
                    authRepository = authRepository,
                    onUnirseAGrupo = abrirUnirse,
                    onConfiguracion = { navController.navigate(Screen.Configuracion.route) },
                    onCerrarSesion = cerrarSesion
                )
            }

            composable(Screen.Configuracion.route) {
                ConfiguracionScreen(
                    preferencias = preferencias,
                    sincronizacionRepository = sincronizacionRepository,
                    onVolver = { navController.popBackStack() }
                )
            }

            composable(Screen.CrearGrupo.route) {
                CrearGrupoScreen(
                    grupoRepository = grupoRepository,
                    onGrupoCreado = { grupoId ->
                        navController.navigate(Screen.GrupoDetail.crearRuta(grupoId)) {
                            popUpTo(Screen.Home.route)
                        }
                    },
                    onCancelar = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.GrupoDetail.route,
                arguments = listOf(navArgument("grupoId") { type = NavType.LongType })
            ) { backStack ->
                val grupoId = backStack.arguments?.getLong("grupoId") ?: return@composable
                GrupoDetailScreen(
                    grupoId = grupoId,
                    grupoRepository = grupoRepository,
                    gastoRepository = gastoRepository,
                    sincronizacionRepository = sincronizacionRepository,
                    onVolver = { navController.popBackStack() },
                    onRegistrarGastoClick = { navController.navigate(Screen.RegistrarGasto.crearRuta(grupoId)) },
                    onEditarGasto = { gastoId -> navController.navigate(Screen.EditarGasto.crearRuta(grupoId, gastoId)) }
                )
            }

            composable(
                route = Screen.RegistrarGasto.route,
                arguments = listOf(navArgument("grupoId") { type = NavType.LongType })
            ) { backStack ->
                val grupoId = backStack.arguments?.getLong("grupoId") ?: return@composable
                RegistrarGastoScreen(
                    grupoId = grupoId,
                    grupoRepository = grupoRepository,
                    gastoRepository = gastoRepository,
                    asistenteIaRepository = asistenteIaRepository,
                    onGastoRegistrado = { navController.popBackStack() },
                    onCancelar = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.EditarGasto.route,
                arguments = listOf(
                    navArgument("grupoId") { type = NavType.LongType },
                    navArgument("gastoId") { type = NavType.LongType }
                )
            ) { backStack ->
                val grupoId = backStack.arguments?.getLong("grupoId") ?: return@composable
                val gastoId = backStack.arguments?.getLong("gastoId") ?: return@composable
                RegistrarGastoScreen(
                    grupoId = grupoId,
                    gastoId = gastoId,
                    grupoRepository = grupoRepository,
                    gastoRepository = gastoRepository,
                    asistenteIaRepository = asistenteIaRepository,
                    onGastoRegistrado = { navController.popBackStack() },
                    onCancelar = { navController.popBackStack() }
                )
            }
        }
    }
}

@Composable
private fun PedirPermisoNotificaciones(preferencias: PreferenciasUsuario) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val contexto = LocalContext.current
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (!concedido) preferencias.cambiarNotificaciones(false)
    }
    LaunchedEffect(Unit) {
        if (preferencias.notificaciones.value && !NotificationHelper.tienePermiso(contexto)) {
            lanzador.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private fun navegarATab(navController: NavHostController, ruta: String) {
    navController.navigate(ruta) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
