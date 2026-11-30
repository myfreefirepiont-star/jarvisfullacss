package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.AppLanguage
import com.example.ui.JarvisMainViewModel
import com.example.ui.components.SensitiveActionDialog
import com.example.ui.screens.*
import com.example.ui.theme.*

object JarvisRoutes {
    const val DASHBOARD = "dashboard"
    const val CHAT = "chat"
    const val VISION = "vision"
    const val PRODUCTIVITY = "productivity"
    const val DUBBING = "dubbing"
    const val WORLD = "world"
    const val SAFETY = "safety"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {

    private var launchVoiceOnStart by mutableStateOf(false)
    private var launchTabOnStart by mutableStateOf<String?>(null)
    private var initialVoicePrompt by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        parseIntent(intent)

        setContent {
            val vm: JarvisMainViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val pendingSensitive by vm.pendingSensitiveAction.collectAsStateWithLifecycle()
            val banner by vm.statusBanner.collectAsStateWithLifecycle()

            val isRtl = settings.language != AppLanguage.EN
            val isFa = settings.language != AppLanguage.EN

            val context = LocalContext.current
            val notifPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) {}

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            val navController = rememberNavController()
            val navEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navEntry?.destination?.route ?: JarvisRoutes.DASHBOARD

            LaunchedEffect(launchVoiceOnStart, launchTabOnStart, initialVoicePrompt) {
                if (!initialVoicePrompt.isNullOrBlank()) {
                    navController.navigate(JarvisRoutes.CHAT) { launchSingleTop = true }
                    vm.sendChatMessage(initialVoicePrompt!!, speakReply = true)
                    initialVoicePrompt = null
                    launchVoiceOnStart = false
                } else if (launchVoiceOnStart) {
                    navController.navigate(JarvisRoutes.CHAT) { launchSingleTop = true }
                    vm.startVoiceCommand(speakReply = true)
                    launchVoiceOnStart = false
                } else if (!launchTabOnStart.isNullOrBlank()) {
                    navController.navigate(launchTabOnStart!!) { launchSingleTop = true }
                    launchTabOnStart = null
                }
            }

            JarvisTheme(isRtl = isRtl, fontScale = settings.fontScale) {
                JarvisObsidianBackground {
                    Scaffold(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            NavigationBar(
                                containerColor = MidnightVoid.copy(alpha = 0.96f),
                                contentColor = NeonPurple
                            ) {
                                val items = listOf(
                                    Triple(JarvisRoutes.DASHBOARD, if (isFa) "داشبورد" else "Home", Icons.Default.Dashboard),
                                    Triple(JarvisRoutes.CHAT, if (isFa) "گفتگو" else "Chat", Icons.AutoMirrored.Filled.Chat),
                                    Triple(JarvisRoutes.VISION, if (isFa) "بینایی" else "Vision", Icons.Default.Visibility),
                                    Triple(JarvisRoutes.PRODUCTIVITY, if (isFa) "برنامه" else "Tasks", Icons.Default.TaskAlt),
                                    Triple(JarvisRoutes.WORLD, if (isFa) "ابزارها" else "Tools", Icons.Default.Public)
                                )
                                items.forEach { (route, label, icon) ->
                                    NavigationBarItem(
                                        selected = currentRoute == route,
                                        onClick = {
                                            navController.navigate(route) {
                                                popUpTo(JarvisRoutes.DASHBOARD) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = HolographicCyan,
                                            selectedTextColor = HolographicCyan,
                                            indicatorColor = DeepRoyalPurple,
                                            unselectedIconColor = TextSecondary,
                                            unselectedTextColor = TextMuted
                                        )
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            AnimatedVisibility(visible = !banner.isNullOrBlank()) {
                                Surface(
                                    color = ElevatedPurple,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = banner.orEmpty(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = HolographicCyan,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = { vm.dismissBanner() }) {
                                            Text("بستن", color = CyberGold)
                                        }
                                    }
                                }
                            }

                            NavHost(
                                navController = navController,
                                startDestination = JarvisRoutes.DASHBOARD,
                                modifier = Modifier.weight(1f)
                            ) {
                                composable(JarvisRoutes.DASHBOARD) {
                                    DashboardScreen(vm) { dest ->
                                        navController.navigate(dest) { launchSingleTop = true }
                                    }
                                }
                                composable(JarvisRoutes.CHAT) { ChatAndVoiceScreen(vm) }
                                composable(JarvisRoutes.VISION) { VisionAndFilesScreen(vm) }
                                composable(JarvisRoutes.PRODUCTIVITY) { ProductivityScreen(vm) }
                                composable(JarvisRoutes.DUBBING) { MediaAndDubbingScreen(vm) }
                                composable(JarvisRoutes.WORLD) { WorldAndToolsScreen(vm) }
                                composable(JarvisRoutes.SAFETY) { SafetyScreen(vm) }
                                composable(JarvisRoutes.SETTINGS) { SettingsScreen(vm) }
                            }
                        }
                    }

                    if (pendingSensitive != null) {
                        SensitiveActionDialog(
                            request = pendingSensitive!!,
                            isPersian = isFa,
                            onConfirm = { vm.confirmSensitiveAction() },
                            onDismiss = { vm.cancelSensitiveAction() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        parseIntent(intent)
    }

    private fun parseIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_START_VOICE, false)) {
            launchVoiceOnStart = true
        }
        intent.getStringExtra(EXTRA_OPEN_TAB)?.let { launchTabOnStart = it }
        intent.getStringExtra(EXTRA_VOICE_PROMPT)?.let { initialVoicePrompt = it }
    }

    companion object {
        const val EXTRA_START_VOICE = "extra_start_voice"
        const val EXTRA_OPEN_TAB = "extra_open_tab"
        const val EXTRA_VOICE_PROMPT = "extra_voice_prompt"
    }
}
