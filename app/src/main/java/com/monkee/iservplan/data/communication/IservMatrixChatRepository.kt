package com.monkee.iservplan.data.communication

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * Result of a read-only Matrix operation executed inside the existing authenticated WebView.
 */
sealed interface MatrixLoadState {
    data object Idle : MatrixLoadState
    data object Loading : MatrixLoadState
    data object Ready : MatrixLoadState
    data object SessionExpired : MatrixLoadState
    data class Error(val message: String, val isOffline: Boolean = false) : MatrixLoadState
}

/**
 * Pure-Kotlin parser for Matrix JSON payloads produced by the WebView same-origin bridge.
 * Never logs or persists tokens, cookies, or message contents.
 */
object MatrixJsonParser {

    fun unwrapEvalString(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed == "null") return null
        return try {
            val tok = JSONTokener(trimmed).nextValue()
            when (tok) {
                is String -> tok
                else -> trimmed
            }
        } catch (_: Exception) {
            trimmed
        }
    }

    fun parseChannelsResponse(rawJson: String): Pair<MatrixLoadState, List<Channel>> {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull()
            ?: return MatrixLoadState.Error("Antwort vom Messenger konnte nicht gelesen werden.") to emptyList()

        val status = obj.optString("status")
        if (status == "session_expired") {
            return MatrixLoadState.SessionExpired to emptyList()
        }
        if (status == "offline") {
            return MatrixLoadState.Error("Keine Verbindung zu IServ.", isOffline = true) to emptyList()
        }
        if (status != "ok") {
            val msg = obj.optString("message").ifBlank { "Kanäle konnten nicht geladen werden." }
            return MatrixLoadState.Error(msg) to emptyList()
        }

        val arr = obj.optJSONArray("rooms") ?: JSONArray()
        val list = ArrayList<Channel>(arr.length())
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            val id = r.optString("id").trim()
            if (id.isEmpty()) continue
            val isEncrypted = r.optBoolean("isEncrypted", false)
            val name = r.optString("name").trim().ifBlank { "Kanal" }
            val description = r.optString("topic").trim()
            val memberCount = r.optInt("memberCount", 0).coerceAtLeast(0)
            val lastTs = r.optLong("lastActivityMillis", 0L)
            val unread = r.optInt("unreadCount", 0).coerceAtLeast(0)
            val mention = r.optInt("mentionCount", 0).coerceAtLeast(0)
            val isDirect = r.optBoolean("isDirect", false)
            val rawPreview = r.optString("lastMessagePreview").trim()
            val preview = when {
                isEncrypted -> "Verschlüsselter Raum – in IServ öffnen"
                rawPreview.isNotBlank() -> rawPreview
                else -> "Keine Nachrichten geladen"
            }
            list.add(
                Channel(
                    id = id,
                    name = name,
                    description = description,
                    memberCount = memberCount,
                    lastMessagePreview = preview,
                    lastActivityMillis = lastTs,
                    unreadCount = unread,
                    isMuted = false,
                    isPinned = false,
                    mentionCount = mention,
                    isDirect = isDirect,
                    isEncrypted = isEncrypted
                )
            )
        }
        val sorted = list.sortedByDescending { it.lastActivityMillis }
        return MatrixLoadState.Ready to sorted
    }

    fun parseMessagesResponse(rawJson: String, channelId: String): Pair<MatrixLoadState, List<ChatMessage>> {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull()
            ?: return MatrixLoadState.Error("Nachrichten konnten nicht gelesen werden.") to emptyList()

        val status = obj.optString("status")
        if (status == "session_expired") {
            return MatrixLoadState.SessionExpired to emptyList()
        }
        if (status == "offline") {
            return MatrixLoadState.Error("Keine Verbindung zu IServ.", isOffline = true) to emptyList()
        }
        if (status != "ok") {
            val msg = obj.optString("message").ifBlank { "Nachrichten konnten nicht geladen werden." }
            return MatrixLoadState.Error(msg) to emptyList()
        }

        val myUserId = obj.optString("userId")
        val arr = obj.optJSONArray("messages") ?: JSONArray()
        val list = ArrayList<ChatMessage>(arr.length())
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val id = m.optString("id").trim()
            if (id.isEmpty()) continue
            val senderId = m.optString("sender").trim()
            val senderName = m.optString("senderName").trim().ifBlank { senderId.removePrefix("@").substringBefore(":") }
            val ts = m.optLong("timestampMillis", 0L)
            val isEncrypted = m.optBoolean("isEncrypted", false)
            val isSystem = m.optBoolean("isSystem", false)
            val rawBody = m.optString("body").trim()
            val body = if (isEncrypted) "Verschlüsselte Nachricht – in IServ öffnen" else rawBody
            val attachmentName = m.optString("attachmentName").trim()
            val attachments = if (attachmentName.isNotEmpty()) listOf(attachmentName) else emptyList()
            list.add(
                ChatMessage(
                    id = id,
                    channelId = channelId,
                    senderId = senderId,
                    senderName = senderName.ifBlank { "Unbekannt" },
                    body = body,
                    timestampMillis = ts,
                    isOwn = myUserId.isNotEmpty() && senderId == myUserId,
                    isSystem = isSystem,
                    isPinned = false,
                    isImportant = false,
                    reactions = emptyList(),
                    attachmentNames = attachments,
                    isEncrypted = isEncrypted
                )
            )
        }
        val sorted = list.sortedBy { it.timestampMillis }
        return MatrixLoadState.Ready to sorted
    }

    fun buildJsStringLiteral(value: String): String = JSONObject.quote(value)
}

