package au.id.micolous.metrodroid.util

import java.util.UUID

/** NFCard works offline, so nothing is sent. Metrodroid uses this only to ask a server for the keys of TFI Leap cards. */
private object NoNetwork : NetworkHelper {
    override fun sendPostRequest(urlString: String, request: ByteArray): ByteArray? = null
    override fun randomUUID(): String = UUID.randomUUID().toString()
}

actual var networkHelper: NetworkHelper = NoNetwork
