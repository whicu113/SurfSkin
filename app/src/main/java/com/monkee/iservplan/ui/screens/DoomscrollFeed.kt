package com.monkee.iservplan.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.ui.components.AppStateCard
import com.monkee.iservplan.ui.theme.AppAnim
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSizes
import com.monkee.iservplan.ui.theme.AppSpacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// ─────────────────────────────────────────────────────────────
//  Doomscroll-Feed: endloser Strom aus zufälligen Wikipedia-Artikeln
//  und Reddit-Memes (r/wholesomememes, r/memes, nur Bilder, kein NSFW/Spoiler).
//  Wikipedia nutzt die MediaWiki Action-API als einzelne Batch-Anfrage (15 Artikel
//  pro Request statt paralleler REST-Calls -> kein HTTP-429-Rate-Limit).
// ─────────────────────────────────────────────────────────────

// Zusätzlicher Titel-Filter (r/memes ist lockerer moderiert als r/wholesomememes).
private val BLOCKED_WORDS = listOf(
    "nsfw", "porn", "sex", "nude", "naked", "fuck", "shit", "bitch", "dick", "cock",
    "pussy", "cum", "rape", "nazi", "hitler", "suicide", "kys", "slut", "whore",
    "nigg", "fag", "retard"
)

internal enum class FeedSource(val label: String, val openLabel: String) {
    WIKIPEDIA("Wikipedia", "Artikel öffnen"),
    REDDIT("Reddit", "Auf Reddit öffnen")
}

internal data class FeedItem(
    val id: Long,
    val title: String,
    val extract: String,
    val url: String,
    val thumbUrl: String?,
    val source: FeedSource = FeedSource.WIKIPEDIA,
    val subreddit: String? = null
)

private const val WIKI_BATCH_URL =
    "https://de.wikipedia.org/w/api.php?action=query&format=json" +
        "&generator=random&grnnamespace=0&grnlimit=15" +
        "&prop=extracts|pageimages|info|pageprops" +
        "&exintro=1&explaintext=1&exchars=460" +
        "&piprop=thumbnail&pithumbsize=480" +
        "&inprop=url&ppprop=disambiguation"

private const val USER_AGENT = "IservPlanAndroid/1.0 (https://github.com/whicu113/IservSkin)"
private const val REDDIT_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
private const val MEMES_PER_BATCH = 5

private fun ensureHttpsUrl(raw: String?): String? {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return when {
        trimmed.startsWith("https://") -> trimmed
        trimmed.startsWith("http://") -> "https://" + trimmed.removePrefix("http://")
        trimmed.startsWith("//") -> "https:$trimmed"
        else -> null
    }
}

private data class BatchFetchResult(
    val items: List<FeedItem>,
    val errorHint: String? = null
)

