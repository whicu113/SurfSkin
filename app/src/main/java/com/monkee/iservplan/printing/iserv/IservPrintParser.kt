package com.monkee.iservplan.printing.iserv

import com.monkee.iservplan.printing.core.PrintJob
import com.monkee.iservplan.printing.core.ProfileLabelHints
import org.json.JSONObject

/**
 * Pure Kotlin parser for [IservPrintExtractor] JSON output and anonymized fixture files.
 * Keeps `costText` strictly as [PrintJob.COST_UNKNOWN_LABEL] when IServ does not expose
 * cost/credit data in the DOM.
 */
object IservPrintParser {

    /**
     * Parses the JSON string returned by `WebView.evaluateJavascript(buildReadOnlyExtractScript())`.
     * Handles WebView's extra JSON string quoting transparently.
     */
    fun parseExtractorJson(rawEvalResult: String?): IservPrintPageState {
        if (rawEvalResult.isNullOrBlank() || rawEvalResult == "null") {
            return IservPrintPageState()
        }
        return try {
            val unwrapped = unwrapWebViewJsonString(rawEvalResult)
            val root = JSONObject(unwrapped)
            val roomsArr = root.optJSONArray("rooms")
            val rooms = buildList {
                if (roomsArr != null) {
                    for (i in 0 until roomsArr.length()) {
                        val r = roomsArr.optString(i).trim()
                        if (r.isNotBlank()) add(r)
                    }
                }
            }
            val profilesArr = root.optJSONArray("profiles")
            val profiles = buildList {
                if (profilesArr != null) {
                    for (i in 0 until profilesArr.length()) {
                        val obj = profilesArr.optJSONObject(i) ?: continue
                        val runtimeValue = obj.optString("runtimeValue").trim()
                        if (runtimeValue.isEmpty()) continue
                        val label = obj.optString("label").trim()
                        val parsed = ProfileLabelHints.parse(label)
                        add(
                            IservPrintProfile(
                                runtimeValue = runtimeValue,
                                order = obj.optInt("order", i + 1),
                                room = obj.optString("room").trim(),
                                label = label,
                                isDisabled = obj.optBoolean("isDisabled", false),
                                isSelected = obj.optBoolean("isSelected", false),
                                isHiddenByIserv = obj.optBoolean("isHiddenByIserv", false),
                                hasIspHide = obj.optBoolean("hasIspHide", false),
                                encodedOptions = parsed.encodedOptions
                            )
                        )
                    }
                }
            }
            val copiesMin = root.optInt("copiesMin", 1).coerceAtLeast(1)
            val copiesMax = root.optInt("copiesMax", 100).coerceAtLeast(copiesMin)
            val copiesValue = root.optInt("copiesValue", copiesMin).coerceIn(copiesMin, copiesMax)
            val pageCount = if (root.has("pageCount") && !root.isNull("pageCount")) {
                root.optInt("pageCount").takeIf { it > 0 }
            } else null
            val dataUnknownFlag = if (root.has("dataUnknownFlag") && !root.isNull("dataUnknownFlag")) {
                root.optString("dataUnknownFlag").takeIf { it.isNotBlank() }
            } else null
            val warning = if (root.has("externalIpWarning") && !root.isNull("externalIpWarning")) {
                root.optString("externalIpWarning").takeIf { it.isNotBlank() }
            } else null
            val extractionError = if (root.has("extractionError") && !root.isNull("extractionError")) {
                root.optString("extractionError").takeIf { it.isNotBlank() }
            } else null

            IservPrintPageState(
                isPrintPageDetected = root.optBoolean("isPrintPageDetected", false),
                hasPrinterChoiceTable = root.optBoolean("hasPrinterChoiceTable", false),
                hasAllPrintersButton = root.optBoolean("hasAllPrintersButton", false),
                isAllPrintersButtonVisible = root.optBoolean("isAllPrintersButtonVisible", false),
                hasPrintSubmitButton = root.optBoolean("hasPrintSubmitButton", false),
                hasDownloadButton = root.optBoolean("hasDownloadButton", false),
                pageCount = pageCount,
                dataUnknownFlag = dataUnknownFlag,
                copiesMin = copiesMin,
                copiesMax = copiesMax,
                copiesValue = copiesValue,
                copiesHelpText = root.optString("copiesHelpText").trim(),
                externalIpWarning = warning,
                costAndCreditPresent = root.optBoolean("costAndCreditPresent", false),
                costText = PrintJob.COST_UNKNOWN_LABEL,
                rooms = rooms,
                profiles = profiles,
                extractionError = extractionError,
                isFixturePreview = false
            )
        } catch (e: Exception) {
            IservPrintPageState(
                extractionError = "Parserfehler: ${e.message ?: e::class.java.simpleName}"
            )
        }
    }

