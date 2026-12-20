package com.monkee.iservplan.data.communication

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.coroutines.resume

/**
 * State of real IServ Mail API v2 loading inside the existing authenticated WebView.
 */
sealed interface MailLoadState {
    data object Idle : MailLoadState
    data object Loading : MailLoadState
    data object Ready : MailLoadState
    data object SessionExpired : MailLoadState
    data class Error(val message: String, val isOffline: Boolean = false) : MailLoadState
}

/**
 * Summary of an IServ mail folder returned by `/iserv/mail/api/v2/account/<account>/mailbox`.
 */
data class IservMailboxInfo(
    val mailboxId: String,
    val folder: MailFolder,
    val name: String,
    val unreadCount: Int,
    val totalCount: Int
)

/**
 * Pure-Kotlin parser for observed IServ Mail API v2 JSON responses.
 * Never logs or persists tokens, cookies, addresses, or message bodies.
 */
object IservMailJsonParser {

    fun parseMailboxesResponse(rawJson: String): Pair<MailLoadState, List<IservMailboxInfo>> {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull()
            ?: return MailLoadState.Error("Ordnerantwort konnte nicht gelesen werden.") to emptyList()
        when (obj.optString("status")) {
            "session_expired" -> return MailLoadState.SessionExpired to emptyList()
            "offline" -> return MailLoadState.Error("Keine Verbindung zu IServ.", isOffline = true) to emptyList()
            "ok" -> Unit
            else -> return MailLoadState.Error(obj.optString("message").ifBlank { "Ordner konnten nicht geladen werden." }) to emptyList()
        }
        val mbRoot = obj.optJSONObject("mailboxes") ?: return MailLoadState.Ready to emptyList()
        val mapping = listOf(
            "inbox" to (MailFolder.INBOX to "Posteingang"),
            "sent" to (MailFolder.SENT to "Gesendet"),
            "drafts" to (MailFolder.DRAFTS to "Entwürfe"),
            "archive" to (MailFolder.ARCHIVE to "Archiv"),
            "trash" to (MailFolder.TRASH to "Papierkorb")
        )
        val result = mutableListOf<IservMailboxInfo>()
        for ((key, pair) in mapping) {
            val node = mbRoot.optJSONObject(key) ?: continue
            val id = node.optString("mailboxId").trim()
            if (id.isEmpty()) continue
            result.add(
                IservMailboxInfo(
                    mailboxId = id,
                    folder = pair.first,
                    name = node.optString("name").ifBlank { pair.second },
                    unreadCount = node.optInt("unreadCount", 0).coerceAtLeast(0),
                    totalCount = node.optInt("totalCount", 0).coerceAtLeast(0)
                )
            )
        }
        return MailLoadState.Ready to result
    }

    fun parseListResponse(
        rawJson: String,
        folder: MailFolder = MailFolder.INBOX
    ): Triple<MailLoadState, List<MailMessage>, Int> {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull()
            ?: return Triple(MailLoadState.Error("Mailliste konnte nicht gelesen werden."), emptyList(), 0)
        when (obj.optString("status")) {
            "session_expired" -> return Triple(MailLoadState.SessionExpired, emptyList(), 0)
            "offline" -> return Triple(MailLoadState.Error("Keine Verbindung zu IServ.", isOffline = true), emptyList(), 0)
            "ok" -> Unit
            else -> return Triple(
                MailLoadState.Error(obj.optString("message").ifBlank { "Mails konnten nicht geladen werden." }),
                emptyList(),
                0
            )
        }
        val items = obj.optJSONArray("items") ?: JSONArray()
        val total = obj.optInt("total", items.length()).coerceAtLeast(0)
        val parsed = ArrayList<MailMessage>(items.length())
        for (i in 0 until items.length()) {
            val it = items.optJSONObject(i) ?: continue
            val idObj = it.optJSONObject("id")
            val mailboxId = idObj?.optString("mailboxId")?.trim().orEmpty().ifBlank { "SU5CT1g" }
            val uid = idObj?.optLong("uid", -1L) ?: -1L
            if (uid < 0L) continue
            val stableId = "$mailboxId::$uid"

            val fromArr = it.optJSONArray("from")
            val firstFrom = fromArr?.optJSONObject(0)
            val senderEmail = firstFrom?.optString("bare_address").orEmpty().trim()
            val senderName = firstFrom?.optString("personal").orEmpty().trim()
                .ifBlank { senderEmail.substringBefore("@").ifBlank { "Unbekannt" } }

            val toNames = parseAddressNames(it.optJSONArray("to"))
            val subject = it.optString("subject").trim()
            val dateMillis = parseIsoDateMillis(it.optString("date"))
            val attachmentCount = it.optInt("attachmentCount", 0).coerceAtLeast(0)
            val read = it.optBoolean("read", false)
            val flagged = it.optBoolean("flagged", false)

            parsed.add(
                MailMessage(
                    id = stableId,
                    threadId = it.optString("messageId").ifBlank { stableId },
                    senderName = senderName,
                    senderEmail = senderEmail,
                    recipientNames = toNames,
                    subject = subject,
                    body = "",
                    timestampMillis = dateMillis,
                    isRead = read,
                    isStarred = flagged,
                    isImportant = false,
                    isFromTeacher = false,
                    attachments = emptyList(),
                    folder = folder,
                    bodyLoaded = false,
                    mailboxId = mailboxId,
                    attachmentCountHint = attachmentCount
                )
            )
        }
        return Triple(MailLoadState.Ready, parsed, total)
    }

