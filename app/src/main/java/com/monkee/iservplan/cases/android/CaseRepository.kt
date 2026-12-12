package com.monkee.iservplan.cases.android

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.core.util.AtomicFile
import com.monkee.iservplan.cases.DailyClaim
import com.monkee.iservplan.cases.DailyClaimResult
import com.monkee.iservplan.cases.DropTable
import com.monkee.iservplan.cases.ItemCatalog
import com.monkee.iservplan.cases.ItemDef
import com.monkee.iservplan.cases.LockerBackup
import com.monkee.iservplan.cases.LockerParseResult
import com.monkee.iservplan.cases.OpenTrade
import com.monkee.iservplan.cases.PlayerData
import com.monkee.iservplan.cases.PlayerDataSerializer
import com.monkee.iservplan.cases.Rarity
import com.monkee.iservplan.cases.TradeEngine
import com.monkee.iservplan.cases.TradeError
import com.monkee.iservplan.cases.TradeHistoryRecord
import com.monkee.iservplan.cases.TradeMessage
import com.monkee.iservplan.cases.TradeResult
import com.monkee.iservplan.cases.TradeUiLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.util.Random

/**
 * Thin Android persistence layer for [PlayerData] (locker data only; never touches iservplan_prefs).
 * Uses a single writer ([Mutex] on [Dispatchers.IO]), [AtomicFile] at filesDir/surfskin_case_v1.json,
 * a .bak copy on every successful write, and preserves corrupt files before falling back.
 */
class CaseRepository(context: Context) {

