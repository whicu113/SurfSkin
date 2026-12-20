package com.monkee.iservplan.data.communication

import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON codecs for persistent communication state (outbox, snooze, reminders).
 * Pure functions; safe to unit test on the JVM.
 */
object CommunicationCodec {

    fun encodeOutbox(items: List<OutboxItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("kind", item.kind.name)
                    put("targetId", item.targetId)
                    put("targetLabel", item.targetLabel)
                    put("subject", item.subject)
                    put("body", item.body)
                    put("replyToId", item.replyToId ?: JSONObject.NULL)
                    put("scheduledAtMillis", item.scheduledAtMillis)
                    put("createdAtMillis", item.createdAtMillis)
                    put("status", item.status.name)
                    put("attempts", item.attempts)
                    put("lastAttemptAtMillis", item.lastAttemptAtMillis ?: JSONObject.NULL)
                    put("sendingStartedAtMillis", item.sendingStartedAtMillis ?: JSONObject.NULL)
                    put("lastError", item.lastError ?: JSONObject.NULL)
                    put("resolvedNote", item.resolvedNote ?: JSONObject.NULL)
                }
            )
        }
        return arr.toString()
    }

    fun decodeOutbox(json: String): List<OutboxItem> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            val result = ArrayList<OutboxItem>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                result.add(
                    OutboxItem(
                        id = id,
                        kind = runCatching { OutboxKind.valueOf(o.optString("kind")) }.getOrDefault(OutboxKind.MAIL),
                        targetId = o.optString("targetId"),
                        targetLabel = o.optString("targetLabel"),
                        subject = o.optString("subject"),
                        body = o.optString("body"),
                        replyToId = o.optStringOrNull("replyToId"),
                        scheduledAtMillis = o.optLong("scheduledAtMillis", 0L),
                        createdAtMillis = o.optLong("createdAtMillis", 0L),
                        status = runCatching { OutboxStatus.valueOf(o.optString("status")) }
                            .getOrDefault(OutboxStatus.UNKNOWN),
                        attempts = o.optInt("attempts", 0),
                        lastAttemptAtMillis = o.optLongOrNull("lastAttemptAtMillis"),
                        sendingStartedAtMillis = o.optLongOrNull("sendingStartedAtMillis"),
                        lastError = o.optStringOrNull("lastError"),
                        resolvedNote = o.optStringOrNull("resolvedNote")
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeSnoozes(items: List<SnoozeItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("kind", item.kind.name)
                    put("itemId", item.itemId)
                    put("conversationId", item.conversationId)
                    put("title", item.title)
                    put("preview", item.preview)
                    put("targetLabel", item.targetLabel)
                    put("snoozeUntilMillis", item.snoozeUntilMillis)
                    put("originalPosition", item.originalPosition)
                    put("createdAtMillis", item.createdAtMillis)
                }
            )
        }
        return arr.toString()
    }

    fun decodeSnoozes(json: String): List<SnoozeItem> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            val result = ArrayList<SnoozeItem>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                result.add(
                    SnoozeItem(
                        id = id,
                        kind = runCatching { SnoozeKind.valueOf(o.optString("kind")) }.getOrDefault(SnoozeKind.MAIL),
                        itemId = o.optString("itemId"),
                        conversationId = o.optString("conversationId"),
                        title = o.optString("title"),
                        preview = o.optString("preview"),
                        targetLabel = o.optString("targetLabel"),
                        snoozeUntilMillis = o.optLong("snoozeUntilMillis", 0L),
                        originalPosition = o.optInt("originalPosition", 0),
                        createdAtMillis = o.optLong("createdAtMillis", 0L)
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeReminders(items: List<LocalReminder>): String {
        val arr = JSONArray()
        items.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("sourceText", r.sourceText)
                    put("date", r.date.toString())
                    put("remindAtMillis", r.remindAtMillis)
                    put("createdAtMillis", r.createdAtMillis)
                }
            )
        }
        return arr.toString()
    }

    fun decodeReminders(json: String): List<LocalReminder> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            val result = ArrayList<LocalReminder>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                val date = runCatching { java.time.LocalDate.parse(o.optString("date")) }.getOrNull() ?: continue
                result.add(
                    LocalReminder(
                        id = id,
                        title = o.optString("title"),
                        sourceText = o.optString("sourceText"),
                        date = date,
                        remindAtMillis = o.optLong("remindAtMillis", 0L),
                        createdAtMillis = o.optLong("createdAtMillis", 0L)
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.optLongOrNull(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)
}