    fun parseDetailResponse(rawJson: String, existing: MailMessage? = null): Pair<MailLoadState, MailMessage?> {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull()
            ?: return MailLoadState.Error("Mailinhalt konnte nicht gelesen werden.") to null
        when (obj.optString("status")) {
            "session_expired" -> return MailLoadState.SessionExpired to null
            "offline" -> return MailLoadState.Error("Keine Verbindung zu IServ.", isOffline = true) to null
            "ok" -> Unit
            else -> return MailLoadState.Error(obj.optString("message").ifBlank { "Mail konnte nicht geöffnet werden." }) to null
        }
        val env = obj.optJSONObject("envelope")
        val content = obj.optJSONObject("content")
        val plainArr = content?.optJSONArray("plain")
        val richArr = content?.optJSONArray("rich")

        val plainText = buildString {
            if (plainArr != null) {
                for (i in 0 until plainArr.length()) {
                    val part = plainArr.optJSONObject(i)?.optString("content").orEmpty()
                    if (part.isNotBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append(part.trim())
                    }
                }
            }
        }
        val body = if (plainText.isNotBlank()) {
            plainText
        } else {
            val html = buildString {
                if (richArr != null) {
                    for (i in 0 until richArr.length()) {
                        val part = richArr.optJSONObject(i)?.optString("content").orEmpty()
                        if (part.isNotBlank()) {
                            if (isNotEmpty()) append("\n\n")
                            append(part)
                        }
                    }
                }
            }
            stripHtmlSafely(html)
        }

        val attArr = obj.optJSONArray("attachments")
        val attachments = mutableListOf<MailAttachment>()
        if (attArr != null) {
            for (i in 0 until attArr.length()) {
                val data = attArr.optJSONObject(i)?.optJSONObject("data") ?: continue
                val filename = data.optString("filename").trim().ifBlank { "Anhang ${i + 1}" }
                attachments.add(
                    MailAttachment(
                        id = data.optString("partId").ifBlank { "att_$i" },
                        name = filename,
                        mimeType = data.optString("mimetype").ifBlank { "application/octet-stream" },
                        sizeBytes = data.optLong("size", 0L).coerceAtLeast(0L)
                    )
                )
            }
        }

        val base = existing ?: run {
            val idObj = env?.optJSONObject("id")
            val mbox = idObj?.optString("mailboxId").orEmpty().ifBlank { "SU5CT1g" }
            val uid = idObj?.optLong("uid", -1L) ?: -1L
            val firstFrom = env?.optJSONArray("from")?.optJSONObject(0)
            MailMessage(
                id = "$mbox::$uid",
                threadId = env?.optString("messageId").orEmpty().ifBlank { "$mbox::$uid" },
                senderName = firstFrom?.optString("personal").orEmpty().ifBlank {
                    firstFrom?.optString("bare_address").orEmpty().substringBefore("@").ifBlank { "Unbekannt" }
                },
                senderEmail = firstFrom?.optString("bare_address").orEmpty(),
                recipientNames = parseAddressNames(env?.optJSONArray("to")),
                ccNames = parseAddressNames(env?.optJSONArray("cc")),
                subject = env?.optString("subject").orEmpty().trim(),
                body = "",
                timestampMillis = parseIsoDateMillis(env?.optString("date").orEmpty()),
                isRead = env?.optBoolean("read", true) ?: true,
                isStarred = env?.optBoolean("flagged", false) ?: false,
                mailboxId = mbox,
                attachmentCountHint = attachments.size
            )
        }

        val updated = base.copy(
            body = body.ifBlank { "(Kein Textinhalt)" },
            attachments = attachments,
            attachmentCountHint = attachments.size.coerceAtLeast(base.attachmentCountHint),
            bodyLoaded = true,
            ccNames = if (env != null) parseAddressNames(env.optJSONArray("cc")) else base.ccNames
        )
        return MailLoadState.Ready to updated
    }

