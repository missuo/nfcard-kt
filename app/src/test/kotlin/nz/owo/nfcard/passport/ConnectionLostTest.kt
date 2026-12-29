package nz.owo.nfcard.passport

import net.sf.scuba.smartcards.CardServiceException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ConnectionLostTest {

    private val linkError = CardServiceException("Could not tranceive APDU", IOException("Tag was lost."))

    @Test
    fun recognizesLinkErrors() {
        assertTrue(linkError.isConnectionLost())
        assertTrue(IOException("Reading 223 bytes failed", linkError).isConnectionLost())
        assertTrue(PassportConnectionLostException(linkError).isConnectionLost())
    }

    @Test
    fun ignoresMissingAndMalformedFiles() {
        assertFalse(CardServiceException("File not found", 0x6A82).isConnectionLost())
        assertFalse(IOException("Unexpected end of file").isConnectionLost())
    }
}
