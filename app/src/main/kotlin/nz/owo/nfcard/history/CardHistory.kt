package nz.owo.nfcard.history

import android.content.Context
import androidx.core.content.edit
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.passport.PassportData
import nz.owo.nfcard.spec.Spec
import org.json.JSONArray
import java.io.File
import java.util.UUID

/**
 * Encrypted on-disk history store.
 * Both the summary index (`index.enc`) and per-entry detail payloads (`blobs/<id>.enc`)
 * are encrypted using AES-256-GCM before being written to disk.
 */
class EncryptedHistoryStore(
    private val directory: File,
    private val cipher: HistoryCipher,
    private val maxEntries: Int = MAX_ENTRIES,
) {
    private val lock = Any()
    private val indexFile: File get() = File(directory, INDEX_FILE_NAME)
    private val blobsDir: File get() = File(directory, BLOBS_DIR_NAME)

    fun saveEntry(entry: HistoryEntry, detail: HistoryDetail) = synchronized(lock) {
        ensureDirectories()
        val blobFile = blobFileFor(entry.id)
        writeBytesAtomically(blobFile, cipher.encrypt(HistoryCodec.encodeDetail(detail)))

        val entries = loadInternal().toMutableList()
        entries.removeAll { it.id == entry.id }
        entries.add(0, entry)

        val evicted = mutableListOf<HistoryEntry>()
        while (entries.size > maxEntries) {
            evicted += entries.removeAt(entries.lastIndex)
        }

        writeIndexInternal(entries)

        for (old in evicted) {
            blobFileFor(old.id).delete()
        }
    }

    fun importLegacyEntries(entries: List<HistoryEntry>) {
        synchronized(lock) {
            if (entries.isEmpty()) return
            ensureDirectories()
            val current = loadInternal().toMutableList()
            val existingIds = current.mapTo(mutableSetOf()) { it.id }

            for (legacy in entries) {
                if (legacy.id in existingIds) continue
                val detail = HistoryDetail.LegacyText(legacy.plainText)
                writeBytesAtomically(blobFileFor(legacy.id), cipher.encrypt(HistoryCodec.encodeDetail(detail)))
                current.add(legacy)
                existingIds.add(legacy.id)
            }

            current.sortByDescending { it.timestamp }
            val evicted = mutableListOf<HistoryEntry>()
            while (current.size > maxEntries) {
                evicted += current.removeAt(current.lastIndex)
            }
            writeIndexInternal(current)
            for (old in evicted) {
                blobFileFor(old.id).delete()
            }
        }
    }

    fun load(): List<HistoryEntry> = synchronized(lock) {
        loadInternal()
    }

    fun loadDetail(entry: HistoryEntry): HistoryDetail? = synchronized(lock) {
        val blobFile = blobFileFor(entry.id)
        if (blobFile.exists()) {
            try {
                val decrypted = cipher.decrypt(blobFile.readBytes())
                return HistoryCodec.decodeDetail(decrypted)
            } catch (_: Exception) {
                // Fall through to inline legacy fallback if present
            }
        }
        return entry.plainText.takeIf { it.isNotEmpty() }?.let { HistoryDetail.LegacyText(it) }
    }

    fun delete(id: String): List<HistoryEntry> = synchronized(lock) {
        val updated = loadInternal().filterNot { it.id == id }
        blobFileFor(id).delete()
        if (updated.isEmpty()) {
            indexFile.delete()
        } else {
            ensureDirectories()
            writeIndexInternal(updated)
        }
        updated
    }

    fun clear() = synchronized(lock) {
        indexFile.delete()
        blobsDir.listFiles()?.forEach { it.delete() }
        blobsDir.delete()
    }

    private fun loadInternal(): List<HistoryEntry> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val decrypted = cipher.decrypt(indexFile.readBytes())
            HistoryCodec.decodeIndex(decrypted)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeIndexInternal(entries: List<HistoryEntry>) {
        val encrypted = cipher.encrypt(HistoryCodec.encodeIndex(entries))
        writeBytesAtomically(indexFile, encrypted)
    }

    private fun ensureDirectories() {
        if (!directory.exists()) directory.mkdirs()
        if (!blobsDir.exists()) blobsDir.mkdirs()
    }

    private fun blobFileFor(id: String): File {
        val safeId = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(blobsDir, "$safeId.enc")
    }

    companion object {
        const val MAX_ENTRIES = 50
        private const val INDEX_FILE_NAME = "index.enc"
        private const val BLOBS_DIR_NAME = "blobs"
    }
}

class CardHistoryManager(context: Context) {

    private val appContext = context.applicationContext
    private val store = EncryptedHistoryStore(
        directory = File(appContext.filesDir, HISTORY_DIR_NAME),
        cipher = AndroidKeystoreCipher(),
    )