    /**
     * Parses an anonymized `profiles.json` fixture for JVM tests and the debug fixture preview.
     */
    fun parseProfilesFixtureJson(jsonText: String): IservPrintPageState {
        val root = JSONObject(jsonText)
        val meta = root.optJSONObject("metadata")
        val roomsArr = root.optJSONArray("rooms")
        val rooms = buildList {
            if (roomsArr != null) {
                for (i in 0 until roomsArr.length()) {
                    val r = roomsArr.optString(i).trim()
                    if (r.isNotBlank()) add(r)
                }
            }
        }
        val profilesArr = root.optJSONArray("profiles")
        val profiles = buildList {
            if (profilesArr != null) {
                for (i in 0 until profilesArr.length()) {
                    val obj = profilesArr.optJSONObject(i) ?: continue
                    val label = obj.optString("label").trim()
                    val parsed = ProfileLabelHints.parse(label)
                    add(
                        IservPrintProfile(
                            runtimeValue = obj.optString("placeholder"),
                            order = obj.optInt("order", i + 1),
                            room = obj.optString("room").trim(),
                            label = label,
                            isDisabled = obj.optString("status") == "disabled",
                            isSelected = obj.optBoolean("defaultChecked", false),
                            isHiddenByIserv = false,
                            hasIspHide = false,
                            encodedOptions = parsed.encodedOptions
                        )
                    )
                }
            }
        }
        val costPresent = meta?.optBoolean("costAndCreditPresentInDom", false) ?: false
        val externalWarn = meta?.optBoolean("externalIpWarningPresentInDom", false) ?: false
        return IservPrintPageState(
            isPrintPageDetected = true,
            hasPrinterChoiceTable = true,
            hasAllPrintersButton = true,
            isAllPrintersButtonVisible = false,
            hasPrintSubmitButton = true,
            hasDownloadButton = true,
            pageCount = 5,
            dataUnknownFlag = "1",
            copiesMin = 1,
            copiesMax = 100,
            copiesValue = 1,
            copiesHelpText = "Sofern sie die Anzahl Kopien bereits im Druck-Dialog Ihrer Anwendung auf dem Computer festgelegt haben, belassen Sie den Wert in IServ auf \"1\". Es werden 5 Seiten gedruckt.",
            externalIpWarning = if (externalWarn) {
                "Sie benutzen eine externe IP. Nur Drucker ohne Raum- oder Netzwerkbeschränkung sind verfügbar."
            } else null,
            costAndCreditPresent = costPresent,
            costText = PrintJob.COST_UNKNOWN_LABEL,
            rooms = rooms,
            profiles = profiles,
            isFixturePreview = true
        )
    }

