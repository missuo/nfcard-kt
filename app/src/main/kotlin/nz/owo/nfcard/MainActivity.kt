package nz.owo.nfcard

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import nz.owo.nfcard.history.CardHistoryManager
import nz.owo.nfcard.history.HistoryEntry
import nz.owo.nfcard.nfc.CardReader
import nz.owo.nfcard.nfc.NfcManager
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.passport.PassportConnectionLostException
import nz.owo.nfcard.passport.PassportData
import nz.owo.nfcard.passport.PassportProgress
import nz.owo.nfcard.passport.PassportReader
import nz.owo.nfcard.ui.AboutScreen
import nz.owo.nfcard.ui.CardInfoScreen
import nz.owo.nfcard.ui.HistoryDetailScreen
import nz.owo.nfcard.ui.HistoryScreen
import nz.owo.nfcard.ui.MainScreen
import nz.owo.nfcard.ui.PassportScreen
import nz.owo.nfcard.ui.PassportState
import nz.owo.nfcard.ui.theme.NFCardTheme

class MainActivity : ComponentActivity() {

    private lateinit var nfcManager: NfcManager
    private lateinit var historyManager: CardHistoryManager

    private var currentPage by mutableStateOf(Page.SCAN)
    private var card by mutableStateOf<Card?>(null)
    private var isReading by mutableStateOf(false)
    private var nfcSupported by mutableStateOf(true)
    private var nfcEnabled by mutableStateOf(true)
    private var historyEntries by mutableStateOf<List<HistoryEntry>>(emptyList())
    private var selectedHistoryEntry by mutableStateOf<HistoryEntry?>(null)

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
        historyEntries = historyManager.load()

        setContent {
            BackHandler(enabled = canGoBack) { goBack() }
            NFCardTheme {
                Scaffold(
                    bottomBar = {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onBackground,
                            unselectedTextColor = MaterialTheme.colorScheme.onBackground,
                            indicatorColor = MaterialTheme.colorScheme.surfaceContainer,
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            NavigationBarItem(
                                selected = currentPage == Page.SCAN || currentPage == Page.CARD_INFO,
                                onClick = { currentPage = Page.SCAN },
                                icon = { Icon(Icons.Default.Nfc, contentDescription = null) },
                                label = { Text(stringResource(R.string.nav_scan)) },
                                colors = navColors,
                            )
                            NavigationBarItem(
                                selected = currentPage == Page.PASSPORT,
                                onClick = {
                                    currentPage = Page.PASSPORT
                                    if (passportState == PassportState.RESULT) {
                                        // Keep showing result
                                    }
                                },
                                icon = { Icon(Icons.AutoMirrored.Filled.Article, contentDescription = null) },
                                label = { Text(stringResource(R.string.nav_passport)) },
                                colors = navColors,
                            )
                            NavigationBarItem(
                                selected = currentPage == Page.HISTORY || currentPage == Page.HISTORY_DETAIL,
                                onClick = {
                                    historyEntries = historyManager.load()
                                    selectedHistoryEntry = null
                                    currentPage = Page.HISTORY
                                },
                                icon = { Icon(Icons.Default.History, contentDescription = null) },
                                label = { Text(stringResource(R.string.nav_history)) },
                                colors = navColors,
                            )
                            NavigationBarItem(
                                selected = currentPage == Page.ABOUT,
                                onClick = { currentPage = Page.ABOUT },
                                icon = { Icon(Icons.Default.Info, contentDescription = null) },
                                label = { Text(stringResource(R.string.nav_about)) },
                                colors = navColors,
                            )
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
                                    card?.let { CardInfoScreen(it) }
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
                                        // After a lost connection, scan again without retyping the MRZ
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
                                    onEntryClick = { entry ->
                                        selectedHistoryEntry = entry
                                        currentPage = Page.HISTORY_DETAIL
                                    },
                                    onClear = {
                                        historyManager.clear()
                                        historyEntries = emptyList()
                                    },
                                )
                                Page.HISTORY_DETAIL -> {
                                    selectedHistoryEntry?.let { HistoryDetailScreen(it) }
                                }
                                Page.ABOUT -> AboutScreen()
                            }
                        }

                        // The passport screen shows its own progress
                        if (isReading && passportProgress == null) {
                            Dialog(
                                onDismissRequest = {},
                                properties = DialogProperties(
                                    dismissOnBackPress = false,
                                    dismissOnClickOutside = false,
                                ),
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }

        handleIntent(intent)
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
        val tag = nfcManager.getTag(intent) ?: return

        // Prevent re-entrant reads
        if (isReading) return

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
                } catch (e: Exception) {
                    passportData = null
                    passportError = friendlyPassportError(e)
                    canRetryPassport = e is PassportConnectionLostException
                    passportState = PassportState.RESULT
                }
                passportProgress = null
                isReading = false
            }
            return
        }

        // Normal card reading
        isReading = true
        lifecycleScope.launch {
            val result = CardReader.readCard(tag)
            isReading = false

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
                historyManager.save(result)
                historyEntries = historyManager.load()
            }
        }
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
}
