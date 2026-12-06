package ir.pitist.chat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.pitist.chat.data.VerificationUi

@Composable
fun VerificationDialog(
    state: VerificationUi,
    onAccept: () -> Unit,
    onApprove: () -> Unit,
    onDecline: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (state) {
        VerificationUi.Idle -> Unit

        is VerificationUi.Incoming -> AlertDialog(
            onDismissRequest = onDecline,
            title = { Text("درخواست تأیید دستگاه") },
            text = { Text("دستگاه «${state.deviceName}» درخواست تأیید فرستاده است. اگر خودتان فرستاده‌اید ادامه دهید.") },
            confirmButton = { TextButton(onClick = onAccept) { Text("ادامه") } },
            dismissButton = { TextButton(onClick = onDecline) { Text("رد کردن") } },
        )

        VerificationUi.Waiting -> AlertDialog(
            onDismissRequest = {},
            title = { Text("در حال تأیید") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(end = 12.dp))
                    Text("روی دستگاه دیگر (مثلاً Element Web) درخواست را بپذیرید و روش «مقایسه ایموجی» را انتخاب کنید (کد QR در این اپ پشتیبانی نمی‌شود).")
                }
            },
            confirmButton = { TextButton(onClick = onCancel) { Text("لغو") } },
        )

        is VerificationUi.Compare -> AlertDialog(
            onDismissRequest = {},
            title = { Text("مقایسه") },
            text = {
                Column {
                    Text("این‌ها باید روی هر دو دستگاه دقیقاً یکسان و هم‌ترتیب باشند:")
                    if (state.emojis.isNotEmpty()) {
                        state.emojis.chunked(4).forEach { row ->
                            Row(
                                Modifier.fillMaxWidth().padding(top = 12.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                row.forEach { (symbol, description) ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(symbol, style = MaterialTheme.typography.headlineMedium)
                                        Text(description, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            state.decimals ?: "",
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = onApprove) { Text("یکسان هستند") } },
            dismissButton = { TextButton(onClick = onDecline) { Text("یکسان نیستند") } },
        )

        VerificationUi.Done -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("دستگاه تأیید شد ✅") },
            text = { Text("حالا کلیدهای پیام‌ها منتقل می‌شوند. پیام‌های قدیمی ممکن است چند لحظه بعد خوانده شوند.") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("باشه") } },
        )

        is VerificationUi.Failed -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("تأیید انجام نشد") },
            text = { Text(state.reason) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("باشه") } },
        )
    }
}
