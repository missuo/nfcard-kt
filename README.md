# NFCard

A modern Android NFC card reader built with Kotlin and Jetpack Compose.

NFCard reads contactless IC cards using NFC hardware. It can read account validity, offline balance, and transaction logs from transit cards, bank cards, and electronic passports.

## Motivation

I first discovered the original NFCard project about six or seven years ago when I was still a student. I was genuinely excited - it was a beautifully simple app that could clearly display my transit card balance with a clean, minimal interface. I thought it was one of the best utility apps I had ever used.

Years later, I noticed it had been removed from the Google Play Store. When I checked the GitHub repository, I found the codebase was over a decade old and had not been maintained for years. It was still targeting SDK 22 (Android 5.1), and many of its APIs had long been deprecated. Worse, Google Play Store now requires a minimum target SDK far above 22, making it impossible to publish the original app anymore.

I decided to rewrite it from scratch in Kotlin with modern Android SDK and Jetpack Compose, so that this useful little tool can live on. Going forward, I hope to expand support for more transit card systems, especially those used outside of China.

## Tech Stack

| Component | Version / Detail |
|---|---|
| Language | Kotlin 2.5.0 |
| UI | Jetpack Compose (Material 3) with Compose BOM 2026.12.00 |
| Min SDK | 26 (Android 8.0) |
| Target SDK | 37 (Android 17) |
| Compile SDK | 37.2 |
| Build System | Gradle 9.9.4 with Kotlin DSL |
| AGP | 9.5.3 |
| Architecture | Single Activity + Compose |
| Passport Reading | JMRTD 0.8.11, scuba-sc-android 0.1.2 |
| MRZ Scanning | CameraX 1.7.0 + Google ML Kit Text Recognition 16.0.1 |

## Supported Cards

### Transit Cards (ISO 7816 / PBOC)
- Beijing Municipal Card (北京市政交通卡)
- Wuhan City Smart Card (武汉城市一卡通)
- City Union / Interoperable Cards (城市一卡通互联互通)
- T-Union (交通联合卡)
- Shenzhen Tong (深圳通)
- Lingnan Pass (岭南通) **[NEW]**
- Shanghai Card (上海公交卡)
- Changan Tong (长安通)

### Transit Cards (FeliCa)
- Octopus Card, Hong Kong (八达通)
- Shenzhen Tong, FeliCa version (深圳通 FeliCa 版)

### Bank Cards (EMV / PBOC)
- China UnionPay QuickPass Debit (银联闪付借记卡)
- China UnionPay QuickPass Credit (银联闪付信用卡)
- China UnionPay QuickPass Quasi-credit (银联闪付准贷记卡)

### Identity Documents **[NEW]**
- Electronic Passport (e-MRTD / ICAO Doc 9303)
  - BAC / PACE authentication
  - Personal info (name, nationality, date of birth, expiry)
  - Face photo (JPEG / JPEG2000)
  - MRZ camera scanning via ML Kit OCR
  - Offline warning for passports signed with [weak or revoked certificates](https://github.com/hannob/passportcerts)

## What's Changed from the Original

### Complete Rewrite
- **Java → Kotlin**: Entire codebase rewritten in idiomatic Kotlin
- **SDK 22 → SDK 37**: From Android 5.1 era to Android 17, fixing all deprecated API usage
- **XML Views → Jetpack Compose**: Modern declarative UI with Material 3 design
- **AsyncTask → Coroutines**: Card reading uses Kotlin coroutines instead of the deprecated AsyncTask
- **Gradle Groovy → Kotlin DSL**: Build scripts use type-safe Kotlin DSL with version catalogs

### Bug Fixes
- **PR [#33](https://github.com/sinpolib/nfcard/pull/33)**: Fixed `toStringR()` not padding zero when remainder < 10, which caused incorrect serial number display for Shanghai Card
- **PendingIntent crash on Android 12+**: Added `FLAG_MUTABLE` flag
- **NFC Beam removed**: Removed all NFC Beam (Android Beam) code, which was deleted in Android 10
- **ClipboardManager**: Migrated from deprecated `android.text.ClipboardManager` to `android.content.ClipboardManager`
- **System status bar**: Proper light/dark icon handling via `enableEdgeToEdge()`

### New Features
- **Electronic Passport Reading**: Full e-passport support with BAC/PACE authentication, DG1 personal info, DG2 face photo decoding (JPEG + JPEG2000 via JJ2000)
- **MRZ Camera Scanning**: Scan passport MRZ zone with camera using ML Kit OCR to auto-fill document number, date of birth, and expiry date
- **Lingnan Pass Support**: Added dedicated reader for Lingnan Pass (岭南通) transit cards
- **Passport Certificate Check**: Warns offline if the certificate that signed a passport has been revoked or uses a known weak RSA key. It does not prove that a passport is authentic
- **Reading History**: Automatically saves card reading results (up to 50 entries) with card type, serial number, balance, and full details
- **Light / Dark Mode**: Automatic theme switching following system preference
- **Bottom Navigation**: Tab-based navigation (Scan / Passport / History / About)
- **i18n**: Full localization in English, Simplified Chinese (简体中文), and Traditional Chinese (繁體中文) with proper CJK-Latin spacing

## Building

Open the project in Android Studio, or build from the command line with JDK 25 and Android SDK 37.2:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug  # tests and lint
./gradlew :app:assembleDebug                     # installable debug APK
./gradlew :app:assembleRelease                   # unsigned release APK
```

GitHub Actions runs the tests and builds the APK on every push. Pushing a `v*` tag that matches `versionName` publishes a release.

On the [Releases](https://github.com/missuo/nfcard-kt/releases) page, files ending in `-debug.apk` can be installed directly. Files ending in `-unsigned.apk` are smaller, but Android will not install them until you sign them with your own key:

```bash
apksigner sign --ks your-key.jks NFCard-v1.1.0-unsigned.apk
```

## Credits

This project is a Kotlin rewrite of [NFCard](https://github.com/sinpolib/nfcard) originally created by [Sinpo Lib](https://github.com/sinpolib). The passport reading implementation references [AndroidPassportReader](https://github.com/jllarraz/AndroidPassportReader) by jllarraz.

## License

This project is licensed under the GNU General Public License v3.0 - see the [LICENSE](LICENSE) file for details.
