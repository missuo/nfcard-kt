package nz.owo.nfcard.nfc.reader.pboc

import nz.owo.nfcard.nfc.Util
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec

class CityUnion : StandardPboc() {
    private var applicationId: Any = Spec.APP.UNKNOWN

    override fun getApplicationId(): Any = applicationId

    override fun getMainApplicationId(): ByteArray = byteArrayOf(
        0xA0.toByte(), 0x00, 0x00, 0x00, 0x03,
        0x86.toByte(), 0x98.toByte(), 0x07, 0x01
    )

    override fun parseInfo21(app: Application, data: Iso7816.Response, dec: Int, bigEndian: Boolean) {
        if (!data.isOkey() || data.size() < 30) return

        val d = data.getBytes()
        var isBigEndian = bigEndian

        if (d[2] == 0x20.toByte() && d[3] == 0x00.toByte()) {
            applicationId = Spec.APP.SHANGHAIGJ
            isBigEndian = true
        } else if (d[2] == 0x71.toByte() && d[3] == 0x00.toByte()) {
            applicationId = Spec.APP.CHANGANTONG
            isBigEndian = false
        } else {
            applicationId = Spec.getCityUnionCardNameByZipcode(Util.toHexString(d[2], d[3]))
            isBigEndian = false
        }

        if (dec < 1 || dec > 10) {
            app.setProperty(Spec.PROP.SERIAL, Util.toHexString(d, 10, 10))
        } else {
            val sn = Util.toInt(d, 20 - dec, dec)
            val ss = if (isBigEndian) Util.toStringR(sn)
            else String.format("%d", sn.toLong() and 0xFFFFFFFFL)
            app.setProperty(Spec.PROP.SERIAL, ss)
        }

        if (d[9] != 0.toByte())
            app.setProperty(Spec.PROP.VERSION, d[9].toString())

        app.setProperty(
            Spec.PROP.DATE,
            String.format(
                "%02X%02X.%02X.%02X - %02X%02X.%02X.%02X",
                d[20], d[21], d[22], d[23], d[24], d[25], d[26], d[27]
            )
        )
    }
}
