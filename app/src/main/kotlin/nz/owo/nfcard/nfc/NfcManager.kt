package nz.owo.nfcard.nfc

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.NfcF
import android.os.Build

class NfcManager(private val activity: Activity) {

    private val nfcAdapter: NfcAdapter? = NfcAdapter.getDefaultAdapter(activity)

    private val pendingIntent: PendingIntent = PendingIntent.getActivity(
        activity, 0,
        Intent(activity, activity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_MUTABLE
    )

    private var status: Int = getStatus()

    fun onPause() {
        nfcAdapter?.disableForegroundDispatch(activity)
    }

    fun onResume() {
        nfcAdapter?.enableForegroundDispatch(activity, pendingIntent, TAGFILTERS, TECHLISTS)
    }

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
        private val TECHLISTS = arrayOf(
            arrayOf(IsoDep::class.java.name),
            arrayOf(NfcF::class.java.name)
        )

        private val TAGFILTERS = arrayOf(
            IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED, "*/*")
        )
    }
}
