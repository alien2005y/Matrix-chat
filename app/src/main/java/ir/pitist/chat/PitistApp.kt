package ir.pitist.chat

import android.app.Application
import ir.pitist.chat.data.MatrixService
import ir.pitist.chat.service.Notifier

class PitistApp : Application() {

    val matrix: MatrixService by lazy { MatrixService(this) }

    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannels(this)
        matrix.onNewMessage = { roomId, roomName ->
            Notifier.showMessage(this, roomId, roomName)
        }
    }
}
