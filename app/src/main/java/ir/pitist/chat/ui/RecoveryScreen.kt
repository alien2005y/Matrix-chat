package ir.pitist.chat.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.pitist.chat.data.MatrixService
import kotlinx.coroutines.launch

/**
 * پیام‌ها سرتاسر رمزنگاری می‌شوند. کلید بازیابی تنها راه برگرداندن تاریخچه پیام‌هاست
 * وقتی گوشی گم یا اپ دوباره نصب شود. مدیر سرور هم نمی‌تواند آن را بازیابی کند.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryScreen(matrix: MatrixService, onBack: () -> Unit) {
    var key by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("کلید بازیابی پیام‌ها") },
                navigationIcon = { TextButton(onClick = onBack) { Text("بازگشت") } },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                "پیام‌های شما سرتاسر رمزنگاری می‌شوند. اگر گوشی‌تان را گم کنید یا اپ را دوباره نصب کنید، " +
                    "فقط با کلید بازیابی می‌توانید پیام‌های قبلی را برگردانید. مدیر سرور هم نمی‌تواند این کلید را بازسازی کند.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {
                    busy = true
                    message = null
                    scope.launch {
                        try {
                            key = matrix.createRecoveryKey()
                        } catch (e: Exception) {
                            message = "ساخت کلید ناموفق بود: ${e.message ?: "خطای نامشخص"}"
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("ساخت کلید بازیابی") }

            key?.let {
                Spacer(Modifier.height(12.dp))
                Text("این کلید را همین حالا در جای امنی یادداشت کنید. دوباره نشان داده نمی‌شود:", color = MaterialTheme.colorScheme.error)
                SelectionContainer {
                    Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp))
                }
            }

            Spacer(Modifier.height(32.dp))
            Text("بازیابی با کلید", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("کلید بازیابی") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    busy = true
                    message = null
                    scope.launch {
                        try {
                            matrix.recoverWithKey(input)
                            message = "بازیابی انجام شد."
                        } catch (e: Exception) {
                            message = "بازیابی ناموفق بود: ${e.message ?: "خطای نامشخص"}"
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && input.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("بازیابی") }

            message?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