private suspend fun fetchArticleBatch(): BatchFetchResult = withContext(Dispatchers.IO) {
    var conn: HttpURLConnection? = null
    try {
        conn = (URL(WIKI_BATCH_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        val code = conn.responseCode
        if (code == 429) {
            return@withContext BatchFetchResult(emptyList(), "Wikipedia-Limit kurz erreicht – tippe auf Erneut versuchen.")
        }
        if (code != HttpURLConnection.HTTP_OK) {
            return@withContext BatchFetchResult(emptyList(), "Server-Antwort HTTP $code")
        }

        val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val pages = root.optJSONObject("query")?.optJSONObject("pages")
            ?: return@withContext BatchFetchResult(emptyList())

        val parsed = ArrayList<FeedItem>(15)
        val keys = pages.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val page = pages.optJSONObject(key) ?: continue
            val pageProps = page.optJSONObject("pageprops")
            if (pageProps != null && pageProps.has("disambiguation")) continue

            val pageId = page.optLong("pageid", -1L)
            if (pageId <= 0L) continue

            val title = page.optString("title").trim()
            val extract = page.optString("extract").trim()
            if (title.isEmpty() || extract.length < 70) continue

            val pageUrl = ensureHttpsUrl(page.optString("fullurl")) ?: continue
            val thumb = ensureHttpsUrl(page.optJSONObject("thumbnail")?.optString("source"))

            parsed.add(
                FeedItem(
                    id = pageId,
                    title = title,
                    extract = extract,
                    url = pageUrl,
                    thumbUrl = thumb
                )
            )
        }
        BatchFetchResult(parsed.shuffled())
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        BatchFetchResult(emptyList(), "Verbindung fehlgeschlagen. Prüfe deine Internetverbindung.")
    } finally {
        conn?.disconnect()
    }
}

private class MemePage(val items: List<FeedItem>, val after: String?)

private class MemeSource(val subreddit: String) {
    val queue = ArrayDeque<FeedItem>()
    var after: String? = null
    var exhausted = false

    fun reset() {
        queue.clear()
        after = null
        exhausted = false
    }
}

private fun isStaticImageUrl(url: String): Boolean {
    val lower = url.substringBefore('?').lowercase()
    return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
}

private fun isAllowedTitle(title: String, wordFilterEnabled: Boolean): Boolean {
    if (title.isEmpty()) return false
    if (!wordFilterEnabled) return true
    val lowerTitle = title.lowercase()
    return BLOCKED_WORDS.none { lowerTitle.contains(it) }
}

private fun parseMeme(post: JSONObject, subreddit: String, wordFilterEnabled: Boolean): FeedItem? {
    if (post.optBoolean("over_18") || post.optBoolean("spoiler") ||
        post.optBoolean("stickied") || post.optBoolean("quarantine")
    ) return null

    val url = ensureHttpsUrl(post.optString("url")) ?: return null
    if (!isStaticImageUrl(url)) return null

    val id = post.optString("id").toLongOrNull(36) ?: return null
    val title = post.optString("title").trim()
    if (!isAllowedTitle(title, wordFilterEnabled)) return null

    val permalink = ensureHttpsUrl("https://www.reddit.com" + post.optString("permalink")) ?: return null

    var imageUrl = url
    val resolutions = post.optJSONObject("preview")
        ?.optJSONArray("images")?.optJSONObject(0)
        ?.optJSONArray("resolutions")
    if (resolutions != null) {
        for (i in 0 until resolutions.length()) {
            val r = resolutions.optJSONObject(i) ?: continue
            if (r.optInt("width") <= 1080) {
                ensureHttpsUrl(r.optString("url"))?.let { imageUrl = it }
            }
        }
    }

    return FeedItem(
        id = -id,
        title = title,
        extract = "",
        url = permalink,
        thumbUrl = imageUrl,
        source = FeedSource.REDDIT,
        subreddit = subreddit
    )
}

private fun parseMemeApiItem(post: JSONObject, fallbackSubreddit: String, wordFilterEnabled: Boolean): FeedItem? {
    if (post.optBoolean("nsfw") || post.optBoolean("spoiler")) return null

    val url = ensureHttpsUrl(post.optString("url")) ?: return null
    if (!isStaticImageUrl(url)) return null

    val postLink = ensureHttpsUrl(post.optString("postLink")) ?: return null
    val rawId = postLink.substringAfterLast('/').substringBefore('?')
    val id = rawId.toLongOrNull(36) ?: return null

    val title = post.optString("title").trim()
    if (!isAllowedTitle(title, wordFilterEnabled)) return null

    var imageUrl = url
    val previews = post.optJSONArray("preview")
    if (previews != null && previews.length() > 0) {
        ensureHttpsUrl(previews.optString(previews.length() - 1))?.let { imageUrl = it }
    }

    val sub = post.optString("subreddit").ifBlank { fallbackSubreddit }
    return FeedItem(
        id = -id,
        title = title,
        extract = "",
        url = postLink,
        thumbUrl = imageUrl,
        source = FeedSource.REDDIT,
        subreddit = sub
    )
}

private suspend fun fetchMemeApiFallback(
    subreddit: String,
    wordFilterEnabled: Boolean
): MemePage? = withContext(Dispatchers.IO) {
    var conn: HttpURLConnection? = null
    try {
        val endpoint = "https://meme-api.com/gimme/$subreddit/15"
        conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        val code = conn.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            Log.w("DoomscrollFeed", "meme-api r/$subreddit HTTP $code")
            return@withContext null
        }
        val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val memes = root.optJSONArray("memes") ?: return@withContext null
        val items = ArrayList<FeedItem>(memes.length())
        for (i in 0 until memes.length()) {
            val post = memes.optJSONObject(i) ?: continue
            parseMemeApiItem(post, subreddit, wordFilterEnabled)?.let { items.add(it) }
        }
        Log.d("DoomscrollFeed", "meme-api r/$subreddit loaded ${items.size} memes")
        // meme-api returns random/hot samples without cursor, so keep after = null without exhausting
        MemePage(items, "meme-api")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("DoomscrollFeed", "meme-api r/$subreddit failed: ${e.message}")
        null
    } finally {
        conn?.disconnect()
    }
}

