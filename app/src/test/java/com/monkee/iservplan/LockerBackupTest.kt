package com.monkee.iservplan

import com.monkee.iservplan.cases.BackupInspectResult
import com.monkee.iservplan.cases.ItemInstance
import com.monkee.iservplan.cases.ItemSource
import com.monkee.iservplan.cases.LockerBackup
import com.monkee.iservplan.cases.OpenTrade
import com.monkee.iservplan.cases.OpenTradeStatus
import com.monkee.iservplan.cases.PlayerData
import com.monkee.iservplan.cases.TradeHistoryRecord
import com.monkee.iservplan.cases.TradeItemRef
import com.monkee.iservplan.cases.TradeMode
import com.monkee.iservplan.cases.TradeRole
import com.monkee.iservplan.cases.TradeWant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class LockerBackupTest {

    private val t0 = 1_797_091_200_000L // 2026-12-12T16:00:00Z

    @Test
    fun `defaultBackupFileName formats UTC date and shouldShowBackupReminder respects 14-day window`() {
        assertEquals("surfskin_backup_2026-12-12.json", LockerBackup.defaultBackupFileName(t0, ZoneOffset.UTC))

        assertTrue(LockerBackup.shouldShowBackupReminder(t0, null, null))
        assertFalse(LockerBackup.shouldShowBackupReminder(t0, t0 - 1_000L, null))
        assertFalse(LockerBackup.shouldShowBackupReminder(t0, t0 - LockerBackup.BACKUP_REMINDER_INTERVAL_MS + 1L, null))
        assertTrue(LockerBackup.shouldShowBackupReminder(t0, t0 - LockerBackup.BACKUP_REMINDER_INTERVAL_MS, null))
        assertFalse(LockerBackup.shouldShowBackupReminder(t0, 0L, dismissedUntilEpochMs = t0 + 10_000L))
    }

    @Test
    fun `inspectBackupJson imports schemas 1, 2, 3, and 4 and computes preview`() {
        val schemas = listOf(
            1 to """{"schemaVersion":1,"playerId":"p1","lastDailyClaimEpochMs":1000,"instances":[{"instanceId":"i1","itemId":"wk_slate_01","acquiredAtEpochMs":1000,"source":"DAILY_CASE"}]}""",
            2 to """{"schemaVersion":2,"playerId":"p2","lastDailyClaimEpochMs":2000,"instances":[{"instanceId":"i2","itemId":"wk_cobalt_09","acquiredAtEpochMs":2000,"source":"DAILY_CASE","reservedByTradeId":"t2"}],"openTrades":[{"tradeId":"t2","role":"INITIATOR","status":"OFFER_SENT","initiatorItems":[{"instanceId":"i2","itemId":"wk_cobalt_09"}],"responderItems":[],"createdAtEpochMs":2000,"expiresAtEpochMs":9000,"lastMessageHash":"h2"}],"processedTradeIds":["done-2"],"tradeHistory":[]}""",
            3 to """{"schemaVersion":3,"playerId":"p3","lastDailyClaimEpochMs":3000,"instances":[{"instanceId":"i3","itemId":"wk_crimson_20","acquiredAtEpochMs":3000,"source":"TRADE","reservedByTradeId":null}],"openTrades":[],"processedTradeIds":["done-3"],"tradeHistory":[{"tradeId":"done-3","partnerId":"b","role":"RESPONDER","givenItems":[],"receivedItems":[],"completedAtEpochMs":3000,"receiptPayload":"rcpt"}]}""",
            4 to """{"schemaVersion":4,"playerId":"p4","lastDailyClaimEpochMs":4000,"instances":[{"instanceId":"i4","itemId":"kn_glacier_23","acquiredAtEpochMs":4000,"source":"DAILY_CASE","reservedByTradeId":"t4"}],"openTrades":[{"tradeId":"t4","role":"INITIATOR","status":"OFFER_SENT","mode":"QUICK","initiatorItems":[{"instanceId":"i4","itemId":"kn_glacier_23"}],"responderItems":[],"wants":[{"itemId":"wk_slate_01","quantity":1}],"createdAtEpochMs":4000,"expiresAtEpochMs":9000,"lastMessageHash":"h4","lastOutgoingPayload":"p"}],"processedTradeIds":[],"tradeHistory":[]}"""
        )

        schemas.forEach { (expectedSourceVersion, json) ->
            val res = LockerBackup.inspectBackupJson(json)
            assertTrue("Expected Success for schema $expectedSourceVersion", res is BackupInspectResult.Success)
            val ok = res as BackupInspectResult.Success
            assertEquals(expectedSourceVersion, ok.preview.sourceSchemaVersion)
            assertEquals(PlayerData.CURRENT_SCHEMA_VERSION, ok.importedData.schemaVersion)
            assertEquals(1, ok.preview.totalInstances)
            assertEquals(1, ok.preview.uniqueItemCount)
            assertEquals(1, ok.preview.ownedCatalogCount)
        }
    }

    @Test
    fun `inspectBackupJson rejects corrupt, oversized, newer schema, and duplicate instanceId payloads`() {
        assertTrue(LockerBackup.inspectBackupJson("{broken") is BackupInspectResult.Error)

        val validV4 = LockerBackup.exportJson(PlayerData(playerId = "p-size"))
        assertTrue(LockerBackup.inspectBackupJson(validV4, maxBytes = 10) is BackupInspectResult.Error)

        val newerSchema = """{"schemaVersion":5,"playerId":"future","instances":[]}"""
        assertTrue(LockerBackup.inspectBackupJson(newerSchema) is BackupInspectResult.Error)

        val dupIds = """
            {
              "schemaVersion": 4,
              "playerId": "p-dup",
              "instances": [
                {"instanceId": "same", "itemId": "wk_slate_01", "acquiredAtEpochMs": 100},
                {"instanceId": "same", "itemId": "wk_drift_02", "acquiredAtEpochMs": 200}
              ]
            }
        """.trimIndent()
        assertTrue(LockerBackup.inspectBackupJson(dupIds) is BackupInspectResult.Error)
    }

    @Test
    fun `prepareRestore clears SECURE and QUICK openTrades, unlocks instances, keeps later claim, and unions processedTradeIds`() {
        val current = PlayerData(
            playerId = "current-p",
            lastDailyClaimEpochMs = 5_000_000L,
            processedTradeIds = setOf("cur-done-1", "shared-done"),
            tradeHistory = listOf(
                TradeHistoryRecord("cur-done-1", "p-x", TradeRole.INITIATOR, TradeMode.SECURE, emptyList(), emptyList(), emptyList(), 4_000_000L)
            )
        )

        val backup = PlayerData(
            playerId = "backup-p",
            lastDailyClaimEpochMs = 1_000_000L,
            instances = listOf(
                ItemInstance("b-1", "wk_slate_01", 100L, ItemSource.DAILY_CASE, reservedByTradeId = "open-sec"),
                ItemInstance("b-2", "wk_cobalt_09", 200L, ItemSource.DEBUG, reservedByTradeId = "open-quick")
            ),
            openTrades = listOf(
                OpenTrade("open-sec", TradeRole.INITIATOR, OpenTradeStatus.OFFER_SENT, TradeMode.SECURE, null, listOf(TradeItemRef("b-1", "wk_slate_01")), emptyList(), emptyList(), 100L, 900L, "h1", "payload-1"),
                OpenTrade("open-quick", TradeRole.INITIATOR, OpenTradeStatus.OFFER_SENT, TradeMode.QUICK, null, listOf(TradeItemRef("b-2", "wk_cobalt_09")), emptyList(), listOf(TradeWant("wk_drift_02", 1)), 200L, 900L, "h2", "payload-2")
            ),
            processedTradeIds = setOf("bak-done-2", "shared-done"),
            tradeHistory = listOf(
                TradeHistoryRecord("bak-done-2", "p-y", TradeRole.RESPONDER, TradeMode.QUICK, emptyList(), emptyList(), emptyList(), 900_000L, "rcpt")
            )
        )

        val restored = LockerBackup.prepareRestore(current, backup)
        assertTrue(restored.openTrades.isEmpty())
        assertTrue(restored.instances.all { it.reservedByTradeId == null })
        assertEquals(ItemSource.DEBUG, restored.instances.first { it.instanceId == "b-2" }.source)
        assertEquals(5_000_000L, restored.lastDailyClaimEpochMs) // Current was later -> kept
        assertEquals(setOf("cur-done-1", "shared-done", "bak-done-2"), restored.processedTradeIds)
        assertEquals(backup.tradeHistory, restored.tradeHistory)

        // When backup claim is later, backup claim wins
        val backupNewerClaim = backup.copy(lastDailyClaimEpochMs = 9_000_000L)
        assertEquals(9_000_000L, LockerBackup.prepareRestore(current, backupNewerClaim).lastDailyClaimEpochMs)
    }

    @Test
    fun `exportJson contains no prefs or credentials and round-trips identical items`() {
        val original = PlayerData(
            playerId = "export-p",
            lastDailyClaimEpochMs = t0,
            instances = listOf(
                ItemInstance("e-1", "wk_slate_01", t0 - 1000L, ItemSource.DAILY_CASE),
                ItemInstance("e-2", "kn_glacier_23", t0 - 500L, ItemSource.TRADE),
                ItemInstance("e-3", "wk_drift_02", t0 - 100L, ItemSource.DEBUG)
            )
        )

        val json = LockerBackup.exportJson(original)
        assertFalse(json.contains("iservplan_prefs"))
        assertFalse(json.contains("iservBaseUrl"))
        assertFalse(json.contains("alarmEnabled"))
        assertFalse(json.contains("redditMemesEnabled"))
        assertFalse(json.contains("courses"))

        val inspected = LockerBackup.inspectBackupJson(json) as BackupInspectResult.Success
        assertEquals(original.instances, inspected.importedData.instances)
        assertEquals(original.playerId, inspected.importedData.playerId)
        assertEquals(original.lastDailyClaimEpochMs, inspected.importedData.lastDailyClaimEpochMs)
    }
}
