package ir.pitist.chat.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.pitist.chat.data.MatrixService
import ir.pitist.chat.data.UserSummary
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatScreen(
    matrix: MatrixService,
    onPick: (UserSummary) -> Unit,
    onBack: () -> Unit,
    error: String?,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<UserSummary>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(350) // تا کاربر تایپ را تمام کند
        try {
            results = matrix.searchUsers(query.trim())
            searchError = null
        } catch (e: Exception) {
            searchError = "جست‌وجو ناموفق بود: ${e.message ?: "خطای نامشخص"}"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("گفتگوی تازه") },
                navigationIcon = { TextButton(onClick = onBack) { Text("بازگشت") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("نام یا نام کاربری") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            (error ?: searchError)?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(results, key = { it.userId }) { u ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(u) }
                            .padding(vertical = 12.dp)
                    ) {
                        Text(u.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(u.userId, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
