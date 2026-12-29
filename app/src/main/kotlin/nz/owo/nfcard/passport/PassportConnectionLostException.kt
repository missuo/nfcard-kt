package nz.owo.nfcard.passport

import net.sf.scuba.smartcards.CardServiceException
import java.io.IOException

/** The passport moved out of range before everything was read. */
class PassportConnectionLostException(cause: Throwable) : IOException("Passport connection lost", cause)

/**
 * True if the NFC link itself failed. The card service then wraps the [IOException] from the NFC
 * stack, unlike for a missing file, where the chip answers with an error status.
 */
internal fun Throwable.isConnectionLost(): Boolean =
    generateSequence(this) { it.cause }.take(10).any {
        it is PassportConnectionLostException || (it is CardServiceException && it.cause is IOException)
    }
