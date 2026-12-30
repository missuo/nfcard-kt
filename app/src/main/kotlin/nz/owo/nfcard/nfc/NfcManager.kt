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
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class NfcManager(private val activity: Activity) {

    private val nfcAdapter: NfcAdapter? = NfcAdapter.getDefaultAdapter(activity)

    private val pendingIntent: PendingIntent = PendingIntent.getActivity(
        activity, 0,
        Intent(activity, activity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_MUTABLE
    )

    private var status: Int = getStatus()

    private val found = Channel<Tag>(Channel.CONFLATED)

    @Volatile
    private var felicaOnly = false

    /** Whether reader mode is on. */
    @Volatile
    var isSearching = false
        private set

    // Runs on another thread
    private val readerCallback = NfcAdapter.ReaderCallback { tag ->
        when {
            !isSearching -> Unit
            // Android found the other side of the phone before it changed what it looks for
            felicaOnly && NfcF::class.java.name !in tag.techList -> release(tag)
            else -> found.trySend(tag)
        }
    }

    fun onPause() {
        nfcAdapter?.disableForegroundDispatch(activity)
    }

    fun onResume() {
        nfcAdapter?.enableForegroundDispatch(activity, pendingIntent, TAGFILTERS, TECHLISTS)
    }

    /**
     * Waits for a tag in reader mode, where the app chooses what Android looks for. A phone with
     * Suica in its wallet answers as an ordinary ISO 14443 card too, and Android picks that side
     * first unless it looks for nothing but FeliCa.
     *
     * Reader mode stays on afterwards, until [stopSearch].
     *
     * @param release a tag that is still connected. Android puts off changing what it looks for
     * while it is connected to a tag, so this one is let go.
     */
    suspend fun findTag(felicaOnly: Boolean, millis: Long, release: Tag? = null): Tag? {
        val adapter = nfcAdapter ?: return null
        this.felicaOnly = felicaOnly
        isSearching = true
        found.tryReceive()
        val technologies = if (felicaOnly) NfcAdapter.FLAG_READER_NFC_F else ALL_TECHNOLOGIES
        // No sound, as Android has already played one for the first side of the phone
        val flags = technologies or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK or NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
        adapter.enableReaderMode(activity, readerCallback, flags, null)
        release?.let(::release)
        return withTimeoutOrNull(millis) { found.receive() }
    }

    /**
     * Waits until [tag] has been taken away. Without this, Android would find a phone that is
     * still there again and again, each time with another ID.
     *
     * @return the next tag, if it was already found
     */
    suspend fun awaitRemoval(tag: Tag): Tag? = withContext(Dispatchers.IO) {
        val tech = IsoDep.get(tag) ?: NfcF.get(tag) ?: NfcA.get(tag) ?: NfcV.get(tag)
        try {
            tech?.connect()
            while (tech?.isConnected == true) {
                found.tryReceive().getOrNull()?.let { return@withContext it }
                delay(PRESENCE_MILLIS)
            }
        } catch (_: IOException) {
            // Already gone
        } finally {
            try { tech?.close() } catch (_: IOException) {}
        }
        found.tryReceive().getOrNull()
    }

    fun stopSearch() {
        if (!isSearching) return
        isSearching = false
        nfcAdapter?.disableReaderMode(activity)
    }

    private fun release(tag: Tag) {
        nfcAdapter?.ignore(tag, 0, null, null)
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
        private const val PRESENCE_MILLIS = 100L

        private const val ALL_TECHNOLOGIES = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V

        // A tag needs one of these
        private val TECHLISTS = listOf(IsoDep::class, NfcF::class, NfcA::class, NfcV::class)
            .map { arrayOf(it.java.name) }.toTypedArray()

        private val TAGFILTERS = arrayOf(
            IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED, "*/*")
        )
    }
}
