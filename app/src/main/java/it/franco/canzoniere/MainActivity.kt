package it.franco.canzoniere

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import it.franco.canzoniere.ui.components.UpdateAvailableSheet
import it.franco.canzoniere.ui.screens.HomeScreen
import it.franco.canzoniere.ui.screens.SongDetailScreen
import it.franco.canzoniere.ui.theme.CanzoniereTheme
import it.franco.canzoniere.ui.viewmodel.CanzoniereViewModel
import java.net.URLDecoder
import java.net.URLEncoder

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // SafeArea & Edge-to-Edge handling for Android 15/16 / HyperOS 3
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        // Lock 120Hz display refresh rate for Xiaomi POCO F7 AMOLED
        enableHighRefreshRate120Hz()

        setContent {
            val vm: CanzoniereViewModel = viewModel()
            val campfireMode by vm.campfireMode.collectAsStateWithLifecycle()
            val toastMsg by vm.toastMessage.collectAsStateWithLifecycle()
            val availableUpdate by vm.availableUpdate.collectAsStateWithLifecycle()

            LaunchedEffect(toastMsg) {
                toastMsg?.let {
                    Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show()
                    vm.clearToast()
                }
            }

            CanzoniereTheme(campfireMode = campfireMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    NavHost(
                        navController = navController,
                        startDestination = "home",
                        enterTransition = { fadeIn(animationSpec = tween(160)) },
                        exitTransition = { fadeOut(animationSpec = tween(140)) },
                        popEnterTransition = { fadeIn(animationSpec = tween(160)) },
                        popExitTransition = { fadeOut(animationSpec = tween(140)) },
                    ) {
                        composable("home") {
                            HomeScreen(
                                viewModel = vm,
                                onOpenSong = { songId, inSetlist ->
                                    val encoded = URLEncoder.encode(songId, "UTF-8")
                                    navController.navigate("song/$encoded/$inSetlist")
                                }
                            )
                        }
                        composable(
                            route = "song/{songId}/{inSetlist}",
                            arguments = listOf(
                                navArgument("songId") { type = NavType.StringType },
                                navArgument("inSetlist") { type = NavType.BoolType }
                            )
                        ) { backStackEntry ->
                            val rawId = backStackEntry.arguments?.getString("songId") ?: ""
                            val songId = URLDecoder.decode(rawId, "UTF-8")
                            val inSetlist = backStackEntry.arguments?.getBoolean("inSetlist") ?: false

                            SongDetailScreen(
                                songId = songId,
                                inSetlistMode = inSetlist,
                                viewModel = vm,
                                onBack = { navController.popBackStack() },
                                onOpenSong = { nextId ->
                                    val encoded = URLEncoder.encode(nextId, "UTF-8")
                                    navController.navigate("song/$encoded/$inSetlist") {
                                        popUpTo("home")
                                    }
                                }
                            )
                        }
                    }
                }

                availableUpdate?.let { update ->
                    UpdateAvailableSheet(
                        currentVersion = BuildConfig.VERSION_NAME,
                        update = update,
                        onDownload = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl))
                            runCatching { startActivity(intent) }
                            vm.dismissUpdate()
                        },
                        onDismiss = { vm.dismissUpdate() }
                    )
                }
            }
        }
    }

    private fun enableHighRefreshRate120Hz() {
        try {
            val curDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            val modes = curDisplay?.supportedModes ?: emptyArray()
            val mode120 = modes.firstOrNull { it.refreshRate >= 119.0f }
            if (mode120 != null) {
                val lp = window.attributes
                lp.preferredDisplayModeId = mode120.modeId
                window.attributes = lp
            }
        } catch (_: Exception) {
        }
    }
}
