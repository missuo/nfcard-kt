package nz.owo.nfcard.nfc

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.NfcA
import android.nfc.tech.NfcF
import android.nfc.tech.NfcV
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

class NfcManager(private val activity: Activity) {

    private val nfcAdapter: NfcAdapter? = NfcAdapter.getDefaultAdapter(activity)

    private val pendingIntent: PendingIntent = PendingIntent.getActivity(
        activity, 0,
        Intent(activity, activity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_MUTABLE
    )

    private var status: Int = getStatus()

    private val searchLock = Any()
    private var isSearching = false

    fun onPause() {
        nfcAdapter?.disableForegroundDispatch(activity)
    }

    fun onResume() {
        nfcAdapter?.enableForegroundDispatch(activity, pendingIntent, TAGFILTERS, TECHLISTS)
    }

    /**
     * Looks for a FeliCa card for a few seconds, ignoring every other technology.
     *
     * A phone with Suica in its wallet answers as an ordinary ISO 14443 card too, and Android
     * picks that side first. Call [stopFelicaSearch] when done with the tag.
     *
     * @param current the tag found so far. Android does not change what it looks for while it
     * is connected to a tag, so this one is let go first.
     */
    suspend fun findFelica(current: Tag): Tag? {
        val adapter = nfcAdapter ?: return null
        val found = CompletableDeferred<Tag>()
        lateinit var callback: NfcAdapter.ReaderCallback
        // The callback runs on another thread, and must not start again after the search has ended
        fun search(ignored: Tag) = synchronized(searchLock) {
            if (!isSearching) return@synchronized
            adapter.ignore(ignored, IGNORE_MILLIS, null, null)
            adapter.enableReaderMode(
                activity,
                callback,
                NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
                null,
            )
        }
        callback = NfcAdapter.ReaderCallback { tag ->
            if (NfcF::class.java.name in tag.techList) {
                found.complete(tag)
            } else {
                // Android found the other side again before it changed what it looks for
                search(tag)
            }
        }
        synchronized(searchLock) { isSearching = true }
        search(current)
        return withTimeoutOrNull(FELICA_SEARCH_MILLIS) { found.await() }
    }

    fun stopFelicaSearch() = synchronized(searchLock) {
        isSearching = false
        nfcAdapter?.disableReaderMode(activity)
        Unit
    }

    /** Phones use a random 4-byte ID, which starts with 08, and speak ISO-DEP. */
    fun mayBePhone(tag: Tag): Boolean =
        tag.id.size == 4 && tag.id[0] == 0x08.toByte() && IsoDep::class.java.name in tag.techList

    fun updateStatus(): Boolean {
        val sta = getStatus()
        if (sta != status) {
            status = sta
            return true
        }
        return false
    }

    fun getTag(intent: Intent): Tag? {
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        } else {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
        }
    }

    val isSupported: Boolean get() = nfcAdapter != null
    val isEnabled: Boolean get() = nfcAdapter?.isEnabled == true

    private fun getStatus(): Int = when {
        nfcAdapter == null -> -1
        nfcAdapter.isEnabled -> 1
        else -> 0
    }

    companion object {
        private const val FELICA_SEARCH_MILLIS = 3000L
        private const val IGNORE_MILLIS = 500

        // A tag needs one of these
        private val TECHLISTS = listOf(IsoDep::class, NfcF::class, NfcA::class, NfcV::class)
            .map { arrayOf(it.java.name) }.toTypedArray()

        private val TAGFILTERS = arrayOf(
            IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED, "*/*")
        )
    }
}