    /**
     * Converts HTML mail bodies to safe plain text without executing scripts or loading remote resources.
     */
    fun stripHtmlSafely(html: String): String {
        if (html.isBlank()) return ""
        return html
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), "")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), "")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|li|tr|h[1-6])>"), "\n")
            .replace(Regex("(?s)<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    private fun parseAddressNames(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("personal").trim().ifBlank { o.optString("bare_address").trim() }
            if (name.isNotEmpty()) out.add(name)
        }
        return out
    }

    internal fun parseIsoDateMillis(raw: String): Long {
        val s = raw.trim()
        if (s.isEmpty()) return 0L
        return runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
            .recoverCatching { Instant.parse(s).toEpochMilli() }
            .recoverCatching { ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
            .getOrDefault(0L)
    }
}

/**
 * Native Mail repository backed by the observed IServ Mail API v2 endpoints inside the existing
 * authenticated WebView session.
 *
 * Confirmed endpoints (A142 CDP probe, 2026-12-20):
 * - Account discovery: `GET /iserv/mail` -> `<script id="php-data">` -> `accounts.valid`
 * - Folders: `GET /iserv/mail/api/v2/account/<account>/mailbox`
 * - List (paged): `GET /iserv/mail/api/v2/account/<account>/message?mailbox[]=<id>&limit=<n>&offset=<offset>&sort=date&order=desc`
 * - Detail (only on explicit user tap!): `GET /iserv/mail/api/v2/account/<account>/mailbox/<mailboxId>/message/<uid>`
 *
 * Safety:
 * - Never fetches message bodies in bulk or automatically.
 * - Zero write side effects: send, delete, move, flag, and mark-read stay unsupported here.
 */
