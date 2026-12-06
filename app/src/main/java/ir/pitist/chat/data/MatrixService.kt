package ir.pitist.chat.data

import android.content.Context
import android.util.Base64
import ir.pitist.chat.BuildConfig
import ir.pitist.chat.Config
import ir.pitist.chat.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.matrix.rustcomponents.sdk.Client
import org.matrix.rustcomponents.sdk.ClientBuilder
import org.matrix.rustcomponents.sdk.CreateRoomParameters
import org.matrix.rustcomponents.sdk.EditedContent
import org.matrix.rustcomponents.sdk.EmbeddedEventDetails
import org.matrix.rustcomponents.sdk.EventOrTransactionId
import org.matrix.rustcomponents.sdk.EnableRecoveryProgress
import org.matrix.rustcomponents.sdk.EnableRecoveryProgressListener
import org.matrix.rustcomponents.sdk.HttpCertificate
import org.matrix.rustcomponents.sdk.HttpSettings
import org.matrix.rustcomponents.sdk.Membership
import org.matrix.rustcomponents.sdk.MsgLikeKind
import org.matrix.rustcomponents.sdk.ProfileDetails
import org.matrix.rustcomponents.sdk.RoomListEntriesDynamicFilterKind
import org.matrix.rustcomponents.sdk.RoomListEntriesListener
import org.matrix.rustcomponents.sdk.RoomListEntriesUpdate
import org.matrix.rustcomponents.sdk.RoomListEntriesWithDynamicAdaptersResult
import org.matrix.rustcomponents.sdk.RoomListService
import org.matrix.rustcomponents.sdk.Room
import org.matrix.rustcomponents.sdk.RoomPreset
import org.matrix.rustcomponents.sdk.RoomVisibility
import org.matrix.rustcomponents.sdk.Session
import org.matrix.rustcomponents.sdk.SessionVerificationController
import org.matrix.rustcomponents.sdk.SessionVerificationControllerDelegate
import org.matrix.rustcomponents.sdk.SessionVerificationData
import org.matrix.rustcomponents.sdk.SessionVerificationRequestDetails
import org.matrix.rustcomponents.sdk.SlidingSyncVersion
import org.matrix.rustcomponents.sdk.SlidingSyncVersionBuilder
import org.matrix.rustcomponents.sdk.SyncService
import org.matrix.rustcomponents.sdk.TaskHandle
import org.matrix.rustcomponents.sdk.Timeline
import org.matrix.rustcomponents.sdk.TimelineDiff
import org.matrix.rustcomponents.sdk.TimelineItem
import org.matrix.rustcomponents.sdk.TimelineItemContent
import org.matrix.rustcomponents.sdk.TimelineListener
import org.matrix.rustcomponents.sdk.ReceiptType
import org.matrix.rustcomponents.sdk.VerificationState
import org.matrix.rustcomponents.sdk.VerificationStateListener
import org.matrix.rustcomponents.sdk.messageEventContentFromMarkdown
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * تنها نقطه‌ای که با Matrix Rust SDK کار می‌کند.
 * اگر امضای API کتابخانه بین نسخه‌ها عوض شد، فقط همین فایل باید اصلاح شود.
 *
 * امنیت شبکه: کتابخانه Rust از Network Security Config اندروید استفاده نمی‌کند،
 * پس گواهی CA داخلی را مستقیم به ClientBuilder می‌دهیم و CAهای عمومی را خاموش می‌کنیم؛
 * یعنی اپ فقط به سرور خودمان اعتماد می‌کند.
 */
