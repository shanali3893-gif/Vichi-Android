package com.vichi.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vichi.assistant.ui.*
import com.vichi.assistant.ui.theme.*

private enum class HubTab(val label: String, val icon: ImageVector) {
    COMMAND("Command", Icons.Filled.Terminal),
    GOVERN("Govern", Icons.Filled.Shield),
    BRAIN("Brain", Icons.Filled.Psychology),
    TOOLS("Tools", Icons.Filled.Build),
    EVOLVE("Evolve", Icons.Filled.AutoAwesome)
}

class VichiHubActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VichiTheme {
                VichiHubRoot(onBackToHud = {
                    startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    finish()
                })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VichiHubRoot(onBackToHud: () -> Unit, vm: VichiHubViewModel = viewModel()) {
    var idx by rememberSaveable { mutableIntStateOf(0) }
    val banner by vm.banner.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }

    LaunchedEffect(banner) {
        val m = banner
        if (!m.isNullOrBlank()) { snack.showSnackbar(m); vm.clearBanner() }
    }
    BackHandler(enabled = idx != 0) { idx = 0 }

    Scaffold(
        containerColor = VichiObsidian,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = { Text("V.I.C.H.I v8.1 HUB", color = VichiCyan) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = VichiSurface),
                actions = {
                    TextButton(onClick = onBackToHud) { Text("HUD / HOLO", color = VichiEmerald) }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = VichiSurface) {
                HubTab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = i == idx,
                        onClick = { idx = i },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label, maxLines = 1) }
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (HubTab.entries[idx]) {
                HubTab.COMMAND -> CommandTab(vm)
                HubTab.GOVERN -> GovernTab(vm)
                HubTab.BRAIN -> BrainTab()
                HubTab.TOOLS -> ToolsTab(vm)
                HubTab.EVOLVE -> EvolveTab(vm)
            }
        }
    }
}