/**
 * Strictly READ-ONLY Matrix ChatRepository backed by the existing authenticated IServ WebView.
 *
 * Confirmed endpoints (2026-12-20, A142 read-only CDP probe):
 * - POST /iserv/messenger/authenticate (same-origin cookie -> in-memory access_token + user_id)
 * - GET /_matrix/client/v3/sync?timeout=0&filter=... (presence off, no read receipts)
 * - GET /_matrix/client/v3/rooms/<roomId>/messages?dir=b&limit=40
 *
 * Safety:
 * - Tokens live strictly inside the WebView JS closure in memory; never persisted or logged.
 * - Zero write calls: no read receipts, no presence, no typing, no sends, no reactions, no mutes.
 * - Encrypted rooms & events are shown as locked placeholders and never faked.
 */
class IservMatrixChatRepository(
    private val evaluateJs: ((script: String, callback: (String?) -> Unit) -> Unit)? = null
) : ChatRepository {

    override val capabilities: CommunicationCapabilities = CommunicationCapabilities.READ_ONLY_MATRIX

    private val _loadState = MutableStateFlow<MatrixLoadState>(MatrixLoadState.Idle)
    val loadState: StateFlow<MatrixLoadState> = _loadState.asStateFlow()

    private val _channels = MutableStateFlow<List<Channel>>(emptyList())
    val channels: StateFlow<List<Channel>> = _channels.asStateFlow()

    private val _messagesByChannel = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    val messagesByChannel: StateFlow<Map<String, List<ChatMessage>>> = _messagesByChannel.asStateFlow()

    private val _lastSyncAtMillis = MutableStateFlow(0L)
    val lastSyncAtMillis: StateFlow<Long> = _lastSyncAtMillis.asStateFlow()

    @Volatile
    private var jsEvaluator: ((script: String, callback: (String?) -> Unit) -> Unit)? = evaluateJs

    fun attachEvaluator(evaluator: ((script: String, callback: (String?) -> Unit) -> Unit)?) {
        jsEvaluator = evaluator
    }

    override suspend fun loadChannels(): List<Channel> {
        val eval = jsEvaluator ?: run {
            _loadState.value = MatrixLoadState.Error("IServ-WebView ist noch nicht bereit.")
            return _channels.value
        }
        _loadState.value = MatrixLoadState.Loading
        val raw = runAsyncJs(eval, buildLoadChannelsScript(), timeoutMs = 15_000L)
            ?: run {
                _loadState.value = MatrixLoadState.Error("Zeitüberschreitung beim Laden der Kanäle.", isOffline = true)
                return _channels.value
            }
        val (state, list) = MatrixJsonParser.parseChannelsResponse(raw)
        _loadState.value = state
        if (state is MatrixLoadState.Ready) {
            _channels.value = list
            _lastSyncAtMillis.value = System.currentTimeMillis()
        }
        return if (state is MatrixLoadState.Ready) list else _channels.value
    }

    override suspend fun loadMessages(channelId: String): List<ChatMessage> {
        val eval = jsEvaluator ?: run {
            _loadState.value = MatrixLoadState.Error("IServ-WebView ist noch nicht bereit.")
            return _messagesByChannel.value[channelId].orEmpty()
        }
        val raw = runAsyncJs(eval, buildLoadMessagesScript(channelId, limit = 40), timeoutMs = 15_000L)
            ?: run {
                _loadState.value = MatrixLoadState.Error("Zeitüberschreitung beim Laden der Nachrichten.", isOffline = true)
                return _messagesByChannel.value[channelId].orEmpty()
            }
        val (state, list) = MatrixJsonParser.parseMessagesResponse(raw, channelId)
        _loadState.value = state
        if (state is MatrixLoadState.Ready) {
            _messagesByChannel.value = _messagesByChannel.value + (channelId to list)
        }
        return if (state is MatrixLoadState.Ready) list else _messagesByChannel.value[channelId].orEmpty()
    }

    // Strictly read-only: no writes, no read receipts, no side effects.
    override suspend fun send(request: SendRequest): SendResult =
        SendResult.NotSupported("Im echten Modus sind Kanäle schreibgeschützt. Bitte in IServ senden.")

    override suspend fun setMuted(channelId: String, muted: Boolean) = Unit

    override suspend fun setPinned(channelId: String, pinned: Boolean) = Unit

    override suspend fun toggleReaction(channelId: String, messageId: String, emoji: String) = Unit

    override suspend fun setMessagePinned(channelId: String, messageId: String, pinned: Boolean) = Unit

    override suspend fun markRead(channelId: String) = Unit

    private suspend fun runAsyncJs(
        eval: (script: String, callback: (String?) -> Unit) -> Unit,
        asyncBody: String,
        timeoutMs: Long
    ): String? = withContext(Dispatchers.Main) {
        val slotKey = "__surfskinMx_" + java.util.UUID.randomUUID().toString().replace("-", "")
        val kickoff = """
            (function(){
              window.$slotKey = { done: false, value: null };
              (async function(){
                try {
                  var res = await ($asyncBody)();
                  window.$slotKey = { done: true, value: JSON.stringify(res) };
                } catch (e) {
                  var msg = String(e && e.message ? e.message : e);
                  var offline = /Failed to fetch|NetworkError|Load failed/i.test(msg);
                  window.$slotKey = { done: true, value: JSON.stringify({ status: offline ? 'offline' : 'error', message: offline ? 'Keine Verbindung zu IServ.' : 'Fehler beim Laden.' }) };
                }
              })();
              return 'started';
            })();
        """.trimIndent()
        eval(kickoff) { }

        val result = withTimeoutOrNull(timeoutMs) {
            var poll: String? = null
            while (poll == null) {
                kotlinx.coroutines.delay(180L)
                val check = suspendCancellableCoroutine<String?> { cont ->
                    eval(
                        "(function(){var s=window.$slotKey;if(s&&s.done){var v=s.value;delete window.$slotKey;return v;}return null;})()"
                    ) { r -> if (cont.isActive) cont.resume(r) }
                }
                val unwrapped = MatrixJsonParser.unwrapEvalString(check)
                if (unwrapped != null && unwrapped != "null") {
                    poll = unwrapped
                }
            }
            poll
        }
        if (result == null) {
            eval("(function(){try{delete window.$slotKey;}catch(e){}})()") { }
        }
        result
    }

    internal fun buildLoadChannelsScript(): String = """
        async function(){
          if (location.pathname.indexOf('/login') === 0 || location.pathname.indexOf('/auth/') === 0) {
            return { status: 'session_expired' };
          }
          var mem = window.__surfskinMatrixMem || {};
          if (!mem.token || !mem.userId || (Date.now() - (mem.ts || 0)) > 15 * 60 * 1000) {
            var ar = await fetch('/iserv/messenger/authenticate', {
              method: 'POST',
              credentials: 'same-origin',
              headers: { 'X-Requested-With': 'XMLHttpRequest' }
            });
            if (ar.status === 401 || ar.status === 403 || ar.redirected) {
              return { status: 'session_expired' };
            }
            if (!ar.ok) {
              return { status: 'error', message: 'Messenger-Anmeldung fehlgeschlagen (HTTP ' + ar.status + ').' };
            }
            var aj = await ar.json();
            if (!aj || !aj.access_token) {
              return { status: 'session_expired' };
            }
            mem = { token: aj.access_token, userId: aj.user_id || '', ts: Date.now() };
            window.__surfskinMatrixMem = mem;
          }
          var filter = JSON.stringify({
            presence: { not_types: ['*'] },
            account_data: { not_types: ['*'] },
            room: {
              timeline: { limit: 1 },
              state: { types: ['m.room.name', 'm.room.topic', 'm.room.encryption', 'm.room.canonical_alias', 'm.room.member'] },
              ephemeral: { not_types: ['*'] }
            }
          });
          var sr = await fetch('/_matrix/client/v3/sync?timeout=0&filter=' + encodeURIComponent(filter), {
            method: 'GET',
            headers: { 'Authorization': 'Bearer ' + mem.token }
          });
          if (sr.status === 401 || sr.status === 403) {
            window.__surfskinMatrixMem = null;
            return { status: 'session_expired' };
          }
          if (!sr.ok) {
            return { status: 'error', message: 'Kanäle konnten nicht geladen werden (HTTP ' + sr.status + ').' };
          }
          var sj = await sr.json();
          var joined = (sj.rooms && sj.rooms.join) ? sj.rooms.join : {};
          var rooms = [];
          var roomIds = Object.keys(joined);
          for (var i = 0; i < roomIds.length; i++) {
            var rid = roomIds[i];
            var rd = joined[rid] || {};
            var st = (rd.state && Array.isArray(rd.state.events)) ? rd.state.events : [];
            var tl = (rd.timeline && Array.isArray(rd.timeline.events)) ? rd.timeline.events : [];
            var name = '';
            var topic = '';
            var encrypted = false;
            var members = [];
            var memberCount = (rd.summary && typeof rd.summary['m.joined_member_count'] === 'number')
              ? rd.summary['m.joined_member_count'] : 0;
            for (var s = 0; s < st.length; s++) {
              var ev = st[s];
              if (!ev || !ev.content) continue;
              if (ev.type === 'm.room.name' && ev.content.name) name = String(ev.content.name);
              else if (ev.type === 'm.room.topic' && ev.content.topic) topic = String(ev.content.topic);
              else if (ev.type === 'm.room.encryption') encrypted = true;
              else if (ev.type === 'm.room.member' && ev.content.membership === 'join') {
                if (ev.state_key !== mem.userId && ev.content.displayname) members.push(String(ev.content.displayname));
              }
            }
            if (!name && rd.summary && Array.isArray(rd.summary['m.heroes']) && rd.summary['m.heroes'].length > 0) {
              name = rd.summary['m.heroes'].slice(0, 2).map(function(h){
                return String(h).replace(/^@/, '').split(':')[0];
              }).join(', ');
            }
            if (!name && members.length > 0) name = members.slice(0, 2).join(', ');
            if (!name) name = 'Kanal';
            if (!memberCount) memberCount = members.length + 1;
            var lastPreview = '';
            var lastTs = 0;
            if (tl.length > 0) {
              var last = tl[tl.length - 1];
              lastTs = last.origin_server_ts || 0;
              if (last.type === 'm.room.encrypted') {
                encrypted = true;
                lastPreview = 'Verschlüsselte Nachricht';
              } else if (last.type === 'm.room.message' && last.content) {
                lastPreview = String(last.content.body || '').slice(0, 140);
              }
            }
            var unread = (rd.unread_notifications && typeof rd.unread_notifications.notification_count === 'number')
              ? rd.unread_notifications.notification_count : 0;
            var mentions = (rd.unread_notifications && typeof rd.unread_notifications.highlight_count === 'number')
              ? rd.unread_notifications.highlight_count : 0;
            rooms.push({
              id: rid,
              name: name,
              topic: topic,
              memberCount: memberCount,
              isEncrypted: encrypted,
              isDirect: memberCount === 2,
              lastMessagePreview: lastPreview,
              lastActivityMillis: lastTs,
              unreadCount: unread,
              mentionCount: mentions
            });
          }
          return { status: 'ok', rooms: rooms };
        }
    """.trimIndent()

    internal fun buildLoadMessagesScript(channelId: String, limit: Int): String {
        val roomLit = MatrixJsonParser.buildJsStringLiteral(channelId)
        val safeLimit = limit.coerceIn(1, 100)
        return """
            async function(){
              var mem = window.__surfskinMatrixMem || null;
              if (!mem || !mem.token) {
                var ar = await fetch('/iserv/messenger/authenticate', {
                  method: 'POST',
                  credentials: 'same-origin',
                  headers: { 'X-Requested-With': 'XMLHttpRequest' }
                });
                if (!ar.ok) return { status: 'session_expired' };
                var aj = await ar.json();
                if (!aj || !aj.access_token) return { status: 'session_expired' };
                mem = { token: aj.access_token, userId: aj.user_id || '', ts: Date.now() };
                window.__surfskinMatrixMem = mem;
              }
              var rid = $roomLit;
              var hdr = { 'Authorization': 'Bearer ' + mem.token };
              var nameMap = {};
              try {
                var mbr = await fetch('/_matrix/client/v3/rooms/' + encodeURIComponent(rid) + '/joined_members', { headers: hdr });
                if (mbr.ok) {
                  var mbj = await mbr.json();
                  var joined = mbj.joined || {};
                  Object.keys(joined).forEach(function(k){
                    if (joined[k] && joined[k].display_name) nameMap[k] = String(joined[k].display_name);
                  });
                }
              } catch (e) {}
              var mr = await fetch('/_matrix/client/v3/rooms/' + encodeURIComponent(rid) + '/messages?dir=b&limit=$safeLimit', {
                method: 'GET',
                headers: hdr
              });
              if (mr.status === 401 || mr.status === 403) {
                window.__surfskinMatrixMem = null;
                return { status: 'session_expired' };
              }
              if (!mr.ok) {
                return { status: 'error', message: 'Nachrichten konnten nicht geladen werden (HTTP ' + mr.status + ').' };
              }
              var mj = await mr.json();
              var chunk = Array.isArray(mj.chunk) ? mj.chunk : [];
              var msgs = [];
              for (var i = 0; i < chunk.length; i++) {
                var ev = chunk[i];
                if (!ev) continue;
                if (ev.type === 'm.room.encrypted') {
                  msgs.push({
                    id: String(ev.event_id || ('enc_' + i)),
                    sender: String(ev.sender || ''),
                    senderName: nameMap[ev.sender] || '',
                    body: '',
                    timestampMillis: ev.origin_server_ts || 0,
                    isEncrypted: true,
                    isSystem: false
                  });
                } else if (ev.type === 'm.room.message' && ev.content) {
                  var mt = String(ev.content.msgtype || '');
                  var body = String(ev.content.body || '');
                  var att = (mt === 'm.file' || mt === 'm.image' || mt === 'm.video' || mt === 'm.audio') ? body : '';
                  msgs.push({
                    id: String(ev.event_id || ('msg_' + i)),
                    sender: String(ev.sender || ''),
                    senderName: nameMap[ev.sender] || '',
                    body: body,
                    attachmentName: att,
                    timestampMillis: ev.origin_server_ts || 0,
                    isEncrypted: false,
                    isSystem: mt === 'm.notice'
                  });
                }
              }
              return { status: 'ok', userId: mem.userId || '', messages: msgs };
            }
        """.trimIndent()
    }
}
