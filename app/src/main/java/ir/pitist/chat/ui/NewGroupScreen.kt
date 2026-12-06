package ir.pitist.chat.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.pitist.chat.data.MatrixService
import ir.pitist.chat.data.UserSummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewGroupScreen(
    matrix: MatrixService,
    onBack: () -> Unit,
    onCreated: (roomId: String, name: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<UserSummary>>(emptyList()) }
    var members by remember { mutableStateOf<List<UserSummary>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(350)
        try {
            results = matrix.searchUsers(query.trim())
        } catch (e: Exception) {
            error = "جست‌وجو ناموفق بود: ${e.message ?: "خطای نامشخص"}"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("گروه تازه") },
                navigationIcon = { TextButton(onClick = onBack) { Text("بازگشت") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("نام گروه") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it },
                label = { Text("توضیح (اختیاری)") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                maxLines = 3,
            )

            if (members.isNotEmpty()) {
                Text("اعضای دعوت‌شده", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                members.forEach { u ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(u.displayName, modifier = Modifier.weight(1f))
                        TextButton(onClick = { members = members.filter { it.userId != u.userId } }) { Text("✕") }
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("افزودن عضو (نام یا نام کاربری)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
            }

            LazyColumn(Modifier.weight(1f)) {
                items(results.filter { r -> members.none { it.userId == r.userId } }, key = { it.userId }) { u ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                members = members + u
                                query = ""
                                results = emptyList()
                            }
                            .padding(vertical = 10.dp)
                    ) {
                        Text(u.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(u.userId, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                    HorizontalDivider()
                }
            }

            Button(
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val id = matrix.createGroup(name, topic, members.map { it.userId })
                            onCreated(id, name.trim())
                        } catch (e: Exception) {
                            error = "ساخت گروه ناموفق بود: ${e.message ?: "خطای نامشخص"}"
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = name.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text(if (busy) "در حال ساخت…" else "ساخت گروه") }
        }
    }
}
