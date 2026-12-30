package nz.owo.nfcard

import android.content.Intent
import android.nfc.Tag
import android.nfc.TagLostException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contactless
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Contactless
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nz.owo.nfcard.history.CardHistoryManager
import nz.owo.nfcard.history.HistoryDetail
import nz.owo.nfcard.history.HistoryEntry
import nz.owo.nfcard.nfc.CardReader
import nz.owo.nfcard.nfc.NfcManager
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.passport.PassportConnectionLostException
import nz.owo.nfcard.passport.PassportData
import nz.owo.nfcard.passport.PassportProgress
import nz.owo.nfcard.passport.PassportReader
import nz.owo.nfcard.spec.Spec
import nz.owo.nfcard.ui.AboutScreen
import nz.owo.nfcard.ui.CardInfoScreen
import nz.owo.nfcard.ui.HistoryDetailScreen
import nz.owo.nfcard.ui.HistoryScreen
import nz.owo.nfcard.ui.MainScreen
import nz.owo.nfcard.ui.PassportScreen
import nz.owo.nfcard.ui.PassportState
import nz.owo.nfcard.ui.icons.AppIcons
import nz.owo.nfcard.ui.theme.NFCardTheme
import nz.owo.nfcard.ui.theme.NFCardThemeDefaults

class MainActivity : ComponentActivity() {

    private lateinit var nfcManager: NfcManager
    private lateinit var historyManager: CardHistoryManager

    private var currentPage by mutableStateOf(Page.SCAN)
    private var card by mutableStateOf<Card?>(null)
    private var isReading by mutableStateOf(false)
    private var cardProgress by mutableStateOf<Float?>(null)
    private var nfcSupported by mutableStateOf(true)
    private var nfcEnabled by mutableStateOf(true)
    private var historyEntries by mutableStateOf<List<HistoryEntry>>(emptyList())
    private var selectedHistoryEntry by mutableStateOf<HistoryEntry?>(null)
    private var selectedHistoryDetail by mutableStateOf<HistoryDetail?>(null)
    private var isLoadingHistoryDetail by mutableStateOf(false)

    // Passport state
    private var passportState by mutableStateOf(PassportState.INPUT)
    private var passportData by mutableStateOf<PassportData?>(null)
    private var passportError by mutableStateOf<String?>(null)
    private var passportProgress by mutableStateOf<PassportProgress?>(null)
    private var canRetryPassport = false
    private var pendingPassportMrz: Triple<String, String, String>? = null

    private enum class Page { SCAN, CARD_INFO, PASSPORT, HISTORY, HISTORY_DETAIL, ABOUT }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        nfcManager = NfcManager(this)
        historyManager = CardHistoryManager(this)
        nfcSupported = nfcManager.isSupported
        nfcEnabled = nfcManager.isEnabled
        refreshHistoryAsync()

