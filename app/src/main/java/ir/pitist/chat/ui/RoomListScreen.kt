package ir.pitist.chat.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.pitist.chat.data.RoomSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomListScreen(
    rooms: List<RoomSummary>,
    onOpen: (RoomSummary) -> Unit,
    onNewChat: () -> Unit,
    onNewGroup: () -> Unit,
    onAcceptInvite: (RoomSummary) -> Unit,
    onDeclineInvite: (RoomSummary) -> Unit,
    onRecovery: () -> Unit,
    deviceVerified: Boolean?,
    onVerify: () -> Unit,
    onBatterySettings: () -> Unit,
    onLogout: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }

    val chats = rooms.filter { it.isDirect }
    val groups = rooms.filter { !it.isDirect }
    val shown = if (tab == 0) chats else groups
    val chatUnread = chats.filter { !it.isInvite }.sumOf { it.unread }
    val groupUnread = groups.filter { !it.isInvite }.sumOf { it.unread }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("پیتیست چت") },
                actions = {
                    Box {
                        TextButton(onClick = { menu = true }) { Text("⋮") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("تأیید این دستگاه") }, onClick = { menu = false; onVerify() })
                            DropdownMenuItem(text = { Text("کلید بازیابی پیام‌ها") }, onClick = { menu = false; onRecovery() })
                            DropdownMenuItem(text = { Text("تنظیم اعلان‌ها و باتری") }, onClick = { menu = false; onBatterySettings() })
                            DropdownMenuItem(text = { Text("خروج از حساب") }, onClick = { menu = false; onLogout() })
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { if (tab == 0) onNewChat() else onNewGroup() }) { Text("＋") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (deviceVerified == false) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().clickable { onVerify() },
                ) {
                    Text(
                        "این دستگاه هنوز تأیید نشده؛ پیام‌های قدیمی خوانده نمی‌شوند. برای تأیید اینجا بزنید.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            TabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text(if (chatUnread > 0) "چت‌ها ($chatUnread)" else "چت‌ها") },
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text(if (groupUnread > 0) "گروه‌ها ($groupUnread)" else "گروه‌ها") },
                )
            }

            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (tab == 0) "هنوز گفتگویی ندارید. با دکمه ＋ یک گفتگوی تازه شروع کنید."
                        else "هنوز در گروهی نیستید. با دکمه ＋ یک گروه بسازید.",
                        modifier = Modifier.padding(24.dp),
                    )
                }
            } else {
                // دعوت‌ها بالای لیست
                val sorted = shown.sortedByDescending { it.isInvite }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(sorted, key = { it.id }) { room ->
                        if (room.isInvite) {
                            InviteRow(room, onAcceptInvite, onDeclineInvite)
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpen(room) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(room.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                if (room.unread > 0) {
                                    Text(
                                        room.unread.toString(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun InviteRow(
    room: RoomSummary,
    onAccept: (RoomSummary) -> Unit,
    onDecline: (RoomSummary) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(room.name, style = MaterialTheme.typography.titleMedium)
        Text("دعوت‌نامه", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { onAccept(room) }) { Text("قبول") }
            TextButton(onClick = { onDecline(room) }) { Text("رد") }
        }
    }
}
