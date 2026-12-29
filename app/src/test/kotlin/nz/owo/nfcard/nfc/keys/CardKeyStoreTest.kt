package nz.owo.nfcard.nfc.keys

import au.id.micolous.metrodroid.key.ClassicKeys
import au.id.micolous.metrodroid.util.ImmutableByteArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The key files come from the test suite of Metrodroid (GPL-3.0). Their keys are made up. */
class CardKeyStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store by lazy { CardKeyStore(folder.root) }

    private fun sample(name: String) = File("../metrodroid/src/jvmTest/resources/keyTests/$name").readBytes()

    @Test
    fun textFile() {
        val text = "\uFEFF# Keys\r\n112233445566\r\n\r\n0BADC0FFEE00 # Bus\n0badc0ffee00\n"
        assertTrue(store.import(text.toByteArray()))
        assertTrue(store.import(text.toByteArray()))
        assertEquals(1, store.count)
        val keys = store.retriever.forClassicStatic()!!
        // The reader tries all of them on every sector
        val all = keys.getAllKeys(ImmutableByteArray.fromHex("12345678")).map { it.key.toHexString() }
        assertTrue(all.toString(), all.containsAll(listOf("112233445566", "0badc0ffee00")))
    }

    @Test
    fun keysOfOneCard() {
        assertTrue(store.import(sample("mifare1.json")))
        val uid = KeyFile.parse(sample("mifare1.json"))!!.uid!!
        assertTrue(store.retriever.forTagID(ImmutableByteArray.fromHex(uid)) is ClassicKeys)
        assertNull(store.retriever.forTagID(ImmutableByteArray.fromHex("00000000")))
        assertNull(store.retriever.forClassicStatic())
    }

    @Test
    fun otherFormats() {
        for (name in listOf("mifareStatic1.json", "mifareNoUID.json", "testkeys.farebotkeys", "keyWithBraces.farebotkeys")) {
            assertTrue(name, store.import(sample(name)))
        }
        assertNotNull(store.retriever.forClassicStatic())
        store.clear()
        assertEquals(0, store.count)
        assertNull(store.retriever.forClassicStatic())
    }

    @Test
    fun filesWithoutKeys() {
        for (data in listOf("", "hello", "{}", "[1]", "A0A1A2A3A4A5\nnot a key", "{\"KeyType\": \"MifareClassic\"}")) {
            assertFalse(data, store.import(data.toByteArray()))
        }
        assertFalse(store.import(sample("invalidMifare1.json")))
        // The ID becomes the name of a file
        val path = sample("mifare1.json").decodeToString().replace(Regex("(\"TagId\"\\s*:\\s*\")[^\"]*"), "$1../../x")
        assertFalse(store.import(path.toByteArray()))
        assertEquals(0, store.count)
    }
}
