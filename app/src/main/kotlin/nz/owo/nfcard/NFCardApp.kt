package nz.owo.nfcard

import android.app.Application
import nz.owo.nfcard.nfc.keys.CardKeyStore
import nz.owo.nfcard.nfc.reader.metrodroid.TransitConverter
import java.io.File
import java.io.InputStream
import kotlin.concurrent.thread

class NFCardApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        // The list of all cards takes a moment to load, and the history needs it for the pictures
        thread(isDaemon = true) { TransitConverter.find("") }
    }

    /** Lives in the app's private files. */
    val cardKeys by lazy { CardKeyStore(File(filesDir, "card_keys")) }

    companion object {
        private lateinit var instance: NFCardApp

        fun getString(resId: Int): String = instance.getString(resId)

        fun openAsset(name: String): InputStream = instance.assets.open(name)

        fun loadRawResource(resId: Int): ByteArray? {
            var inputStream: InputStream? = null
            return try {
                inputStream = instance.resources.openRawResource(resId)
                val len = inputStream.available()
                val raw = ByteArray(len)
                var offset = 0
                while (offset < raw.size) {
                    val n = inputStream.read(raw, offset, raw.size - offset)
                    if (n < 0) break
                    offset += n
                }
                raw
            } catch (e: Throwable) {
                null
            } finally {
                try {
                    inputStream?.close()
                } catch (_: Throwable) {
                }
            }
        }
    }
}
