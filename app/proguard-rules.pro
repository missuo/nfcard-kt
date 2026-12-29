# NFC card reader classes use reflection for instantiation
-keep class nz.owo.nfcard.nfc.reader.pboc.** { *; }

# JMRTD / passport reading
-keep class org.jmrtd.** { *; }
-keep class net.sf.scuba.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn org.ejbca.**
