package ir.pitist.chat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.pitist.chat.data.ChatMessage
import ir.pitist.chat.data.MatrixService
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    matrix: MatrixService,
    roomId: String,
    title: String,
    onBack: () -> Unit,
) {
    var session by remember { mutableStateOf<MatrixService.ChatSession?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var sendError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(roomId) {
        matrix.activeRoomId = roomId
        try {
            session = matrix.openChat(roomId)
        } catch (e: Exception) {
            loadError = "باز کردن گفتگو ناموفق بود: ${e.message ?: "خطای نامشخص"}"
        }
    }
    DisposableEffect(roomId) {
        onDispose {
            matrix.activeRoomId = null
            session?.close()
        }
    }

    val messages by (session?.messages ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList<ChatMessage>()))
        .collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { TextButton(onClick = onBack) { Text("بازگشت") } },
            )
        },
        bottomBar = {
            Column(Modifier.padding(8.dp)) {
                sendError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("پیام…") },
                        modifier = Modifier.weight(1f),
                        maxLines = 4,
                    )
                    Button(
                        onClick = {
                            val text = draft
                            draft = ""
                            sendError = null
                            scope.launch {
                                try {
                                    session?.send(text)
                                } catch (e: Exception) {
                                    draft = text
                                    sendError = "ارسال ناموفق بود: ${e.message ?: "خطای نامشخص"}"
                                }
                            }
                        },
                        enabled = session != null && draft.isNotBlank(),
                        modifier = Modifier.padding(start = 8.dp),
                    ) { Text("ارسال") }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                loadError != null -> Text(loadError!!, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    reverseLayout = true,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(messages.asReversed(), key = { it.id }) { MessageBubble(it) }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(m: ChatMessage) {
    val time = remember(m.timeMs) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.timeMs)) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (m.isOwn) Arrangement.Start else Arrangement.End,
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (m.isOwn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!m.isOwn) {
                    Text(m.sender, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    m.body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (m.undecryptable) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                )
                Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}
