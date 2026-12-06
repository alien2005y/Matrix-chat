package ir.pitist.chat.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.pitist.chat.data.ChatMessage
import ir.pitist.chat.data.MatrixService
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QuickReactions = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    matrix: MatrixService,
    roomId: String,
    title: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var session by remember { mutableStateOf<MatrixService.ChatSession?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var sendError by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<ChatMessage?>(null) }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var editing by remember { mutableStateOf<ChatMessage?>(null) }
    var confirmDelete by remember { mutableStateOf<ChatMessage?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var showAddMember by remember { mutableStateOf(false) }
    var showLeave by remember { mutableStateOf(false) }
    var memberId by remember { mutableStateOf("") }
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

    fun runAction(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                sendError = "انجام نشد: ${e.message ?: "خطای نامشخص"}"
            }
        }
    }

    // ---- منوی عملیات روی پیام
    selected?.let { m ->
        AlertDialog(
            onDismissRequest = { selected = null },
            confirmButton = {},
            text = {
                Column {
                    if (!m.deleted && !m.undecryptable) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            QuickReactions.forEach { e ->
                                TextButton(onClick = {
                                    selected = null
                                    runAction { session?.toggleReaction(m.id, e) }
                                }) { Text(e, style = MaterialTheme.typography.titleLarge) }
                            }
                        }
                    }
                    if (m.canReply) {
                        TextButton(onClick = { selected = null; editing = null; replyTo = m }) { Text("پاسخ") }
                    }
                    if (!m.deleted && !m.undecryptable) {
                        TextButton(onClick = {
                            selected = null
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("message", m.body))
                        }) { Text("کپی متن") }
                    }
                    if (m.canEdit) {
                        TextButton(onClick = {
                            selected = null
                            replyTo = null
                            editing = m
                            draft = m.body
                        }) { Text("ویرایش") }
                    }
                    if (m.isOwn && !m.deleted) {
                        TextButton(onClick = { selected = null; confirmDelete = m }) {
                            Text("حذف", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
        )
    }

    confirmDelete?.let { m ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("حذف پیام") },
            text = { Text("این پیام برای همه حذف می‌شود. ادامه می‌دهید؟") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    runAction { session?.delete(m.id) }
                }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("انصراف") } },
        )
    }

    if (showAddMember) {
        AlertDialog(
            onDismissRequest = { showAddMember = false },
            title = { Text("افزودن عضو") },
            text = {
                OutlinedTextField(
                    value = memberId,
                    onValueChange = { memberId = it },
                    label = { Text("شناسه کامل، مثل @نام:pitist.ir") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = memberId.trim().startsWith("@") && memberId.contains(":"),
                    onClick = {
                        val id = memberId
                        showAddMember = false
                        memberId = ""
                        runAction { matrix.inviteUser(roomId, id) }
                    },
                ) { Text("دعوت") }
            },
            dismissButton = { TextButton(onClick = { showAddMember = false }) { Text("انصراف") } },
        )
    }

    if (showLeave) {
        AlertDialog(
            onDismissRequest = { showLeave = false },
            title = { Text("ترک گفتگو") },
            text = { Text("از این گفتگو خارج می‌شوید و دیگر پیام‌هایش را نمی‌بینید. ادامه می‌دهید؟") },
            confirmButton = {
                TextButton(onClick = {
                    showLeave = false
                    scope.launch {
                        try {
                            matrix.leaveRoom(roomId)
                            onBack()
                        } catch (e: Exception) {
                            sendError = "خروج ناموفق بود: ${e.message ?: "خطای نامشخص"}"
                        }
                    }
                }) { Text("ترک کردن", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showLeave = false }) { Text("انصراف") } },
        )
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { TextButton(onClick = onBack) { Text("بازگشت") } },
                actions = {
                    Box {
                        TextButton(onClick = { menuOpen = true }) { Text("⋮") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("افزودن عضو") }, onClick = { menuOpen = false; showAddMember = true })
                            DropdownMenuItem(text = { Text("ترک گفتگو") }, onClick = { menuOpen = false; showLeave = true })
                        }
                    }
                },
            )
        },
        bottomBar = {
            Column(Modifier.padding(8.dp)) {
                sendError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                replyTo?.let { r ->
                    ComposerBanner(
                        label = "پاسخ به ${r.sender}",
                        text = r.body,
                        onCancel = { replyTo = null },
                    )
                }
                editing?.let { e ->
                    ComposerBanner(
                        label = "ویرایش پیام",
                        text = e.body,
                        onCancel = { editing = null; draft = "" },
                    )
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
                            val edit = editing
                            val rep = replyTo
                            draft = ""
                            sendError = null
                            editing = null
                            replyTo = null
                            scope.launch {
                                try {
                                    when {
                                        edit != null -> session?.edit(edit.id, text)
                                        rep != null -> session?.reply(rep.id, text)
                                        else -> session?.send(text)
                                    }
                                } catch (e: Exception) {
                                    draft = text
                                    editing = edit
                                    replyTo = rep
                                    sendError = "ارسال ناموفق بود: ${e.message ?: "خطای نامشخص"}"
                                }
                            }
                        },
                        enabled = session != null && draft.isNotBlank(),
                        modifier = Modifier.padding(start = 8.dp),
                    ) { Text(if (editing != null) "ثبت" else "ارسال") }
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
                    items(messages.asReversed(), key = { it.id }) { m ->
                        MessageBubble(
                            m = m,
                            onLongPress = { selected = m },
                            onReact = { key -> runAction { session?.toggleReaction(m.id, key) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerBanner(label: String, text: String, onCancel: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
    ) {
        Row(Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onCancel) { Text("✕") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(m: ChatMessage, onLongPress: () -> Unit, onReact: (String) -> Unit) {
    val time = remember(m.timeMs) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.timeMs)) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (m.isOwn) Arrangement.Start else Arrangement.End,
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (m.isOwn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .combinedClickable(onClick = {}, onLongClick = onLongPress),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!m.isOwn) {
                    Text(m.sender, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                m.reply?.let { r ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    ) {
                        Column(Modifier.padding(8.dp)) {
                            if (r.sender.isNotBlank()) {
                                Text(r.sender, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(r.body, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text(
                    m.body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (m.undecryptable || m.deleted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                )
                if (m.reactions.isNotEmpty()) {
                    Row(
                        Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        m.reactions.forEach { r ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (r.mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
                                modifier = Modifier.clickable { onReact(r.key) },
                            ) {
                                Text(
                                    "${r.key} ${r.count}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
                Text(
                    if (m.edited) "$time · ویرایش‌شده" else time,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}