        setContent {
            BackHandler(enabled = canGoBack) { goBack() }
            NFCardTheme {
                val ext = NFCardThemeDefaults.extendedColors
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        Column {
                            HorizontalDivider(color = ext.cardBorder, thickness = 1.dp)
                            val navColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            )
                            val scanSelected = currentPage == Page.SCAN || currentPage == Page.CARD_INFO
                            val passportSelected = currentPage == Page.PASSPORT
                            val historySelected = currentPage == Page.HISTORY || currentPage == Page.HISTORY_DETAIL
                            val aboutSelected = currentPage == Page.ABOUT

                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                            ) {
                                NavigationBarItem(
                                    selected = scanSelected,
                                    onClick = { currentPage = Page.SCAN },
                                    icon = {
                                        Icon(
                                            imageVector = if (scanSelected) Icons.Rounded.Contactless else Icons.Outlined.Contactless,
                                            contentDescription = null,
                                        )
                                    },
                                    label = { Text(stringResource(R.string.nav_scan)) },
                                    colors = navColors,
                                )
                                NavigationBarItem(
                                    selected = passportSelected,
                                    onClick = { currentPage = Page.PASSPORT },
                                    icon = {
                                        Icon(
                                            imageVector = if (passportSelected) AppIcons.PassportFilled else AppIcons.PassportOutlined,
                                            contentDescription = null,
                                        )
                                    },
                                    label = { Text(stringResource(R.string.nav_passport)) },
                                    colors = navColors,
                                )
                                NavigationBarItem(
                                    selected = historySelected,
                                    onClick = {
                                        selectedHistoryEntry = null
                                        selectedHistoryDetail = null
                                        currentPage = Page.HISTORY
                                        refreshHistoryAsync()
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (historySelected) Icons.Rounded.History else Icons.Outlined.History,
                                            contentDescription = null,
                                        )
                                    },
                                    label = { Text(stringResource(R.string.nav_history)) },
                                    colors = navColors,
                                )
                                NavigationBarItem(
                                    selected = aboutSelected,
                                    onClick = { currentPage = Page.ABOUT },
                                    icon = {
                                        Icon(
                                            imageVector = if (aboutSelected) Icons.Rounded.Info else Icons.Outlined.Info,
                                            contentDescription = null,
                                        )
                                    },
                                    label = { Text(stringResource(R.string.nav_about)) },
                                    colors = navColors,
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        Crossfade(targetState = currentPage, label = "page") { page ->
                            when (page) {
                                Page.SCAN -> MainScreen(
                                    nfcSupported = nfcSupported,
                                    nfcEnabled = nfcEnabled,
                                )
                                Page.CARD_INFO -> {
                                    card?.let {
                                        CardInfoScreen(
                                            card = it,
                                            onBack = { currentPage = Page.SCAN },
                                        )
                                    }
                                }
                                Page.PASSPORT -> PassportScreen(
                                    state = passportState,
                                    passportData = passportData,
                                    error = passportError,
                                    progress = passportProgress,
                                    onStartScan = { docNum, dob, expiry ->
                                        pendingPassportMrz = Triple(docNum, dob, expiry)
                                        passportState = PassportState.READY
                                        passportData = null
                                        passportError = null
                                    },
                                    onRetry = {
                                        passportState = if (canRetryPassport && pendingPassportMrz != null) {
                                            PassportState.READY
                                        } else {
                                            PassportState.INPUT
                                        }
                                        passportError = null
                                    },
                                    onReset = {
                                        passportState = PassportState.INPUT
                                        passportData = null
                                        passportError = null
                                        pendingPassportMrz = null
                                    },
                                )
                                Page.HISTORY -> HistoryScreen(
                                    entries = historyEntries,
                                    onEntryClick = { entry -> openHistoryEntry(entry) },
                                    onClear = {
                                        lifecycleScope.launch {
                                            withContext(Dispatchers.IO) { historyManager.clear() }
                                            historyEntries = emptyList()
                                        }
                                    },
                                )
                                Page.HISTORY_DETAIL -> {
                                    selectedHistoryEntry?.let { entry ->
                                        HistoryDetailScreen(
                                            entry = entry,
                                            detail = selectedHistoryDetail,
                                            isLoading = isLoadingHistoryDetail,
                                            onBack = {
                                                selectedHistoryEntry = null
                                                selectedHistoryDetail = null
                                                currentPage = Page.HISTORY
                                            },
                                            onDelete = { deleteHistoryEntry(entry) },
                                        )
                                    }
                                }
                                Page.ABOUT -> AboutScreen()
                            }
                        }

                        // Compact card reading indicator (passport screen renders its own progress)
                        if (isReading && passportProgress == null) {
                            Dialog(
                                onDismissRequest = {},
                                properties = DialogProperties(
                                    dismissOnBackPress = false,
                                    dismissOnClickOutside = false,
                                ),
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, ext.cardBorder),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        // Only cards that take long tell how far they are
                                        val progress = cardProgress
                                        if (progress == null) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.5.dp,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        } else {
                                            CircularProgressIndicator(
                                                progress = { progress },
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.5.dp,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(16.dp))
                                        Text(
                                            text = stringResource(R.string.nfc_reading),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        handleIntent(intent)
    }

    private fun refreshHistoryAsync() {
        lifecycleScope.launch {
            historyEntries = withContext(Dispatchers.IO) { historyManager.load() }
        }
    }

    private fun openHistoryEntry(entry: HistoryEntry) {
        selectedHistoryEntry = entry
        selectedHistoryDetail = null
        isLoadingHistoryDetail = true
        currentPage = Page.HISTORY_DETAIL
        lifecycleScope.launch {
            val detail = withContext(Dispatchers.IO) { historyManager.loadDetail(entry) }
            if (selectedHistoryEntry?.id == entry.id) {
                selectedHistoryDetail = detail
                isLoadingHistoryDetail = false
            }
        }
    }

    private fun deleteHistoryEntry(entry: HistoryEntry) {
        lifecycleScope.launch {
            val updated = withContext(Dispatchers.IO) { historyManager.delete(entry.id) }
            historyEntries = updated
            if (selectedHistoryEntry?.id == entry.id) {
                selectedHistoryEntry = null
                selectedHistoryDetail = null
                currentPage = Page.HISTORY
            }
        }
    }

    override fun onPause() {
        super.onPause()
        nfcManager.onPause()
    }

    override fun onResume() {
        super.onResume()
        nfcManager.onResume()
        nfcSupported = nfcManager.isSupported
        nfcEnabled = nfcManager.isEnabled
    }

    private var removalJob: Job? = null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private val canGoBack: Boolean
        get() = when (currentPage) {
            Page.CARD_INFO, Page.HISTORY_DETAIL -> true
            Page.PASSPORT -> passportState != PassportState.INPUT
            else -> false
        }

    private fun goBack() {
        when (currentPage) {
            Page.CARD_INFO -> currentPage = Page.SCAN
            Page.PASSPORT -> {
                passportState = PassportState.INPUT
                passportData = null
                passportError = null
                pendingPassportMrz = null
            }
            Page.HISTORY_DETAIL -> {
                selectedHistoryEntry = null
                selectedHistoryDetail = null
                currentPage = Page.HISTORY
            }
            else -> {}
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && nfcManager.updateStatus()) {
            nfcSupported = nfcManager.isSupported
            nfcEnabled = nfcManager.isEnabled
        }
    }

    private fun handleIntent(intent: Intent) {
        nfcManager.getTag(intent)?.let(::handleTag)
    }

    private fun handleTag(tag: Tag) {
        // Prevent re-entrant reads
        if (isReading) return
        removalJob?.cancel()

        // If waiting for passport scan, handle passport reading
        if (currentPage == Page.PASSPORT && passportState == PassportState.READY) {
            val mrz = pendingPassportMrz ?: return
            isReading = true
            lifecycleScope.launch {
                try {
                    val result = PassportReader.read(tag, mrz.first, mrz.second, mrz.third) { passportProgress = it }
                    passportData = result
                    passportError = null
                    passportState = PassportState.RESULT
                    historyEntries = withContext(Dispatchers.IO) {
                        historyManager.savePassport(result)
                        historyManager.load()
                    }
                } catch (e: Exception) {
                    passportData = null
                    passportError = friendlyPassportError(e)
                    canRetryPassport = e is PassportConnectionLostException
                    passportState = PassportState.RESULT
                }
                passportProgress = null
                isReading = false
                nfcManager.stopSearch()
            }
            return
        }

        // Normal card reading
        isReading = true
        lifecycleScope.launch {
            val (result, present) = if (nfcManager.mayBePhone(tag)) {
                readPhone(tag)
            } else {
                readCard(tag) to tag
            }
            isReading = false
            if (nfcManager.isSearching) removalJob = launch { awaitRemoval(present) }

            if (result.hasReadingException || result.isUnknownCard) {
                card = null
                currentPage = Page.SCAN
                val msg = if (result.hasReadingException)
                    getString(R.string.nfc_error)
                else
                    getString(R.string.nfc_unknown_card)
                android.widget.Toast.makeText(this@MainActivity, msg, android.widget.Toast.LENGTH_SHORT).show()
            } else {
                card = result
                currentPage = Page.CARD_INFO
                historyEntries = withContext(Dispatchers.IO) {
                    historyManager.save(result)
                    historyManager.load()
                }
            }
        }
    }

    /** Leaves reader mode once the card is gone, so that a phone that is still there is not read again. */
    private suspend fun awaitRemoval(tag: Tag?) {
        var present = tag
        while (present != null) {
            val next = nfcManager.awaitRemoval(present)
                ?: nfcManager.findTag(felicaOnly = false, REAPPEAR_MILLIS)
            // The connection can break for a moment although the phone has not moved
            val isSame = next != null && (nfcManager.mayBePhone(next) || next.id.contentEquals(present.id))
            if (next != null && !isSame) {
                removalJob = null
                handleTag(next)
                return
            }
            present = next
        }
        nfcManager.stopSearch()
    }

    private suspend fun readCard(tag: Tag): Card =
        CardReader.readCard(tag) { cardProgress = it }.also { cardProgress = null }

    /**
     * Reads a card in a phone. Looks for FeliCa first: Android has only found the ISO 14443 side,
     * and trying all cards there takes longer than many people hold the phone.
     *
     * @return the card, and the tag that is still connected, if any
     */
    private suspend fun readPhone(tag: Tag): Pair<Card, Tag?> {
        // Reader mode has no effect while the intent with the tag is being delivered
        lifecycle.withResumed { }

        val felica = nfcManager.findTag(felicaOnly = true, FELICA_FIRST_MILLIS, release = tag)
        if (felica != null) {
            val card = readCard(felica)
            if (!card.isUnknownCard) return card to felica
        }

        val other = nfcManager.findTag(felicaOnly = false, RETURN_MILLIS, release = felica)
            ?: return Card().apply { setProperty(Spec.PROP.EXCEPTION, TagLostException()) } to null
        val card = readCard(other)
        // A phone may show a bank card first, although a transit card is also in its wallet
        val isBankCard = card.getApplications().any { it.hasProperty(Spec.PROP.PRIVATE) }
        if (!(card.isUnknownCard || isBankCard) || !nfcManager.mayBePhone(other)) return card to other

        nfcManager.findTag(felicaOnly = true, FELICA_AGAIN_MILLIS, release = other)?.let { found ->
            val second = readCard(found)
            return (if (second.isUnknownCard) card else second) to found
        }
        return card to nfcManager.findTag(felicaOnly = false, STILL_THERE_MILLIS)
    }

    private fun friendlyPassportError(e: Exception): String {
        val msg = e.message?.lowercase() ?: ""
        return when {
            e is PassportConnectionLostException -> getString(R.string.passport_error_tag_lost)
            e is IllegalArgumentException -> getString(R.string.passport_error_not_passport)
            "bac" in msg || "authentication" in msg || "6982" in msg || "security" in msg ->
                getString(R.string.passport_error_auth)
            "tag was lost" in msg || "transceive" in msg ->
                getString(R.string.passport_error_tag_lost)
            else -> getString(R.string.passport_error_generic)
        }
    }

    private companion object {
        const val FELICA_FIRST_MILLIS = 800L

        /** Time to put the phone back, if it was taken away too early. */
        const val RETURN_MILLIS = 2000L
        const val FELICA_AGAIN_MILLIS = 2000L
        const val STILL_THERE_MILLIS = 500L

        /** Shorter than anyone takes to lift the phone and put it back. */
        const val REAPPEAR_MILLIS = 300L
    }
}
