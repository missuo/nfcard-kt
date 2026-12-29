package nz.owo.nfcard.nfc.bean

import nz.owo.nfcard.spec.Spec

object CardFormatter {
    fun formatCardInfo(card: Card): String {
        val sb = StringBuilder()
        var first = true
        for (app in card.getApplications()) {
            if (first) first = false
            else sb.append("\n\n")
            formatApplicationInfo(sb, app)
        }
        return sb.toString()
    }

    private fun formatApplicationInfo(sb: StringBuilder, app: Application) {
        val id = app.getProperty(Spec.PROP.ID)
        if (id != null) sb.appendLine(id.toString())

        appendProp(sb, Spec.PROP.SERIAL, app)
        appendProp(sb, Spec.PROP.PARAM, app)
        appendProp(sb, Spec.PROP.VERSION, app)
        appendProp(sb, Spec.PROP.DATE, app)
        appendProp(sb, Spec.PROP.COUNT, app)

        appendBalanceProp(sb, Spec.PROP.TLIMIT, app)
        appendBalanceProp(sb, Spec.PROP.DLIMIT, app)

        formatSpecialBalance(sb, Spec.PROP.ECASH, app)
        formatSpecialBalance(sb, Spec.PROP.BALANCE, app)

        appendBalanceProp(sb, Spec.PROP.OLIMIT, app)

        val logs = app.getProperty(Spec.PROP.TRANSLOG) as? Array<*>
        if (logs != null && logs.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine(Spec.PROP.TRANSLOG.toString())
            for (log in logs) {
                sb.appendLine(log.toString())
            }
        }
    }

    private fun appendProp(sb: StringBuilder, prop: Spec.PROP, app: Application) {
        val value = app.getStringProperty(prop)
        if (value.isNotEmpty()) {
            sb.append(prop.toString()).appendLine(value)
        }
    }

    private fun appendBalanceProp(sb: StringBuilder, prop: Spec.PROP, app: Application) {
        val balance = app.getProperty(prop) as? Float
        if (balance != null && !balance.isNaN()) {
            val cur = app.getProperty(Spec.PROP.CURRENCY)?.toString() ?: ""
            sb.append(prop.toString()).appendLine("${Spec.formatAmount(balance, app.getProperty(Spec.PROP.CURRENCY))} $cur")
        }
    }

    private fun formatSpecialBalance(sb: StringBuilder, prop: Spec.PROP, app: Application) {
        val balance = app.getProperty(prop) as? Float ?: return
        sb.append(prop.toString())
        if (balance.isNaN()) {
            sb.appendLine(Spec.PROP.ACCESS.toString())
        } else {
            val cur = app.getProperty(Spec.PROP.CURRENCY)?.toString() ?: ""
            sb.appendLine("${Spec.formatAmount(balance, app.getProperty(Spec.PROP.CURRENCY))} $cur")
        }
    }
}
