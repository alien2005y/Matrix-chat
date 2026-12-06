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
    val isInvite: Boolean = false,
)

data class ReactionSummary(
    val key: String,
    val count: Int,
    val mine: Boolean,
)

data class ReplyPreview(
    val sender: String,
    val body: String,
)

data class ChatMessage(
    val id: String,
    val sender: String,
    val isOwn: Boolean,
    val body: String,
    val timeMs: Long,
    val undecryptable: Boolean = false,
    val deleted: Boolean = false,
    val edited: Boolean = false,
    val canEdit: Boolean = false,
    val canReply: Boolean = false,
    val reply: ReplyPreview? = null,
    val reactions: List<ReactionSummary> = emptyList(),
)

data class UserSummary(
    val userId: String,
    val displayName: String,
)

/** وضعیت فرایند تأیید دستگاه (Verification). */
sealed interface VerificationUi {
    data object Idle : VerificationUi
    data class Incoming(val deviceName: String) : VerificationUi
    data object Waiting : VerificationUi
    data class Compare(val emojis: List<Pair<String, String>>, val decimals: String?) : VerificationUi
    data object Done : VerificationUi
    data class Failed(val reason: String) : VerificationUi
}
