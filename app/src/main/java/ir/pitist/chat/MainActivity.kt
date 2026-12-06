package ir.pitist.chat

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import ir.pitist.chat.data.AuthState
import ir.pitist.chat.data.MatrixService
import ir.pitist.chat.service.KeepAliveService
import ir.pitist.chat.ui.ChatScreen
import ir.pitist.chat.ui.LoginScreen
import ir.pitist.chat.ui.NewChatScreen
import ir.pitist.chat.ui.NewGroupScreen
import ir.pitist.chat.ui.PitistTheme
import ir.pitist.chat.ui.RecoveryScreen
import ir.pitist.chat.ui.RoomListScreen
import ir.pitist.chat.ui.VerificationDialog
import kotlinx.coroutines.launch

private sealed interface Screen {
    data object Rooms : Screen
    data class Chat(val roomId: String, val title: String) : Screen
    data object NewChat : Screen
    data object NewGroup : Screen
    data object Recovery : Screen
}

class MainActivity : ComponentActivity() {

    private val matrix: MatrixService get() = (application as PitistApp).matrix

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private var pendingRoomId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingRoomId = intent.getStringExtra(EXTRA_ROOM_ID)

        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        lifecycleScope.launch { runCatching { matrix.ensureStarted() } }

        setContent {
            PitistTheme {
                Surface(Modifier.fillMaxSize()) {
                    AppRoot(
                        matrix = matrix,
                        openRoomId = pendingRoomId,
                        onRoomOpened = { pendingRoomId = null },
                        onBatterySettings = { openBatterySettings() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingRoomId = intent.getStringExtra(EXTRA_ROOM_ID)
    }

    override fun onStart() {
        super.onStart()
        matrix.appVisible = true
    }

    override fun onStop() {
        matrix.appVisible = false
        super.onStop()
    }

    private fun openBatterySettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData(Uri.parse("package:$packageName"))
            )
        }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:$packageName"))) }
        }
    }

    companion object {
        const val EXTRA_ROOM_ID = "roomId"
    }
}

@Composable
private fun AppRoot(
    matrix: MatrixService,
    openRoomId: String?,
    onRoomOpened: () -> Unit,
    onBatterySettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth by matrix.auth.collectAsStateWithLifecycle()
    val rooms by matrix.rooms.collectAsStateWithLifecycle()
    val deviceVerified by matrix.deviceVerified.collectAsStateWithLifecycle()
    val verification by matrix.verification.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf<Screen>(Screen.Rooms) }
    var newChatError by remember { mutableStateOf<String?>(null) }

    // با ورود موفق، سرویس نگه‌دارنده اتصال را راه می‌اندازیم
    LaunchedEffect(auth) {
        if (auth is AuthState.LoggedIn) KeepAliveService.start(context)
    }

    // باز کردن گفتگو از روی اعلان
    LaunchedEffect(openRoomId, rooms) {
        if (openRoomId != null && auth is AuthState.LoggedIn) {
            val title = rooms.firstOrNull { it.id == openRoomId }?.name ?: "گفتگو"
            screen = Screen.Chat(openRoomId, title)
            onRoomOpened()
        }
    }

    when (auth) {
        AuthState.Unknown -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        AuthState.LoggedOut -> LoginScreen(onLogin = { u, p -> matrix.login(u, p) })

        AuthState.LoggedIn -> {
          when (val s = screen) {
            Screen.Rooms -> RoomListScreen(
                rooms = rooms,
                onOpen = { screen = Screen.Chat(it.id, it.name) },
                onNewChat = { newChatError = null; screen = Screen.NewChat },
                onNewGroup = { screen = Screen.NewGroup },
                onAcceptInvite = { r -> scope.launch { runCatching { matrix.acceptInvite(r.id) } } },
                onDeclineInvite = { r -> scope.launch { runCatching { matrix.declineInvite(r.id) } } },
                onRecovery = { screen = Screen.Recovery },
                deviceVerified = deviceVerified,
                onVerify = { scope.launch { matrix.requestVerification() } },
                onBatterySettings = onBatterySettings,
                onLogout = {
                    scope.launch {
                        KeepAliveService.stop(context)
                        matrix.logout()
                        screen = Screen.Rooms
                    }
                },
            )

            is Screen.Chat -> {
                BackHandler { screen = Screen.Rooms }
                ChatScreen(
                    matrix = matrix,
                    roomId = s.roomId,
                    title = s.title,
                    onBack = { screen = Screen.Rooms },
                )
            }

            Screen.NewChat -> {
                BackHandler { screen = Screen.Rooms }
                NewChatScreen(
                    matrix = matrix,
                    error = newChatError,
                    onBack = { screen = Screen.Rooms },
                    onPick = { user ->
                        scope.launch {
                            try {
                                val roomId = matrix.openOrCreateDirectChat(user.userId)
                                screen = Screen.Chat(roomId, user.displayName)
                            } catch (e: Exception) {
                                newChatError = "ساخت گفتگو ناموفق بود: ${e.message ?: "خطای نامشخص"}"
                            }
                        }
                    },
                )
            }

            Screen.NewGroup -> {
                BackHandler { screen = Screen.Rooms }
                NewGroupScreen(
                    matrix = matrix,
                    onBack = { screen = Screen.Rooms },
                    onCreated = { id, name -> screen = Screen.Chat(id, name) },
                )
            }

            Screen.Recovery -> {
                BackHandler { screen = Screen.Rooms }
                RecoveryScreen(matrix = matrix, onBack = { screen = Screen.Rooms })
            }
          }
          VerificationDialog(
              state = verification,
              onAccept = { scope.launch { matrix.acceptIncomingVerification() } },
              onApprove = { scope.launch { matrix.approveVerification() } },
              onDecline = { scope.launch { matrix.declineVerification() } },
              onCancel = { scope.launch { matrix.cancelVerification() } },
              onDismiss = { matrix.dismissVerification() },
          )
        }
    }
}