class MatrixService(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = SessionStore(context)
    private val startMutex = Mutex()
    private val dataDir = File(context.filesDir, "matrix").apply { mkdirs() }
    private val cacheDir = File(context.cacheDir, "matrix").apply { mkdirs() }

    private val _auth = MutableStateFlow<AuthState>(AuthState.Unknown)
    val auth: StateFlow<AuthState> = _auth.asStateFlow()

    private val _rooms = MutableStateFlow<List<RoomSummary>>(emptyList())
    val rooms: StateFlow<List<RoomSummary>> = _rooms.asStateFlow()

    private var client: Client? = null
    private var syncService: SyncService? = null
    private var roomListService: RoomListService? = null
    private var roomEntries: RoomListEntriesWithDynamicAdaptersResult? = null

    private val roomItems = mutableListOf<Room>()
    private val lastUnread = mutableMapOf<String, Long>()
    private var refreshJob: Job? = null

    /** برای اعلان پیام جدید وقتی اپ در پس‌زمینه است. */
    var onNewMessage: ((roomId: String, roomName: String) -> Unit)? = null
    @Volatile var appVisible: Boolean = false
    @Volatile var activeRoomId: String? = null

    val currentUserId: String? get() = store.load()?.userId

    fun hasSavedSession(): Boolean = store.hasSession()

    // ---------------------------------------------------------------- ورود

    private fun caPem(): ByteArray =
        context.resources.openRawResource(R.raw.pitist_ca).use { it.readBytes() }

    /**
     * گواهی CA داخلی را به نوع مورد نیاز SDK تبدیل می‌کند.
     * ابتدا فرمت DER (خود محتوای PEM بدون هدر) را امتحان می‌کنیم، چون بعضی نسخه‌ها
     * فرمت را تا لحظه ساخت کلاینت اعتبارسنجی نمی‌کنند؛ اگر نشد خود PEM را می‌دهیم.
     */
    private fun caCertificate(): HttpCertificate {
        val pem = caPem()
        val b64 = String(pem, Charsets.US_ASCII)
            .lineSequence()
            .filter { !it.startsWith("-----") }
            .joinToString("")
            .trim()
        val der = Base64.decode(b64, Base64.DEFAULT)
        return try {
            HttpCertificate.fromBytes(der)
        } catch (e: Exception) {
            HttpCertificate.fromBytes(pem)
        }
    }

    private suspend fun newClient(homeserverUrl: String): Client =
        ClientBuilder()
            .homeserverUrl(homeserverUrl)
            .sessionPaths(dataDir.absolutePath, cacheDir.absolutePath)
            .slidingSyncVersionBuilder(SlidingSyncVersionBuilder.DISCOVER)
            .httpSettings(
                HttpSettings(
                    disableSslVerification = false,
                    proxy = null,
                    userAgent = "PitistChat/${BuildConfig.VERSION_NAME}",
                    additionalRootCertificates = listOf(caCertificate()),
                    disableBuiltInRootCertificates = true,
                )
            )
            .build()

    /** اگر نشست ذخیره‌شده‌ای هست، بازیابی و همگام‌سازی را شروع می‌کند. چندبار صدا زدنش بی‌خطر است. */
    suspend fun ensureStarted() = startMutex.withLock {
        if (client != null) return@withLock
        val saved = store.load()
        if (saved == null) {
            _auth.value = AuthState.LoggedOut
            return@withLock
        }
        try {
            val c = newClient(saved.homeserverUrl)
            c.restoreSession(
                Session(
                    accessToken = saved.accessToken,
                    refreshToken = saved.refreshToken,
                    userId = saved.userId,
                    deviceId = saved.deviceId,
                    homeserverUrl = saved.homeserverUrl,
                    oauthData = null,
                    slidingSyncVersion = runCatching { SlidingSyncVersion.valueOf(saved.slidingSyncVersion) }
                        .getOrDefault(SlidingSyncVersion.UNSTABLE),
                )
            )
            startSync(c)
        } catch (e: Exception) {
            _auth.value = AuthState.LoggedOut
            throw e
        }
    }

    suspend fun login(username: String, password: String) = startMutex.withLock {
        val c = newClient(Config.HOMESERVER_URL)
        c.login(username.trim(), password, Config.DEVICE_NAME, null)
        val s = c.session()
        store.save(
            SessionStore.Saved(
                accessToken = s.accessToken,
                refreshToken = s.refreshToken,
                userId = s.userId,
                deviceId = s.deviceId,
                homeserverUrl = s.homeserverUrl,
                slidingSyncVersion = s.slidingSyncVersion.name,
            )
        )
        startSync(c)
    }

    suspend fun logout() = startMutex.withLock {
        runCatching { syncService?.stop() }
        runCatching { client?.logout() }
        client = null
        syncService = null
        roomListService = null
        roomEntries = null
        synchronized(roomItems) { roomItems.clear() }
        lastUnread.clear()
        _rooms.value = emptyList()
        runCatching { verificationStateHandle?.cancel() }
        verificationStateHandle = null
        verificationController = null
        pendingRequest = null
        lastVerificationInitError = null
        _verification.value = VerificationUi.Idle
        _deviceVerified.value = null
        store.clear()
        dataDir.deleteRecursively()
        dataDir.mkdirs()
        cacheDir.deleteRecursively()
        cacheDir.mkdirs()
        _auth.value = AuthState.LoggedOut
    }

    private suspend fun startSync(c: Client) {
        client = c
        val sync = c.syncService().finish()
        syncService = sync
        val rls = sync.roomListService()
        roomListService = rls

        val result = rls.allRooms().entriesWithDynamicAdapters(
            100u,
            object : RoomListEntriesListener {
                override fun onUpdate(roomEntriesUpdate: List<RoomListEntriesUpdate>) {
                    applyRoomUpdates(roomEntriesUpdate)
                }
            },
        )
        roomEntries = result
        result.controller().setFilter(RoomListEntriesDynamicFilterKind.NonLeft)

        sync.start()
        _auth.value = AuthState.LoggedIn
        scope.launch { initVerification(c) }
    }

    // ------------------------------------------------------------ لیست چت‌ها

    private fun applyRoomUpdates(updates: List<RoomListEntriesUpdate>) {
        synchronized(roomItems) {
            for (u in updates) {
                when (u) {
                    is RoomListEntriesUpdate.Append -> roomItems.addAll(u.values)
                    is RoomListEntriesUpdate.Clear -> roomItems.clear()
                    is RoomListEntriesUpdate.PushFront -> roomItems.add(0, u.value)
                    is RoomListEntriesUpdate.PushBack -> roomItems.add(u.value)
                    is RoomListEntriesUpdate.PopFront -> if (roomItems.isNotEmpty()) roomItems.removeAt(0)
                    is RoomListEntriesUpdate.PopBack -> if (roomItems.isNotEmpty()) roomItems.removeAt(roomItems.lastIndex)
                    is RoomListEntriesUpdate.Insert -> roomItems.add(u.index.toInt(), u.value)
                    is RoomListEntriesUpdate.Set -> roomItems[u.index.toInt()] = u.value
                    is RoomListEntriesUpdate.Remove -> roomItems.removeAt(u.index.toInt())
                    is RoomListEntriesUpdate.Truncate -> while (roomItems.size > u.length.toInt()) roomItems.removeAt(roomItems.lastIndex)
                    is RoomListEntriesUpdate.Reset -> {
                        roomItems.clear()
                        roomItems.addAll(u.values)
                    }
                    else -> Unit
                }
            }
        }
        refreshSummaries()
    }

    private fun refreshSummaries() {
        val snapshot = synchronized(roomItems) { roomItems.toList() }
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val list = snapshot.map { item ->
                val info = runCatching { item.roomInfo() }.getOrNull()
                RoomSummary(
                    id = item.id(),
                    name = info?.displayName ?: item.displayName() ?: item.id(),
                    unread = (info?.numUnreadMessages ?: 0uL).toLong(),
                    isDirect = info?.isDirect ?: false,
                    isInvite = info?.membership == Membership.INVITED,
                )
            }
            notifyNewMessages(list)
            _rooms.value = list
        }
    }

    private fun notifyNewMessages(list: List<RoomSummary>) {
        for (r in list) {
            val prev = lastUnread[r.id]
            val watching = appVisible && activeRoomId == r.id
            if (prev != null && r.unread > prev && !watching) {
                onNewMessage?.invoke(r.id, r.name)
            }
            lastUnread[r.id] = r.unread
        }
    }

    // ------------------------------------------------------------ شروع گفتگو

    suspend fun searchUsers(term: String): List<UserSummary> {
        val c = client ?: return emptyList()
        return c.searchUsers(term, 20uL).results.map {
            UserSummary(userId = it.userId, displayName = it.displayName ?: it.userId)
        }
    }

    /** اگر گفتگوی مستقیمی با این کاربر هست همان را برمی‌گرداند، وگرنه یک گفتگوی رمزنگاری‌شده می‌سازد. */
    suspend fun openOrCreateDirectChat(userId: String): String {
        val c = client ?: error("وارد نشده‌اید")
        val existing = runCatching { c.getDmRoom(userId)?.id() }.getOrNull()
        if (existing != null) return existing
        return c.createRoom(
            CreateRoomParameters(
                name = null,
                topic = null,
                isEncrypted = true,
                isDirect = true,
                visibility = RoomVisibility.Private,
                preset = RoomPreset.TRUSTED_PRIVATE_CHAT,
                invite = listOf(userId),
                avatar = null,
                powerLevelContentOverride = null,
                joinRuleOverride = null,
                historyVisibilityOverride = null,
                canonicalAlias = null,
            )
        )
    }

    // ---------------------------------------------------------------- گروه‌ها

    /** گروه رمزنگاری‌شده می‌سازد و شناسه‌اش را برمی‌گرداند. */
    suspend fun createGroup(name: String, topic: String?, members: List<String>): String {
        val c = client ?: error("وارد نشده‌اید")
        return c.createRoom(
            CreateRoomParameters(
                name = name.trim(),
                topic = topic?.trim()?.ifBlank { null },
                isEncrypted = true,
                isDirect = false,
                visibility = RoomVisibility.Private,
                preset = RoomPreset.PRIVATE_CHAT,
                invite = members,
                avatar = null,
                powerLevelContentOverride = null,
                joinRuleOverride = null,
                historyVisibilityOverride = null,
                canonicalAlias = null,
            )
        )
    }

    suspend fun acceptInvite(roomId: String) {
        val c = client ?: error("وارد نشده‌اید")
        c.joinRoomById(roomId)
    }

    suspend fun declineInvite(roomId: String) {
        val c = client ?: error("وارد نشده‌اید")
        c.getRoom(roomId)?.leave()
    }

    suspend fun leaveRoom(roomId: String) {
        val c = client ?: error("وارد نشده‌اید")
        c.getRoom(roomId)?.leave()
    }

    suspend fun inviteUser(roomId: String, userId: String) {
        val c = client ?: error("وارد نشده‌اید")
        val room = c.getRoom(roomId) ?: error("گفتگو پیدا نشد")
        room.inviteUserById(userId.trim())
    }

    // ------------------------------------------------------------ تأیید دستگاه

    private val _verification = MutableStateFlow<VerificationUi>(VerificationUi.Idle)
    val verification: StateFlow<VerificationUi> = _verification.asStateFlow()

    private val _deviceVerified = MutableStateFlow<Boolean?>(null)
    val deviceVerified: StateFlow<Boolean?> = _deviceVerified.asStateFlow()

    private var verificationController: SessionVerificationController? = null
    private var verificationStateHandle: TaskHandle? = null
    private var pendingRequest: SessionVerificationRequestDetails? = null

    private val verificationInitMutex = Mutex()
    @Volatile private var lastVerificationInitError: String? = null

    private fun buildDelegate(ctrl: SessionVerificationController) = object : SessionVerificationControllerDelegate {
        override fun didReceiveVerificationRequest(details: SessionVerificationRequestDetails) {
            pendingRequest = details
            val name = (details.deviceDisplayName ?: "").ifBlank { details.deviceId }
            _verification.value = VerificationUi.Incoming(name)
        }

        override fun didAcceptVerificationRequest() {
            _verification.value = VerificationUi.Waiting
            scope.launch { runCatching { ctrl.startSasVerification() } }
        }

        override fun didStartSasVerification() {
            _verification.value = VerificationUi.Waiting
        }

        override fun didReceiveVerificationData(data: SessionVerificationData) {
            _verification.value = when (data) {
                is SessionVerificationData.Emojis -> VerificationUi.Compare(
                    emojis = data.emojis.map { it.symbol() to it.description() },
                    decimals = null,
                )
                is SessionVerificationData.Decimals -> VerificationUi.Compare(
                    emojis = emptyList(),
                    decimals = data.values.joinToString(" ") { it.toString() },
                )
                else -> VerificationUi.Failed("نوع تأیید پشتیبانی نمی‌شود")
            }
        }

        override fun didFail() {
            _verification.value = VerificationUi.Failed("تأیید ناموفق بود")
        }

        override fun didCancel() {
            _verification.value = VerificationUi.Failed("تأیید لغو شد")
        }

        override fun didFinish() {
            _verification.value = VerificationUi.Done
        }
    }

    /**
     * کنترلر تأیید را می‌سازد. این کار تا وقتی هویت رمزنگاری خودمان از سرور نیامده خطا می‌دهد،
     * پس اول هویت را از سرور می‌گیریم و در صورت خطا دلیلش را نگه می‌داریم.
     */
    private suspend fun ensureVerificationController(): SessionVerificationController? =
        verificationInitMutex.withLock {
            verificationController?.let { return@withLock it }
            val c = client ?: return@withLock null
            try {
                withTimeoutOrNull(15_000) { runCatching { c.encryption().waitForE2eeInitializationTasks() } }
                runCatching { c.encryption().userIdentity(c.userId(), true) }
                val ctrl = c.getSessionVerificationController()
                ctrl.setDelegate(buildDelegate(ctrl))
                verificationController = ctrl
                lastVerificationInitError = null
                ctrl
            } catch (e: Exception) {
                lastVerificationInitError = e.message ?: e.toString()
                null
            }
        }

    private suspend fun initVerification(c: Client) {
        runCatching {
            val enc = c.encryption()
            _deviceVerified.value = enc.verificationState() == VerificationState.VERIFIED
            verificationStateHandle = enc.verificationStateListener(object : VerificationStateListener {
                override fun onUpdate(status: VerificationState) {
                    _deviceVerified.value = status == VerificationState.VERIFIED
                }
            })
        }
        repeat(10) {
            if (ensureVerificationController() != null) return
            delay(4000)
        }
    }

    /** از این دستگاه درخواست تأیید می‌فرستد؛ باید روی دستگاه دیگر (مثلاً Element Web) قبول شود. */
    suspend fun requestVerification() {
        val ctrl = ensureVerificationController() ?: run {
            _verification.value = VerificationUi.Failed("آماده نشد: ${lastVerificationInitError ?: "هنوز همگام‌سازی کامل نشده"}")
            return
        }
        _verification.value = VerificationUi.Waiting
        try {
            ctrl.requestDeviceVerification()
        } catch (e: Exception) {
            _verification.value = VerificationUi.Failed(e.message ?: "خطای نامشخص")
        }
    }

    suspend fun acceptIncomingVerification() {
        val ctrl = verificationController ?: return
        val req = pendingRequest ?: return
        _verification.value = VerificationUi.Waiting
        try {
            ctrl.acknowledgeVerificationRequest(req.senderProfile.userId, req.flowId)
            ctrl.acceptVerificationRequest()
        } catch (e: Exception) {
            _verification.value = VerificationUi.Failed(e.message ?: "خطای نامشخص")
        }
    }

    suspend fun approveVerification() {
        try {
            verificationController?.approveVerification()
        } catch (e: Exception) {
            _verification.value = VerificationUi.Failed(e.message ?: "خطای نامشخص")
        }
    }

    suspend fun declineVerification() {
        runCatching { verificationController?.declineVerification() }
        _verification.value = VerificationUi.Idle
    }

    suspend fun cancelVerification() {
        runCatching { verificationController?.cancelVerification() }
        _verification.value = VerificationUi.Idle
    }

    fun dismissVerification() {
        _verification.value = VerificationUi.Idle
    }

    // ------------------------------------------------------- کلید بازیابی E2EE

    /** کلید بازیابی می‌سازد. اگر کاربر دستگاهش را گم کند، فقط با همین کلید می‌تواند تاریخچه را برگرداند. */
    suspend fun createRecoveryKey(): String {
        val c = client ?: error("وارد نشده‌اید")
        return c.encryption().enableRecovery(
            false,
            null,
            object : EnableRecoveryProgressListener {
                override fun onUpdate(status: EnableRecoveryProgress) {}
            },
        )
    }

    suspend fun recoverWithKey(key: String) {
        val c = client ?: error("وارد نشده‌اید")
        c.encryption().recover(key.trim())
    }

    // ------------------------------------------------------------------ چت

    suspend fun openChat(roomId: String): ChatSession {
        val c = client ?: error("وارد نشده‌اید")
        val room = c.getRoom(roomId) ?: error("گفتگو پیدا نشد")
        val timeline = room.timeline()
        val me = runCatching { c.userId() }.getOrDefault("")
        return ChatSession(timeline, me).also { it.start() }
    }

    class ChatSession(private val timeline: Timeline, private val myUserId: String) {
        private val items = mutableListOf<TimelineItem>()
        private val eventIds = ConcurrentHashMap<String, EventOrTransactionId>()
        private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
        val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()
        private var handle: TaskHandle? = null

        suspend fun start() {
            handle = timeline.addListener(object : TimelineListener {
                override fun onUpdate(diff: List<TimelineDiff>) {
                    apply(diff)
                }
            })
            runCatching { timeline.paginateBackwards(40u) }
            runCatching { timeline.markAsRead(ReceiptType.READ) }
        }

        suspend fun loadOlder() {
            runCatching { timeline.paginateBackwards(30u) }
        }

        suspend fun send(text: String) {
            val t = text.trim()
            if (t.isEmpty()) return
            timeline.send(messageEventContentFromMarkdown(t))
        }

        /** پاسخ به یک پیام. */
        suspend fun reply(messageId: String, text: String) {
            val t = text.trim()
            if (t.isEmpty()) return
            val eventId = (eventIds[messageId] as? EventOrTransactionId.EventId)?.eventId
                ?: error("این پیام هنوز ارسال نشده است")
            timeline.sendReply(messageEventContentFromMarkdown(t), eventId)
        }

        /** ویرایش پیام خودمان. */
        suspend fun edit(messageId: String, text: String) {
            val t = text.trim()
            if (t.isEmpty()) return
            val id = eventIds[messageId] ?: error("پیام پیدا نشد")
            timeline.edit(id, EditedContent.RoomMessage(messageEventContentFromMarkdown(t)))
        }

        /** حذف پیام (برای همه). */
        suspend fun delete(messageId: String) {
            val id = eventIds[messageId] ?: error("پیام پیدا نشد")
            timeline.redactEvent(id, null)
        }

        /** اگر این ری‌اکشن را قبلاً زده‌ایم برش می‌دارد، وگرنه اضافه می‌کند. */
        suspend fun toggleReaction(messageId: String, key: String) {
            val id = eventIds[messageId] ?: error("پیام پیدا نشد")
            timeline.toggleReaction(id, key)
        }

        fun close() {
            runCatching { handle?.cancel() }
        }

        private fun apply(diff: List<TimelineDiff>) {
            synchronized(items) {
                for (d in diff) {
                    when (d) {
                        is TimelineDiff.Append -> items.addAll(d.values)
                        is TimelineDiff.Clear -> items.clear()
                        is TimelineDiff.PushFront -> items.add(0, d.value)
                        is TimelineDiff.PushBack -> items.add(d.value)
                        is TimelineDiff.PopFront -> if (items.isNotEmpty()) items.removeAt(0)
                        is TimelineDiff.PopBack -> if (items.isNotEmpty()) items.removeAt(items.lastIndex)
                        is TimelineDiff.Insert -> items.add(d.index.toInt(), d.value)
                        is TimelineDiff.Set -> items[d.index.toInt()] = d.value
                        is TimelineDiff.Remove -> items.removeAt(d.index.toInt())
                        is TimelineDiff.Truncate -> while (items.size > d.length.toInt()) items.removeAt(items.lastIndex)
                        is TimelineDiff.Reset -> {
                            items.clear()
                            items.addAll(d.values)
                        }
                        else -> Unit
                    }
                }
                _messages.value = items.mapNotNull { toMessage(it) }
            }
        }

        private fun nameOf(profile: ProfileDetails, userId: String): String =
            (profile as? ProfileDetails.Ready)?.displayName ?: userId

        private fun previewOf(content: TimelineItemContent): String {
            val like = content as? TimelineItemContent.MsgLike ?: return "…"
            return when (val kind = like.content.kind) {
                is MsgLikeKind.Message -> kind.content.body
                is MsgLikeKind.Redacted -> "پیام حذف شده"
                else -> "…"
            }
        }

        private fun toMessage(item: TimelineItem): ChatMessage? {
            val ev = item.asEvent() ?: return null
            val like = (ev.content as? TimelineItemContent.MsgLike)?.content ?: return null

            val body: String
            var undecryptable = false
            var deleted = false
            var edited = false
            when (val kind = like.kind) {
                is MsgLikeKind.Message -> {
                    body = kind.content.body
                    edited = kind.content.isEdited
                }
                is MsgLikeKind.UnableToDecrypt -> {
                    body = "🔒 این پیام روی این دستگاه قابل خواندن نیست"
                    undecryptable = true
                }
                is MsgLikeKind.Redacted -> {
                    body = "🚫 این پیام حذف شد"
                    deleted = true
                }
                else -> return null
            }

            val id = item.uniqueId().id
            eventIds[id] = ev.eventOrTransactionId
            val hasEventId = ev.eventOrTransactionId is EventOrTransactionId.EventId

            val reply = like.inReplyTo?.let { r ->
                when (val d = r.event()) {
                    is EmbeddedEventDetails.Ready -> ReplyPreview(nameOf(d.senderProfile, d.sender), previewOf(d.content))
                    else -> ReplyPreview("", "…")
                }
            }

            val reactions = ev.reactions.map { r ->
                ReactionSummary(
                    key = r.key,
                    count = r.senders.size,
                    mine = r.senders.any { it.senderId == myUserId },
                )
            }

            return ChatMessage(
                id = id,
                sender = nameOf(ev.senderProfile, ev.sender),
                isOwn = ev.isOwn,
                body = body,
                timeMs = ev.timestamp.toLong(),
                undecryptable = undecryptable,
                deleted = deleted,
                edited = edited,
                canEdit = ev.isOwn && ev.isEditable && !deleted && hasEventId,
                canReply = ev.canBeRepliedTo && hasEventId && !deleted,
                reply = reply,
                reactions = reactions,
            )
        }
    }
}
