package com.monkee.iservplan.alarm

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.monkee.iservplan.data.JsInjector
import com.monkee.iservplan.data.LessonHistoryStore
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.data.PrefsManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Battery-efficient headless background timetable refresh using WorkManager + persisted WebView cookies.
 * Refreshes cached lessons while the app is closed so alarms and break reminders stay up to date.
 */
class BackgroundPlanSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = PrefsManager(applicationContext)
        if (!prefs.alarmEnabled && !prefs.breakNotificationsEnabled && prefs.courses.isEmpty()) {
            return Result.success()
        }

        HeadlessPlanFetcher.fetchLatestPlan(applicationContext, prefs)
        SchoolAlarmScheduler.syncAlarm(applicationContext, prefs)
        SchoolAlarmScheduler.syncBreakReminder(applicationContext, prefs)
        return Result.success()
    }
}

object BackgroundSyncManager {

    private const val PERIODIC_WORK_NAME = "iservplan_periodic_sync"
    private const val ONETIME_WORK_NAME = "iservplan_immediate_sync"

    fun syncPeriodicSchedule(context: Context, prefs: PrefsManager) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!prefs.alarmEnabled && !prefs.breakNotificationsEnabled && prefs.courses.isEmpty()) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<BackgroundPlanSyncWorker>(4, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        wm.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun enqueueImmediateSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<BackgroundPlanSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            ONETIME_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}

object HeadlessPlanFetcher {

    private const val TAG = "IServPlanBgSync"

    fun sanitizeUserAgent(ua: String): String {
        return ua
            .replace("; wv", "")
            .replace(Regex("""Version/\S+\s*"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun fetchLatestPlan(
        context: Context,
        prefs: PrefsManager,
        timeoutMs: Long = 14_000L
    ): Boolean {
        val courses = prefs.courses
        if (courses.isEmpty()) {
            recordStatus(prefs, "Keine Kurse gespeichert")
            return false
        }

        return withContext(Dispatchers.Main) {
            val appCtx = context.applicationContext
            val resultDeferred = CompletableDeferred<Boolean>()
            var latestDate = ""
            var gotNonEmptyLessons = false
            val webView = WebView(appCtx)

            try {
                webView.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    loadsImagesAutomatically = false
                    blockNetworkImage = true
                    userAgentString = sanitizeUserAgent(userAgentString)
                }

                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(webView, true)

                webView.addJavascriptInterface(object {
                    @JavascriptInterface
                    fun onFilterResult(json: String) {
                        val stats = PlanParser.parseFilterStats(json)
                        if (stats.date.isNotBlank()) {
                            latestDate = stats.date
                        }
                    }

                    @JavascriptInterface
                    fun onWeeklyPlanExtracted(json: String) {
                        val parsed = PlanParser.parseWeeklyLessons(json)
                        if (parsed.isNotEmpty() && !gotNonEmptyLessons) {
                            gotNonEmptyLessons = true
                            prefs.saveWeeklyPlan(parsed, latestDate)
                            val recorded = LessonHistoryStore(appCtx).recordLessons(parsed, prefs)
                            recordStatus(prefs, "OK (${parsed.size} Std.)")
                            Log.i(TAG, "Background sync saved ${parsed.size} lessons, history=${recorded.size}")
                            resultDeferred.complete(true)
                        }
                    }

                    @JavascriptInterface
                    fun onAllPlanLessonsExtracted(json: String) {
                        val parsedAll = PlanParser.parseWeeklyLessons(json)
                        if (parsedAll.isNotEmpty()) {
                            prefs.saveAllPlanLessons(parsedAll, latestDate)
                        }
                    }

                    @JavascriptInterface
                    fun onDiscoveredCourses(json: String) {}

                    @JavascriptInterface
                    fun onRichCoursesDiscovered(json: String) {}

                    @JavascriptInterface
                    fun onDiagnostic(json: String) {}

                    @JavascriptInterface
                    fun onBannerClick() {}
                }, "AndroidBridge")

                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        super.onPageFinished(view, url)
                        if (url.contains("/login") || url.contains("/auth/auth")) {
                            // /auth/auth can be an automatic OIDC redirect while session is still valid;
                            // only treat it as expired if an actual login form is present.
                            view.evaluateJavascript(
                                "(function(){return !!document.querySelector('#login-form, #password_login, input[name=\"_password\"]');})()"
                            ) { res ->
                                if (res == "true" && !resultDeferred.isCompleted) {
                                    recordStatus(prefs, "Login abgelaufen")
                                    resultDeferred.complete(false)
                                }
                            }
                            return
                        }
                        val script = JsInjector.buildFilterScript(
                            courses = courses,
                            darkMode = false,
                            hideNav = false
                        )
                        view.evaluateJavascript(script, null)
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request.isForMainFrame && !resultDeferred.isCompleted) {
                            recordStatus(prefs, "Netzwerkfehler")
                            resultDeferred.complete(false)
                        }
                    }
                }

                webView.loadUrl("${prefs.iservBaseUrl}/iserv/timetable")

                val completed = withTimeoutOrNull(timeoutMs) {
                    val outcome = resultDeferred.await()
                    if (outcome) delay(300L)
                    outcome
                }
                if (completed == null) {
                    recordStatus(prefs, "Zeitüberschreitung (Cache behalten)")
                    false
                } else {
                    completed
                }
            } catch (e: Exception) {
                Log.w(TAG, "Background fetch failed safely", e)
                recordStatus(prefs, "Fehler: ${e.javaClass.simpleName}")
                false
            } finally {
                try {
                    CookieManager.getInstance().flush()
                } catch (_: Exception) {
                }
                try {
                    webView.stopLoading()
                    webView.removeJavascriptInterface("AndroidBridge")
                    webView.destroy()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun recordStatus(prefs: PrefsManager, status: String) {
        prefs.lastBackgroundSyncMillis = System.currentTimeMillis()
        prefs.lastBackgroundSyncStatus = status
    }
}