private suspend fun fetchMemePage(
    subreddit: String,
    after: String?,
    wordFilterEnabled: Boolean
): MemePage? = withContext(Dispatchers.IO) {
    if (after == "meme-api") return@withContext fetchMemeApiFallback(subreddit, wordFilterEnabled)
    var conn: HttpURLConnection? = null
    try {
        val afterParam = if (after != null) "&after=$after" else ""
        val endpoint = "https://old.reddit.com/r/$subreddit/hot.json?limit=30&raw_json=1$afterParam"
        conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", REDDIT_USER_AGENT)
        }
        val code = conn.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            Log.w("DoomscrollFeed", "Reddit r/$subreddit HTTP $code, trying fallback")
            return@withContext fetchMemeApiFallback(subreddit, wordFilterEnabled)
        }

        val data = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            .getJSONObject("data")
        val children = data.getJSONArray("children")
        val items = ArrayList<FeedItem>(children.length())
        for (i in 0 until children.length()) {
            val post = children.getJSONObject(i).optJSONObject("data") ?: continue
            parseMeme(post, subreddit, wordFilterEnabled)?.let { items.add(it) }
        }
        Log.d("DoomscrollFeed", "Reddit r/$subreddit loaded ${items.size} memes from ${children.length()} posts")
        val nextAfter = if (data.isNull("after")) null else data.optString("after").takeIf { it.isNotBlank() }
        MemePage(items, nextAfter)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("DoomscrollFeed", "Reddit r/$subreddit failed: ${e.message}, trying fallback")
        fetchMemeApiFallback(subreddit, wordFilterEnabled)
    } finally {
        conn?.disconnect()
    }
}

private fun interleave(wiki: List<FeedItem>, memes: List<FeedItem>): List<FeedItem> {
    val out = ArrayList<FeedItem>(wiki.size + memes.size)
    val m = memes.iterator()
    wiki.forEachIndexed { i, w ->
        out.add(w)
        if (i % 2 == 1 && m.hasNext()) out.add(m.next())
    }
    while (m.hasNext()) out.add(m.next())
    return out
}

internal class DoomscrollFeedState(
    initialRedditMemesEnabled: Boolean = false,
    initialSubreddits: List<String> = emptyList(),
    initialWordFilterEnabled: Boolean = true
) {
    val items = mutableStateListOf<FeedItem>()
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    private val seen = HashSet<Long>()
    private var redditMemesEnabled = initialRedditMemesEnabled
    private var configuredSubreddits = initialSubreddits
    private var wordFilterEnabled = initialWordFilterEnabled
    private var memeSources: List<MemeSource> =
        if (initialRedditMemesEnabled) initialSubreddits.map { MemeSource(it) } else emptyList()
    private var fetchJob: Job? = null

    fun updateFeedConfig(
        scope: CoroutineScope,
        enableRedditMemes: Boolean,
        subreddits: List<String>,
        enableWordFilter: Boolean = true
    ) {
        if (enableRedditMemes == redditMemesEnabled &&
            subreddits == configuredSubreddits &&
            enableWordFilter == wordFilterEnabled
        ) return
        redditMemesEnabled = enableRedditMemes
        configuredSubreddits = subreddits
        wordFilterEnabled = enableWordFilter
        memeSources = if (enableRedditMemes) subreddits.map { MemeSource(it) } else emptyList()
        if (items.isNotEmpty() || failed) {
            refresh(scope)
        }
    }

    private fun drainMemes(): List<FeedItem> {
        if (!redditMemesEnabled || memeSources.isEmpty()) return emptyList()
        val memes = ArrayList<FeedItem>(MEMES_PER_BATCH)
        while (memes.size < MEMES_PER_BATCH && memeSources.any { it.queue.isNotEmpty() }) {
            for (src in memeSources) {
                if (memes.size >= MEMES_PER_BATCH) break
                src.queue.removeFirstOrNull()?.let { memes.add(it) }
            }
        }
        return memes
    }

    fun requestMore(scope: CoroutineScope) {
        if (loading || failed) return
        loading = true
        errorMessage = null
        fetchJob = scope.launch {
            try {
                val activeSources = if (redditMemesEnabled) memeSources else emptyList()
                val toFetch = activeSources.filter { it.queue.size < MEMES_PER_BATCH && !it.exhausted }
                val (wikiResult, memePages) = coroutineScope {
                    val w = async { fetchArticleBatch() }
                    val m = toFetch.map { src ->
                        async { src to fetchMemePage(src.subreddit, src.after, wordFilterEnabled) }
                    }
                    w.await() to m.awaitAll()
                }
                for ((src, page) in memePages) {
                    if (page == null) continue
                    src.queue.addAll(page.items)
                    src.after = page.after
                    if (page.after == null) src.exhausted = true
                }

                var result = wikiResult
                val memes = drainMemes()
                var fresh = interleave(result.items, memes).filter { seen.add(it.id) }
                // One quiet retry after short pause if empty (e.g. brief 429/timeout)
                if (fresh.isEmpty()) {
                    delay(900L)
                    result = fetchArticleBatch()
                    fresh = result.items.filter { seen.add(it.id) }
                }
                if (fresh.isEmpty()) {
                    failed = true
                    errorMessage = result.errorHint ?: "Weitere Inhalte konnten gerade nicht geladen werden."
                } else {
                    items.addAll(fresh)
                }
            } finally {
                loading = false
            }
        }
    }

    fun retry(scope: CoroutineScope) {
        failed = false
        errorMessage = null
        requestMore(scope)
    }

    fun refresh(scope: CoroutineScope) {
        fetchJob?.cancel()
        loading = false
        failed = false
        errorMessage = null
        items.clear()
        seen.clear()
        memeSources.forEach { it.reset() }
        requestMore(scope)
    }
}