    val isDebuggable: Boolean =
        (context.applicationContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private val filesDir: File = context.applicationContext.filesDir
    private val mainFile = File(filesDir, MAIN_FILE_NAME)
    private val backupFile = File(filesDir, BACKUP_FILE_NAME)
    private val writeMutex = Mutex()

    suspend fun load(): PlayerData = writeMutex.withLock {
        withContext(Dispatchers.IO) { loadUnlocked() }
    }

    suspend fun loadAndCleanupExpired(
        nowEpochMs: Long = System.currentTimeMillis()
    ): PlayerData = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val current = loadUnlocked()
            val cleaned = TradeEngine.cleanupExpired(current, nowEpochMs)
            if (cleaned !== current) {
                try {
                    saveUnlocked(cleaned)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to persist expired trade cleanup: ${e.message}")
                    return@withContext current
                }
            }
            cleaned
        }
    }

    suspend fun <T> runTradeMutation(
        mutate: (PlayerData) -> TradeResult<T>
    ): TradeRepoResult<T> = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val current = loadUnlocked()
            when (val result = mutate(current)) {
                is TradeResult.Error -> TradeRepoResult.TradeFailed(
                    error = result.error,
                    message = TradeUiLogic.tradeErrorMessage(result.error),
                    currentData = current
                )
                is TradeResult.Success -> {
                    try {
                        saveUnlocked(result.updatedData)
                        TradeRepoResult.Success(result.updatedData, result.value)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to persist trade mutation: ${e.message}")
                        TradeRepoResult.SaveFailed(
                            message = "Speichern fehlgeschlagen (${e.localizedMessage ?: "I/O-Fehler"}). Es wurde kein QR-Code erzeugt.",
                            currentData = current
                        )
                    }
                }
            }
        }
    }

    suspend fun cleanupExpiredTrades(
        nowEpochMs: Long = System.currentTimeMillis()
    ): PlayerData = loadAndCleanupExpired(nowEpochMs)

    suspend fun save(data: PlayerData) = writeMutex.withLock {
        withContext(Dispatchers.IO) { saveUnlocked(data) }
    }

    suspend fun claimDailyCase(
        nowEpochMs: Long = System.currentTimeMillis(),
        random: Random = SecureRandom(),
        dropTable: DropTable = DropTable(),
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): DailyClaimResult = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val current = loadUnlocked()
            val result = DailyClaim.claim(nowEpochMs, current, random, dropTable, catalog)
            if (result is DailyClaimResult.Success) {
                saveUnlocked(result.updatedData)
            }
            result
        }
    }

    suspend fun clearPendingReveal(): PlayerData = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val current = loadUnlocked()
            val updated = DailyClaim.clearPendingReveal(current)
            if (updated !== current) {
                saveUnlocked(updated)
            }
            updated
        }
    }

    suspend fun debugClaimUnlimited(
        nowEpochMs: Long = System.currentTimeMillis(),
        random: Random = SecureRandom(),
        dropTable: DropTable = DropTable(),
        catalog: List<ItemDef> = ItemCatalog.ITEMS,
        forcedRarity: Rarity? = null
    ): DailyClaimResult? = writeMutex.withLock {
        if (!isDebuggable) return@withLock null
        withContext(Dispatchers.IO) {
            val current = loadUnlocked()
            val result = DailyClaim.claim(
                nowEpochMs = nowEpochMs,
                data = current,
                random = random,
                dropTable = dropTable,
                catalog = catalog,
                ignoreCooldown = true,
                forcedRarity = forcedRarity
            )
            if (result is DailyClaimResult.Success) {
                saveUnlocked(result.updatedData)
            }
            result
        }
    }

    suspend fun resetDailyTimer(): PlayerData? = writeMutex.withLock {
        if (!isDebuggable) return@withLock null
        withContext(Dispatchers.IO) {
            val updated = DailyClaim.resetDailyTimer(loadUnlocked())
            saveUnlocked(updated)
            updated
        }
    }

    suspend fun deleteDebugItems(): PlayerData? = writeMutex.withLock {
        if (!isDebuggable) return@withLock null
        withContext(Dispatchers.IO) {
            val updated = DailyClaim.deleteDebugItems(loadUnlocked())
            saveUnlocked(updated)
            updated
        }
    }

    suspend fun exportLockerJson(): String = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            LockerBackup.exportJson(loadUnlocked())
        }
    }

    suspend fun importLockerJson(raw: String): LockerParseResult = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val parsed = LockerBackup.importJson(raw)
            if (parsed is LockerParseResult.Success) {
                saveUnlocked(parsed.data)
            }
            parsed
        }
    }

    suspend fun restoreLockerBackup(
        imported: PlayerData,
        nowEpochMs: Long = System.currentTimeMillis()
    ): RestoreRepoResult = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val current = loadUnlocked()
            val safetyName = try {
                createPreRestoreSafetyBackup(current, nowEpochMs)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create pre-restore safety backup: ${e.message}")
                return@withContext RestoreRepoResult.Error(
                    message = "Sicherheitskopie konnte nicht angelegt werden (${e.localizedMessage ?: "I/O-Fehler"}). Wiederherstellung abgebrochen.",
                    currentData = current
                )
            }

            val merged = LockerBackup.prepareRestore(current, imported)
            return@withContext try {
                saveUnlocked(merged)
                RestoreRepoResult.Success(
                    updatedData = merged,
                    safetyBackupFileName = safetyName
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to persist restored locker: ${e.message}")
                RestoreRepoResult.Error(
                    message = "Wiederherstellen fehlgeschlagen (${e.localizedMessage ?: "I/O-Fehler"}). Der bisherige Stand blieb unverändert.",
                    currentData = current
                )
            }
        }
    }

    private fun createPreRestoreSafetyBackup(current: PlayerData, nowEpochMs: Long): String {
        val dir = File(filesDir, SAFETY_BACKUP_DIR)
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Backup-Verzeichnis konnte nicht erstellt werden.")
        }
        val target = File(dir, "pre_restore_${nowEpochMs}.json")
        writeAtomic(target, LockerBackup.exportJson(current))
        val existing = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.name }
            .orEmpty()
        existing.drop(MAX_SAFETY_BACKUPS).forEach { old ->
            old.delete()
        }
        return "$SAFETY_BACKUP_DIR/${target.name}"
    }

    private fun loadUnlocked(): PlayerData {
        if (mainFile.exists()) {
            when (val mainParsed = readAndParse(mainFile)) {
                is LockerParseResult.Success -> return mainParsed.data
                is LockerParseResult.Error -> {
                    Log.w(TAG, "Main locker file corrupt (${mainParsed.message}); preserving copy")
                    preserveCorruptCopy(mainFile)
                }
            }
        }

        if (backupFile.exists()) {
            when (val bakParsed = readAndParse(backupFile)) {
                is LockerParseResult.Success -> {
                    Log.i(TAG, "Recovered locker data from .bak")
                    writeAtomic(mainFile, PlayerDataSerializer.toJson(bakParsed.data))
                    return bakParsed.data
                }
                is LockerParseResult.Error -> {
                    Log.w(TAG, "Backup locker file corrupt (${bakParsed.message}); preserving copy")
                    preserveCorruptCopy(backupFile)
                }
            }
        }

        return PlayerData()
    }

    private fun saveUnlocked(data: PlayerData) {
        val json = PlayerDataSerializer.toJson(data)
        writeAtomic(mainFile, json)
        writeAtomic(backupFile, json)
    }

    private fun readAndParse(file: File): LockerParseResult {
        return try {
            val text = AtomicFile(file).readFully().toString(Charsets.UTF_8)
            PlayerDataSerializer.fromJson(text)
        } catch (e: Exception) {
            LockerParseResult.Error(e.message ?: "Lesefehler")
        }
    }

    private fun writeAtomic(target: File, json: String) {
        val atomic = AtomicFile(target)
        val stream = atomic.startWrite()
        try {
            stream.write(json.toByteArray(Charsets.UTF_8))
            atomic.finishWrite(stream)
        } catch (e: IOException) {
            atomic.failWrite(stream)
            throw e
        }
    }

    private fun preserveCorruptCopy(source: File) {
        try {
            if (!source.exists()) return
            val copy = File(filesDir, "${source.name}.corrupt.${System.currentTimeMillis()}")
            source.copyTo(copy, overwrite = false)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to preserve corrupt copy of ${source.name}: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "CaseRepository"
        const val MAIN_FILE_NAME = "surfskin_case_v1.json"
        const val BACKUP_FILE_NAME = "surfskin_case_v1.json.bak"
        const val SAFETY_BACKUP_DIR = "locker_backups"
        const val MAX_SAFETY_BACKUPS = 2
    }
}

sealed class RestoreRepoResult {
    data class Success(
        val updatedData: PlayerData,
        val safetyBackupFileName: String
    ) : RestoreRepoResult()

    data class Error(
        val message: String,
        val currentData: PlayerData
    ) : RestoreRepoResult()
}

sealed class TradeRepoResult<out T> {
    data class Success<T>(val updatedData: PlayerData, val value: T) : TradeRepoResult<T>()
    data class TradeFailed(
        val error: TradeError,
        val message: String,
        val currentData: PlayerData
    ) : TradeRepoResult<Nothing>()
    data class SaveFailed(
        val message: String,
        val currentData: PlayerData
    ) : TradeRepoResult<Nothing>()
}
