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
import com.monkee.iservplan.cases.PlayerData
import com.monkee.iservplan.cases.PlayerDataSerializer
import com.monkee.iservplan.cases.Rarity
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
    }
}
