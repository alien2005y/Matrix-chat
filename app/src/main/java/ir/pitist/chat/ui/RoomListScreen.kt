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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
    onRecovery: () -> Unit,
    deviceVerified: Boolean?,
    onVerify: () -> Unit,
    onBatterySettings: () -> Unit,
    onLogout: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }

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
            FloatingActionButton(onClick = onNewChat) { Text("＋") }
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
            if (rooms.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("هنوز گفتگویی ندارید. با دکمه ＋ یک گفتگوی تازه شروع کنید.", modifier = Modifier.padding(24.dp))
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(rooms, key = { it.id }) { room ->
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
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