    @Volatile
    private var migrated = false

    fun save(card: Card) {
        migrateLegacyIfNeeded()
        val apps = card.getApplications()
        if (apps.isEmpty()) return

        val app = apps.first()
        val id = app.getProperty(Spec.PROP.ID)

        // Skip bank cards from history for privacy
        if (id == Spec.APP.DEBIT || id == Spec.APP.CREDIT || id == Spec.APP.QCREDIT) return

        val cardType = id?.toString().orEmpty()
        val serial = app.getStringProperty(Spec.PROP.SERIAL)
        val balance = run {
            val b = app.getProperty(Spec.PROP.BALANCE) as? Float
            if (b != null && !b.isNaN()) {
                val cur = app.getProperty(Spec.PROP.CURRENCY)?.toString().orEmpty()
                "${Spec.formatAmount(b, app.getProperty(Spec.PROP.CURRENCY))} $cur".trim()
            } else {
                val ec = app.getProperty(Spec.PROP.ECASH) as? Float
                if (ec != null && !ec.isNaN()) {
                    val cur = app.getProperty(Spec.PROP.CURRENCY)?.toString().orEmpty()
                    "${Spec.formatAmount(ec, app.getProperty(Spec.PROP.CURRENCY))} $cur".trim()
                } else ""
            }
        }

        val plainText = card.toPlainText()
        val snapshots = CardApplicationSnapshot.fromCard(card)
        val entry = HistoryEntry(
            id = UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis(),
            kind = HistoryKind.CARD,
            title = cardType,
            subtitle = serial,
            badge = balance,
        )

        store.saveEntry(entry, HistoryDetail.CardDetail(snapshots, plainText))
    }

    fun savePassport(data: PassportData) {
        migrateLegacyIfNeeded()
        val record = PassportRecord.from(data)
        val badge = record.nationality.ifEmpty { record.issuingState }
        val entry = HistoryEntry(
            id = UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis(),
            kind = HistoryKind.PASSPORT,
            title = record.displayName(),
            subtitle = record.documentNumber,
            badge = badge,
            certStatus = CertificateStatus.from(data.certificateCheck),
        )
        store.saveEntry(entry, HistoryDetail.PassportDetail(record))
    }

    fun load(): List<HistoryEntry> {
        migrateLegacyIfNeeded()
        return store.load()
    }

    fun loadDetail(entry: HistoryEntry): HistoryDetail? {
        migrateLegacyIfNeeded()
        return store.loadDetail(entry)
    }

    fun delete(id: String): List<HistoryEntry> {
        migrateLegacyIfNeeded()
        return store.delete(id)
    }

    fun clear() {
        clearLegacyPrefs()
        migrated = true
        store.clear()
    }

    /**
     * Migrates pre-encryption SharedPreferences history into the encrypted store,
     * then deletes the plaintext SharedPreferences file so no unencrypted history remains.
     */
    private fun migrateLegacyIfNeeded() {
        if (migrated) return
        synchronized(this) {
            if (migrated) return
            try {
                val prefs = appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                val json = prefs.getString(LEGACY_KEY_ENTRIES, null)
                if (!json.isNullOrEmpty()) {
                    val arr = JSONArray(json)
                    val legacyEntries = mutableListOf<HistoryEntry>()
                    for (i in 0 until arr.length()) {
                        try {
                            val obj = arr.getJSONObject(i)
                            legacyEntries += HistoryEntry(
                                id = UUID.randomUUID().toString(),
                                timestamp = obj.getLong("t"),
                                kind = HistoryKind.CARD,
                                title = obj.optString("type", ""),
                                subtitle = obj.optString("serial", ""),
                                badge = obj.optString("balance", ""),
                                plainText = obj.optString("text", ""),
                            )
                        } catch (_: Exception) {
                            // Skip malformed legacy item
                        }
                    }
                    if (legacyEntries.isNotEmpty()) {
                        store.importLegacyEntries(legacyEntries)
                    }
                    clearLegacyPrefs()
                }
            } catch (_: Exception) {
                // Keep app resilient if legacy prefs were malformed
            } finally {
                migrated = true
            }
        }
    }

    private fun clearLegacyPrefs() {
        try {
            appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                .edit { clear() }
            appContext.deleteSharedPreferences(LEGACY_PREFS_NAME)
        } catch (_: Exception) {
            // Best effort cleanup
        }
    }

    companion object {
        private const val HISTORY_DIR_NAME = "encrypted_history"
        private const val LEGACY_PREFS_NAME = "card_history"
        private const val LEGACY_KEY_ENTRIES = "entries"
    }
}
