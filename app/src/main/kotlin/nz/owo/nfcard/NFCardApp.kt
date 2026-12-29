package nz.owo.nfcard

import android.app.Application
import java.io.InputStream

class NFCardApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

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
