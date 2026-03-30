package nz.owo.nfcard.nfc.bean

import nz.owo.nfcard.spec.Spec

class Card : Application() {
    private val applications = LinkedHashMap<Any, Application>(2)

    val readingException: Exception?
        get() = getProperty(Spec.PROP.EXCEPTION) as? Exception

    val hasReadingException: Boolean
        get() = hasProperty(Spec.PROP.EXCEPTION)

    val isUnknownCard: Boolean
        get() = applications.isEmpty()

    val applicationCount: Int
        get() = applications.size

    fun getApplications(): Collection<Application> = applications.values

    fun addApplication(app: Application?) {
        if (app != null) {
            val id = app.getProperty(Spec.PROP.ID)
            if (id != null && !applications.containsKey(id)) {
                applications[id] = app
            }
        }
    }

    fun toPlainText(): String = CardFormatter.formatCardInfo(this)

    companion object {
        val EMPTY = Card()
    }
}
