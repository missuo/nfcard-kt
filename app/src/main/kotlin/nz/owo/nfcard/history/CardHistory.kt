package nz.owo.nfcard.history

import android.content.Context
import android.content.SharedPreferences
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.spec.Spec
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistoryEntry(
    val timestamp: Long,
    val cardType: String,
    val serial: String,
    val balance: String,
    val plainText: String,
) {
    val formattedTime: String
        get() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
}

class CardHistoryManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("card_history", Context.MODE_PRIVATE)

    fun save(card: Card) {
        val apps = card.getApplications()
        if (apps.isEmpty()) return

        val app = apps.first()
        val cardType = app.getProperty(Spec.PROP.ID)?.toString() ?: ""

        // Skip bank cards from history for privacy
        val id = app.getProperty(Spec.PROP.ID)
        if (id == Spec.APP.DEBIT || id == Spec.APP.CREDIT || id == Spec.APP.QCREDIT) return
        val serial = app.getStringProperty(Spec.PROP.SERIAL)
        val balance = run {
            val b = app.getProperty(Spec.PROP.BALANCE) as? Float
            if (b != null && !b.isNaN()) {
                val cur = app.getProperty(Spec.PROP.CURRENCY)?.toString() ?: ""
                String.format("%.2f %s", b, cur)
            } else {
                val ec = app.getProperty(Spec.PROP.ECASH) as? Float
                if (ec != null && !ec.isNaN()) {
                    val cur = app.getProperty(Spec.PROP.CURRENCY)?.toString() ?: ""
                    String.format("%.2f %s", ec, cur)
                } else ""
            }
        }

        val entry = HistoryEntry(
            timestamp = System.currentTimeMillis(),
            cardType = cardType,
            serial = serial,
            balance = balance,
            plainText = card.toPlainText(),
        )

        val list = load().toMutableList()
        list.add(0, entry)
        // Keep max 50 entries
        while (list.size > 50) list.removeAt(list.size - 1)

        val arr = JSONArray()
        for (e in list) {
            arr.put(JSONObject().apply {
                put("t", e.timestamp)
                put("type", e.cardType)
                put("serial", e.serial)
                put("balance", e.balance)
                put("text", e.plainText)
            })
        }
        prefs.edit().putString("entries", arr.toString()).apply()
    }

    fun load(): List<HistoryEntry> {
        val json = prefs.getString("entries", null) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            val result = mutableListOf<HistoryEntry>()
            for (i in 0 until arr.length()) {
                try {
                    val obj = arr.getJSONObject(i)
                    result.add(
                        HistoryEntry(
                            timestamp = obj.getLong("t"),
                            cardType = obj.optString("type", ""),
                            serial = obj.optString("serial", ""),
                            balance = obj.optString("balance", ""),
                            plainText = obj.optString("text", ""),
                        )
                    )
                } catch (_: Exception) {
                    // Skip malformed entry, don't lose the rest
                }
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun clear() {
        prefs.edit().remove("entries").apply()
    }
}
