package nz.owo.nfcard.nfc.keys

import au.id.micolous.metrodroid.key.CardKeysFileReader
import au.id.micolous.metrodroid.key.CardKeysFromFiles
import au.id.micolous.metrodroid.key.CardKeysRetriever
import java.io.File
import java.security.MessageDigest

/** The MIFARE Classic keys that the user imported, in the app's own [directory]. */
class CardKeyStore(private val directory: File) {
    private val files = object : CardKeysFileReader {
        override fun readFile(fileName: String): String? = File(directory, fileName).takeIf(File::isFile)?.readText()
        override fun listFiles(dir: String): List<String>? = File(directory, dir).list()?.sorted()
    }

    val retriever: CardKeysRetriever = CardKeysFromFiles(files)

    /** The number of key files. */
    val count: Int get() = FOLDERS.sumOf { files.listFiles(it).orEmpty().size }

    /** Returns false if the file has no keys. Importing the same keys again changes nothing. */
    fun import(data: ByteArray): Boolean {
        val keys = KeyFile.parse(data) ?: return false
        val text = keys.json.toString()
        val file = if (keys.uid != null) "$ONE_CARD/${keys.uid}.json" else "$EVERY_CARD/${sha256(text)}.json"
        File(directory, file).apply { parentFile?.mkdirs() }.writeText(text)
        return true
    }

    fun clear() {
        FOLDERS.forEach { File(directory, it).deleteRecursively() }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        // These names are fixed in CardKeysFromFiles
        const val ONE_CARD = "classic"
        const val EVERY_CARD = "static"
        val FOLDERS = listOf(ONE_CARD, EVERY_CARD)
    }
}
