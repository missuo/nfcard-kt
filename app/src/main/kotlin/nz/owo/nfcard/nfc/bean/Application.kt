package nz.owo.nfcard.nfc.bean

import android.util.SparseArray
import nz.owo.nfcard.spec.Spec

open class Application {
    private val properties = SparseArray<Any>()

    fun setProperty(prop: Spec.PROP, value: Any) {
        properties.put(prop.ordinal, value)
    }

    fun getProperty(prop: Spec.PROP): Any? = properties.get(prop.ordinal)

    fun hasProperty(prop: Spec.PROP): Boolean = getProperty(prop) != null

    fun getStringProperty(prop: Spec.PROP): String {
        val v = getProperty(prop)
        return v?.toString() ?: ""
    }

    fun getFloatProperty(prop: Spec.PROP): Float {
        val v = getProperty(prop) ?: return Float.NaN
        if (v is Float) return v
        return v.toString().toFloat()
    }
}