private val imageCache = object : LruCache<String, Bitmap>(
    (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt().coerceAtLeast(4 * 1024)
) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
}

private fun downloadBitmap(url: String): Bitmap? {
    imageCache.get(url)?.let { if (!it.isRecycled) return it }
    var conn: HttpURLConnection? = null
    return try {
        conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
        }
        if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        conn.inputStream.use { BitmapFactory.decodeStream(it, null, opts) }
            ?.also { imageCache.put(url, it) }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        imageCache.evictAll()
        null
    } finally {
        conn?.disconnect()
    }
}

@Suppress("ProduceStateDoesNotAssignValue") // false positive: value is assigned below
@Composable
private fun FeedImage(url: String, fullImage: Boolean = false) {
    val bitmap by produceState<Bitmap?>(initialValue = imageCache.get(url), key1 = url) {
        val cached = value
        value = if (cached == null || cached.isRecycled) {
            withContext(Dispatchers.IO) { downloadBitmap(url) }
        } else {
            cached
        }
    }
    val validBitmap = bitmap?.takeIf { !it.isRecycled }
    // Memes enthalten Text -> nie zuschneiden, volle Breite nach Seitenverhältnis;
    // bis zum Laden (und bei Wikipedia-Thumbnails) feste 180.dp-Höhe gegen Sprünge.
    val containerModifier = if (fullImage && validBitmap != null) {
        Modifier.fillMaxWidth()
    } else {
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
    }
    Box(modifier = containerModifier) {
        Crossfade(
            targetState = validBitmap,
            animationSpec = tween(AppAnim.fastMs),
            label = "feedImg"
        ) { bmp ->
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = if (fullImage) ContentScale.FillWidth else ContentScale.Crop,
                    modifier = if (fullImage) Modifier.fillMaxWidth() else Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
internal fun DoomscrollFeed(
    modifier: Modifier = Modifier,
    state: DoomscrollFeedState = remember { DoomscrollFeedState() },
    listState: LazyListState = rememberLazyListState()
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total == 0) true
            else {
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= total - 6
            }
        }
    }

    LaunchedEffect(nearEnd, state.items.size, state.failed) {
        if (nearEnd) state.requestMore(scope)
    }

    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        if (state.items.isEmpty() && state.failed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(AppSpacing.xl),
                contentAlignment = Alignment.Center
            ) {
                AppStateCard(
                    icon = Icons.Rounded.WifiOff,
                    title = "Feed konnte nicht geladen werden",
                    subtitle = state.errorMessage ?: "Prüfe deine Internetverbindung oder tippe auf „Erneut versuchen“.",
                    actionLabel = "Erneut versuchen",
                    onAction = { state.retry(scope) },
                    isError = true,
                    modifier = Modifier.widthIn(max = AppSizes.maxContentWidth)
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = AppSizes.maxContentWidth),
                contentPadding = PaddingValues(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                items(state.items, key = { it.id }) { item ->
                    FeedCard(
                        item = item,
                        onOpen = {
                            try {
                                uriHandler.openUri(item.url)
                            } catch (_: Exception) {
                            }
                        }
                    )
                }
                item(key = "footer") {
                    FeedFooter(
                        isInitial = state.items.isEmpty(),
                        failed = state.failed,
                        errorMessage = state.errorMessage,
                        onRetry = { state.retry(scope) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedCard(item: FeedItem, onOpen: () -> Unit) {
    var expanded by remember(item.id) { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(AppRadius.lg),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.lg))
            .clickable { expanded = !expanded }
    ) {
        item.thumbUrl?.let { FeedImage(it, fullImage = item.source == FeedSource.REDDIT) }

        Column(modifier = Modifier.padding(AppSpacing.lg)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (item.extract.isNotBlank()) {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                Text(
                    text = item.extract,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 5,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.subreddit?.let { "r/$it" } ?: item.source.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpen) {
                    Text(item.source.openLabel)
                    Spacer(modifier = Modifier.width(AppSpacing.xxs))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.height(AppSizes.iconSmall)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedFooter(
    isInitial: Boolean,
    failed: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.xl),
        contentAlignment = Alignment.Center
    ) {
        if (failed) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = AppSpacing.lg)
            ) {
                Text(
                    text = errorMessage ?: "Weitere Artikel konnten nicht geladen werden.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
                Button(onClick = onRetry) { Text("Erneut versuchen") }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                CircularProgressIndicator()
                if (isInitial) {
                    Text(
                        text = "Zufällige Artikel werden geladen…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