    /**
     * Parses anonymized IServ print HTML fixtures (`print_page_initial.html` / `print_page_all_visible.html`)
     * without external dependencies. Strictly extracts only non-sensitive metadata and printer profiles.
     */
    fun parseFixtureHtml(html: String): IservPrintPageState {
        val hasTable = html.contains("""class="table printerchoice"""") ||
            Regex("""<table[^>]*class="[^"]*\bprinterchoice\b[^"]*"[^>]*>""", RegexOption.IGNORE_CASE).containsMatchIn(html)
        val hasForm = Regex("""<form[^>]*name="print"[^>]*>""", RegexOption.IGNORE_CASE).containsMatchIn(html)
        val allBtnMatch = Regex("""<button[^>]*id="print_actions_allprinters"[^>]*>""", RegexOption.IGNORE_CASE).find(html)
        val allBtnHidden = allBtnMatch?.value?.let { Regex("""display:\s*none""", RegexOption.IGNORE_CASE).containsMatchIn(it) } ?: false

        val hasSubmit = Regex("""id="print_actions_print"""").containsMatchIn(html)
        val hasDownload = Regex("""id="download-btn"""").containsMatchIn(html)

        val jobDataTag = Regex("""<div[^>]*id="job-data"[^>]*>""", RegexOption.IGNORE_CASE).find(html)?.value
        val pageCount = jobDataTag?.let { extractAttr(it, "data-pages")?.toIntOrNull() }
        val dataUnknownFlag = jobDataTag?.let { extractAttr(it, "data-unknown") }

        val copiesTag = Regex("""<input[^>]*id="print_copies"[^>]*>""", RegexOption.IGNORE_CASE).find(html)?.value
        val copiesMin = copiesTag?.let { extractAttr(it, "min")?.toIntOrNull() } ?: 1
        val copiesMax = copiesTag?.let { extractAttr(it, "max")?.toIntOrNull() } ?: 100
        val copiesValue = copiesTag?.let { extractAttr(it, "value")?.toIntOrNull() }?.coerceIn(copiesMin, copiesMax) ?: copiesMin

        val warningMatch = Regex("""<tr[^>]*class="[^"]*\bwarning\b[^"]*"[^>]*>([\s\S]*?)</tr>""", RegexOption.IGNORE_CASE).find(html)
        val externalIpWarning = warningMatch?.groupValues?.getOrNull(1)?.let { stripTags(it) }?.takeIf { it.isNotBlank() }

        val hasCostEls = Regex("""(class="[^"]*\b(costs|credit)\b|data-costs=|data-credit=)""", RegexOption.IGNORE_CASE).containsMatchIn(html)

        val tableMatch = Regex("""<table[^>]*class="[^"]*\bprinterchoice\b[^"]*"[^>]*>([\s\S]*?)</table>""", RegexOption.IGNORE_CASE).find(html)
        val tableBody = tableMatch?.groupValues?.getOrNull(1).orEmpty()

        val rooms = mutableListOf<String>()
        val profiles = mutableListOf<IservPrintProfile>()
        var currentRoom = ""
        var order = 0

        val trRegex = Regex("""<tr([^>]*)>([\s\S]*?)</tr>""", RegexOption.IGNORE_CASE)
        for (match in trRegex.findAll(tableBody)) {
            val attrs = match.groupValues[1]
            val inner = match.groupValues[2]
            val cls = extractAttr(attrs, "class").orEmpty()
            when {
                cls.contains("printerchoice-room") -> {
                    val roomName = stripTags(inner)
                    if (roomName.isNotBlank()) {
                        currentRoom = roomName
                        if (roomName !in rooms) rooms.add(roomName)
                    }
                }
                cls.contains("printerchoice-printer") -> {
                    order++
                    val inputTag = Regex("""<input[^>]*type="radio"[^>]*>""", RegexOption.IGNORE_CASE).find(inner)?.value.orEmpty()
                    val runtimeValue = extractAttr(inputTag, "value").orEmpty().trim()
                    if (runtimeValue.isEmpty()) continue
                    val isDisabled = Regex("""\bdisabled\b""", RegexOption.IGNORE_CASE).containsMatchIn(inputTag)
                    val isSelected = Regex("""\bchecked\b""", RegexOption.IGNORE_CASE).containsMatchIn(inputTag)
                    val labelInner = Regex("""<label[^>]*>([\s\S]*?)</label>""", RegexOption.IGNORE_CASE).find(inner)?.groupValues?.getOrNull(1) ?: inner
                    val label = stripTags(labelInner)
                    val hasInlineShow = Regex("""style="[^"]*display:\s*table-row""", RegexOption.IGNORE_CASE).containsMatchIn(attrs)
                    val isOtherRoom = cls.contains("other-room")
                    val hasIspHide = cls.contains("isp-hide")
                    val isHidden = hasIspHide || (isOtherRoom && !hasInlineShow)
                    val parsed = ProfileLabelHints.parse(label)
                    profiles.add(
                        IservPrintProfile(
                            runtimeValue = runtimeValue,
                            order = order,
                            room = currentRoom,
                            label = label,
                            isDisabled = isDisabled,
                            isSelected = isSelected,
                            isHiddenByIserv = isHidden,
                            hasIspHide = hasIspHide,
                            encodedOptions = parsed.encodedOptions
                        )
                    )
                }
            }
        }

        return IservPrintPageState(
            isPrintPageDetected = hasTable || hasForm,
            hasPrinterChoiceTable = hasTable,
            hasAllPrintersButton = allBtnMatch != null,
            isAllPrintersButtonVisible = allBtnMatch != null && !allBtnHidden,
            hasPrintSubmitButton = hasSubmit,
            hasDownloadButton = hasDownload,
            pageCount = pageCount,
            dataUnknownFlag = dataUnknownFlag,
            copiesMin = copiesMin,
            copiesMax = copiesMax,
            copiesValue = copiesValue,
            externalIpWarning = externalIpWarning,
            costAndCreditPresent = hasCostEls,
            costText = PrintJob.COST_UNKNOWN_LABEL,
            rooms = rooms,
            profiles = profiles,
            isFixturePreview = true
        )
    }

    private fun unwrapWebViewJsonString(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
            return org.json.JSONTokener(trimmed).nextValue() as String
        }
        return trimmed
    }

    private fun extractAttr(tag: String, attrName: String): String? {
        val regex = Regex("""\b$attrName="([^"]*)"""", RegexOption.IGNORE_CASE)
        return regex.find(tag)?.groupValues?.getOrNull(1)
    }

    private fun stripTags(html: String): String =
        html.replace(Regex("""<[^>]+>"""), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("""\s+"""), " ")
            .trim()
}
