package ir.pitist.chat.data

/** مدل‌های ساده‌ای که UI می‌بیند؛ UI هیچ وابستگی مستقیمی به SDK ندارد. */

sealed interface AuthState {
    data object Unknown : AuthState
    data object LoggedOut : AuthState
    data object LoggedIn : AuthState
}

data class RoomSummary(
    val id: String,
    val name: String,
    val unread: Long,
    val isDirect: Boolean,
)

data class ChatMessage(
    val id: String,
    val sender: String,
    val isOwn: Boolean,
    val body: String,
    val timeMs: Long,
    val undecryptable: Boolean = false,
)

data class UserSummary(
    val userId: String,
    val displayName: String,
)