class IservApiMailRepository(
    private val evaluateJs: ((script: String, callback: (String?) -> Unit) -> Unit)? = null
) : MailRepository {

    override val capabilities: CommunicationCapabilities = CommunicationCapabilities.READ_ONLY_ISERV_NATIVE

    private val _loadState = MutableStateFlow<MailLoadState>(MailLoadState.Idle)
    val loadState: StateFlow<MailLoadState> = _loadState.asStateFlow()

    private val _mailboxes = MutableStateFlow<List<IservMailboxInfo>>(emptyList())
    val mailboxes: StateFlow<List<IservMailboxInfo>> = _mailboxes.asStateFlow()

    private val _messages = MutableStateFlow<List<MailMessage>>(emptyList())
    val messages: StateFlow<List<MailMessage>> = _messages.asStateFlow()

    private val _totalInFolder = MutableStateFlow(0)
    val totalInFolder: StateFlow<Int> = _totalInFolder.asStateFlow()

    private val _activeFolder = MutableStateFlow(MailFolder.INBOX)
    val activeFolder: StateFlow<MailFolder> = _activeFolder.asStateFlow()

    @Volatile
    private var jsEvaluator: ((script: String, callback: (String?) -> Unit) -> Unit)? = evaluateJs

    fun attachEvaluator(evaluator: ((script: String, callback: (String?) -> Unit) -> Unit)?) {
        jsEvaluator = evaluator
    }

    suspend fun loadMailboxes(): List<IservMailboxInfo> {
        val eval = jsEvaluator ?: return _mailboxes.value
        val raw = runAsyncJs(eval, buildLoadMailboxesScript(), timeoutMs = 15_000L) ?: return _mailboxes.value
        val (state, list) = IservMailJsonParser.parseMailboxesResponse(raw)
        if (state is MailLoadState.Ready) {
            _mailboxes.value = list
        } else if (_messages.value.isEmpty()) {
            _loadState.value = state
        }
        return _mailboxes.value
    }

    override suspend fun loadMessages(folder: MailFolder): List<MailMessage> {
        return loadMessagesPage(folder = folder, offset = 0, limit = 30, append = false)
    }

    suspend fun loadMessagesPage(
        folder: MailFolder,
        offset: Int,
        limit: Int = 30,
        append: Boolean = false
    ): List<MailMessage> {
        val eval = jsEvaluator ?: run {
            _loadState.value = MailLoadState.Error("IServ-WebView ist noch nicht bereit.")
            return _messages.value
        }
        _activeFolder.value = folder
        _loadState.value = MailLoadState.Loading
        if (_mailboxes.value.isEmpty()) {
            loadMailboxes()
        }
        val mailboxId = _mailboxes.value.firstOrNull { it.folder == folder }?.mailboxId
            ?: if (folder == MailFolder.INBOX) "SU5CT1g" else {
                _loadState.value = MailLoadState.Ready
                _messages.value = emptyList()
                _totalInFolder.value = 0
                return emptyList()
            }
        val raw = runAsyncJs(eval, buildLoadListScript(mailboxId, offset, limit), timeoutMs = 15_000L)
            ?: run {
                _loadState.value = MailLoadState.Error("Zeitüberschreitung beim Laden der Mails.", isOffline = true)
                return _messages.value
            }
        val (state, list, total) = IservMailJsonParser.parseListResponse(raw, folder)
        _loadState.value = state
        if (state is MailLoadState.Ready) {
            _totalInFolder.value = total
            _messages.value = if (append) {
                (_messages.value + list).distinctBy { it.id }
            } else {
                list
            }
        }
        return _messages.value
    }

    override suspend fun loadMessage(id: String): MailMessage? {
        val eval = jsEvaluator ?: return null
        val existing = _messages.value.firstOrNull { it.id == id }
        val parts = id.split("::")
        if (parts.size != 2) return existing
        val mailboxId = parts[0]
        val uid = parts[1]
        val raw = runAsyncJs(eval, buildLoadDetailScript(mailboxId, uid), timeoutMs = 15_000L)
            ?: return existing
        val (state, updated) = IservMailJsonParser.parseDetailResponse(raw, existing)
        if (state is MailLoadState.Ready && updated != null) {
            _messages.value = _messages.value.map { if (it.id == id) updated else it }
            return updated
        }
        return existing
    }

    override suspend fun send(request: SendRequest): SendResult =
        SendResult.NotSupported("Bitte sende Mails in IServ.")

    override suspend fun saveDraft(draft: MailDraft) = Unit
    override suspend fun loadDrafts(): List<MailDraft> = emptyList()
    override suspend fun deleteDraft(id: String) = Unit
    override suspend fun setRead(id: String, read: Boolean) = Unit
    override suspend fun setStarred(id: String, starred: Boolean) = Unit
    override suspend fun setImportant(id: String, important: Boolean) = Unit
    override suspend fun moveToFolder(id: String, folder: MailFolder) = Unit

    private suspend fun runAsyncJs(
        eval: (script: String, callback: (String?) -> Unit) -> Unit,
        asyncBody: String,
        timeoutMs: Long
    ): String? = withContext(Dispatchers.Main) {
        val slotKey = "__surfskinMail_" + java.util.UUID.randomUUID().toString().replace("-", "")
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
                delay(180L)
                val check = suspendCancellableCoroutine<String?> { cont ->
                    eval(
                        "(function(){var s=window.$slotKey;if(s&&s.done){var v=s.value;delete window.$slotKey;return v;}return null;})()"
                    ) { r -> if (cont.isActive) cont.resume(r) }
                }
                val unwrapped = MatrixJsonParser.unwrapEvalString(check)
                if (unwrapped != null && unwrapped != "null") poll = unwrapped
            }
            poll
        }
        if (result == null) {
            eval("(function(){try{delete window.$slotKey;}catch(e){}})()") { }
        }
        result
    }

    private fun accountDiscoverySnippet(): String = """
        var memAcct = window.__surfskinMailAcct || '';
        if (!memAcct) {
          var r0 = await fetch('/iserv/mail', { credentials: 'same-origin' });
          if (r0.status === 401 || r0.status === 403 || (r0.redirected && r0.url.indexOf('/login') >= 0)) {
            return { status: 'session_expired' };
          }
          var html = await r0.text();
          var doc = new DOMParser().parseFromString(html, 'text/html');
          var el = doc.getElementById('php-data');
          if (!el) return { status: 'session_expired' };
          var pd = JSON.parse(el.textContent || '{}');
          var valid = (pd.accounts && pd.accounts.valid) ? Object.keys(pd.accounts.valid) : [];
          memAcct = valid[0] || '';
          if (!memAcct) return { status: 'session_expired' };
          window.__surfskinMailAcct = memAcct;
        }
    """.trimIndent()

    internal fun buildLoadMailboxesScript(): String = """
        async function(){
          if (location.pathname.indexOf('/login') === 0 || location.pathname.indexOf('/auth/') === 0) {
            return { status: 'session_expired' };
          }
          ${accountDiscoverySnippet()}
          var r = await fetch('/iserv/mail/api/v2/account/' + memAcct + '/mailbox', {
            credentials: 'same-origin',
            headers: { 'Accept': 'application/json' }
          });
          if (r.status === 401 || r.status === 403) {
            window.__surfskinMailAcct = '';
            return { status: 'session_expired' };
          }
          if (!r.ok) return { status: 'error', message: 'Ordner konnten nicht geladen werden (HTTP ' + r.status + ').' };
          var j = await r.json();
          return { status: 'ok', mailboxes: j.mailboxes || {} };
        }
    """.trimIndent()

    internal fun buildLoadListScript(mailboxId: String, offset: Int, limit: Int): String {
        val mboxLit = MatrixJsonParser.buildJsStringLiteral(mailboxId)
        val safeOffset = offset.coerceAtLeast(0)
        val safeLimit = limit.coerceIn(1, 50)
        return """
            async function(){
              if (location.pathname.indexOf('/login') === 0 || location.pathname.indexOf('/auth/') === 0) {
                return { status: 'session_expired' };
              }
              ${accountDiscoverySnippet()}
              var u = '/iserv/mail/api/v2/account/' + memAcct + '/message?mailbox[]=' + encodeURIComponent($mboxLit) + '&limit=$safeLimit&offset=$safeOffset&sort=date&order=desc';
              var r = await fetch(u, {
                credentials: 'same-origin',
                headers: { 'Accept': 'application/json' }
              });
              if (r.status === 401 || r.status === 403) {
                window.__surfskinMailAcct = '';
                return { status: 'session_expired' };
              }
              if (!r.ok) return { status: 'error', message: 'Mails konnten nicht geladen werden (HTTP ' + r.status + ').' };
              var j = await r.json();
              return { status: 'ok', items: j.items || [], total: j.total || 0 };
            }
        """.trimIndent()
    }

    internal fun buildLoadDetailScript(mailboxId: String, uid: String): String {
        val mboxLit = MatrixJsonParser.buildJsStringLiteral(mailboxId)
        val uidLit = MatrixJsonParser.buildJsStringLiteral(uid)
        return """
            async function(){
              if (location.pathname.indexOf('/login') === 0 || location.pathname.indexOf('/auth/') === 0) {
                return { status: 'session_expired' };
              }
              ${accountDiscoverySnippet()}
              var u = '/iserv/mail/api/v2/account/' + memAcct + '/mailbox/' + encodeURIComponent($mboxLit) + '/message/' + encodeURIComponent($uidLit);
              var r = await fetch(u, {
                credentials: 'same-origin',
                headers: { 'Accept': 'application/json' }
              });
              if (r.status === 401 || r.status === 403) {
                window.__surfskinMailAcct = '';
                return { status: 'session_expired' };
              }
              if (!r.ok) return { status: 'error', message: 'Mail konnte nicht geöffnet werden (HTTP ' + r.status + ').' };
              var j = await r.json();
              j.status = 'ok';
              return j;
            }
        """.trimIndent()
    }
}
