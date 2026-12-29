# NFCard

An NFC card reader for Android, built with Kotlin and Jetpack Compose.

NFCard reads transit cards, prepaid cards, bank cards and electronic passports with your phone's NFC reader. It shows the balance, validity and recent transactions stored on the card. Everything is read and checked on the phone.

- [Supported cards](#supported-cards)
- [Features](#features)
- [Download](#download)
- [Building](#building)

## Supported Cards

**Status:** ✅ confirmed with physical cards, here or in the original NFCard · 🧪 checked only against card dumps and test data from other projects

If you have a 🧪 card, please [open an issue](https://github.com/missuo/nfcard-kt/issues) and say whether it works.

### Mainland China and Hong Kong

| Card | Type | What is read | Status |
|---|---|---|---|
| Octopus (八达通), Hong Kong | FeliCa | Balance | ✅ |
| Shenzhen Tong (深圳通) | ISO 7816 | Balance, validity, transactions | ✅ |
| Shenzhen Tong (深圳通), older version | FeliCa | Balance | ✅ |
| Shanghai Card (上海公交卡) | ISO 7816 | Balance, validity, transactions | ✅ |
| Beijing Municipal Card (北京市政交通卡) | ISO 7816 | Balance, validity, transactions | ✅ |
| Wuhan City Smart Card (武汉城市一卡通) | ISO 7816 | Balance, validity, transactions | ✅ |
| Chang'an Tong (长安通), Xi'an | ISO 7816 | Balance, validity, transactions | ✅ |
| Lingnan Pass (岭南通), Guangdong | ISO 7816 | Balance, validity, transactions | ✅ |
| T-Union (交通联合), purse and e-cash | ISO 7816 | Balance, validity, transactions | ✅ |
| City Union (城市一卡通互联互通), other cities | ISO 7816 | Balance, validity, transactions | ✅ |

### Japan

| Card | Type | What is read | Status |
|---|---|---|---|
| Suica, ICOCA | FeliCa | Balance, last 20 records with station names | ✅ |
| PASMO | FeliCa | Balance, last 20 records with station names | 🧪 |
| Kitaca, TOICA, manaca, PiTaPa, SUGOCA, nimoca, Hayakaken | FeliCa | Balance, last 20 records (same format as Suica) | 🧪 |
| Rakuten Edy | FeliCa | Balance, last 6 records | 🧪 |
| nanaco | FeliCa | Balance, last 5 records | 🧪 |
| WAON | FeliCa | Balance, last 3 records | 🧪 |

### South Korea

| Card | Type | What is read | Status |
|---|---|---|---|
| T-money | ISO 7816 | Balance, validity, records | ✅ |
| Cashbee | ISO 7816 | Balance, validity, records | 🧪 |
| MOIBA | ISO 7816 | Balance, validity, records | 🧪 |
| EB Card | ISO 7816 | Balance, validity, records | 🧪 |
| K-Cash | ISO 7816 | Balance, validity, records | 🧪 |
| Hyundai Card (transit purse) | ISO 7816 | Balance, validity, records | 🧪 |

### Singapore

| Card | Type | What is read | Status |
|---|---|---|---|
| EZ-Link, NETS FlashPay, other CEPAS cards | CEPAS | Balance, validity, records with station names | 🧪 |

### Rest of the World

These cards are read with code from [Metrodroid](https://github.com/metrodroid/metrodroid). All of them are 🧪.

What is read depends on the card: usually the balance, tickets and recent trips, with station names where Metrodroid has them. 🔑 marks MIFARE Classic cards that [need a key](#mifare-classic-keys). *Number only* means that everything else on the card is locked.

| Country or region | Cards |
|---|---|
| Australia | Opal (Sydney), Manly Fast Ferry (Sydney) 🔑, Go card (Brisbane) 🔑, metroCARD (Adelaide, no balance), MyWay (Canberra) 🔑, SmartRider (Western Australia) 🔑, Myki (Victoria, *number only*) |
| New Zealand | Snapper (Wellington), BUSIT (Waikato), SmartRide (Rotorua), GoCard (Otago) 🔑, Metrocard (Christchurch, before 2016) 🔑, AT HOP (Auckland, *number only*) |
| United States | Clipper (San Francisco), ORCA (Seattle), Ventra single-ride tickets (Chicago), CharlieCard (Boston) 🔑, Go-To card (Minneapolis) 🔑, Metro Q (Houston) 🔑, Transit Access Pass (Los Angeles) 🔑, HOLO (Oʻahu, *number only*), Hop Fastpass (Portland, *number only*), SunRail SunCard (Orlando, *number only*) |
| Canada | Compass single-ride tickets (Vancouver), Opus (Québec), PRESTO (Ontario, *number only*) |
| Brazil, Chile | Bilhete Único (São Paulo) 🔑, bip! (Santiago) 🔑 |
| United Kingdom, Ireland | Oyster, first generation only (London) 🔑. Leap (Ireland) is recognised but not read, because its keys must be fetched from a server |
| France | Navigo (Paris), Envibus (Sophia Antipolis), KorriGo (Brittany), OùRA (Grenoble), Pass Pass (Hauts-de-France), Pastel (Toulouse), TaM (Montpellier), TransGironde, Selecta vending machines |
| Belgium, Netherlands | Mobib (Brussels), OV-chipkaart 🔑, OV-chipkaart single-use |
| Germany, Switzerland | Intercard, MagnaCarta, TPF card (Fribourg, *number only*) |
| Italy, Spain, Portugal | Venezia Unica (Venice), Carta Mobile (Pisa), RicaricaMi (Milan) 🔑, Bonobús (Cádiz) 🔑, Lisboa Viva (Lisbon) |
| Denmark, Sweden | Rejsekort 🔑, SLaccess (Stockholm) 🔑, Västtrafikkortet (Gothenburg) 🔑 |
| Finland, Estonia | HSL (Helsinki), Tampere Travelcard, Waltti, Tartu Bus (*number only*) |
| Poland, Ukraine | Warszawska Karta Miejska (Warsaw, *number only*) 🔑, Kyiv Metro (before 2016, trips only) 🔑, Kyiv digital (*number only*) |
| Russia | Troika 🔑 and its paper tickets, Strelka (Moscow, *number only*) 🔑, Podorozhnik (Saint Petersburg) 🔑, Zolotaya Korona 🔑. Cards from Barnaul, Izhevsk, Kazan, Kirov, Krasnodar, Nizhny Novgorod, Omsk, Orenburg, Penza, Samara, Vladimir, Yaroslavl, Yekaterinburg and Yoshkar-Ola 🔑 |
| Crimea | Trolleybus card 🔑, Parus school card 🔑 |
| Georgia | Metromoney (Tbilisi) 🔑 |
| Türkiye, Israel | IstanbulKart (*number only*), Rav-Kav |
| United Arab Emirates | Hafilat (Abu Dhabi, no balance), Nol (Dubai, *number only*) |
| South Africa | Gautrain (Gauteng) 🔑 |
| Indonesia | Kartu Multi Trip, newer FeliCa cards (Jakarta), Jelajah MRT card (Jakarta) |
| Malaysia | Touch 'n Go 🔑, KomuterLink 🔑 |
| Taiwan | EasyCard (悠遊卡) 🔑 |
| Not transit | NDEF tags, Amiibo, Cifial hotel keys |

### Bank Cards

| Card | Type | What is read | Status |
|---|---|---|---|
| UnionPay QuickPass debit (银联闪付借记卡) | PBOC | E-cash balance and transactions | ✅ |
| UnionPay QuickPass credit (银联闪付信用卡) | PBOC | E-cash balance and transactions | ✅ |
| UnionPay QuickPass quasi-credit (银联闪付准贷记卡) | PBOC | E-cash balance and transactions | ✅ |
| Other contactless cards, such as Visa and Mastercard | EMV | Last 4 digits, expiry date, stored transactions | 🧪 |

### Electronic Passports

Passports that follow ICAO Doc 9303, unlocked with BAC or PACE. NFCard needs the passport number, date of birth and expiry date; type them in or scan them with the camera.

| Data | Source |
|---|---|
| Name, nationality, passport number, date of birth, sex, expiry date | DG1 |
| Photo (JPEG or JPEG 2000) | DG2 |
| Signature image | DG7 |
| Full name, place of birth, address and other personal details | DG11, if present |
| Issuing authority and date of issue | DG12, if present |
| Extra details from the issuing country, emergency contact | DG13 and DG16, if present |
| Signing certificate | EF.SOD |

### MIFARE Classic Keys

Cards marked 🔑 can be read only with their secret keys. NFCard does not include or find keys. If you have the keys of your card, import them under **About → MIFARE Classic Keys**:

- Metrodroid JSON files, for one card or for all cards
- Raw key files (`.farebotkeys`)
- Text files with one key of 12 hexadecimal digits in each line, as in MIFARE Classic Tool

The keys stay in the app's private storage. Your phone also needs an NFC chip that supports MIFARE Classic, which many phones lack.

### Limits

- Cards that are fully locked, such as current Oyster cards, cannot be read by any app without the operator's keys.
- Japanese station names come from a table that lacks some newer stations. Those are shown as the code stored on the card.
- To read a card in a phone, open it in the wallet app first and hold the phones together for a few seconds.
- The card's own balance is shown. It can differ from an account kept online.

## Features

- **Passport certificate check**: warns offline if the certificate that signed a passport has been revoked or uses a [known weak RSA key](https://github.com/hannob/passportcerts). It does not prove that a passport is authentic
- **Encrypted history**: keeps the last 50 transit card and passport readings on the phone, encrypted with a key in the Android Keystore. Passport entries include the personal details and photo. Bank cards, locked cards and NDEF tags are never saved. You can delete one entry or all of them
- **MRZ camera scan**: fills in the passport details with on-device text recognition
- **Light and dark mode**, and a themed icon on Android 13 and later
- **Languages**: English, Simplified Chinese (简体中文) and Traditional Chinese (繁體中文)

## Download

Get the latest version from [Releases](https://github.com/missuo/nfcard-kt/releases). NFCard needs Android 8.0 or later and a phone with NFC.

- `-debug.apk` can be installed directly.
- `-unsigned.apk` is smaller, but Android will not install it until you sign it with your own key:

```bash
apksigner sign --ks your-key.jks NFCard-v1.2.1-unsigned.apk
```

## Motivation

I first discovered the original NFCard project about six or seven years ago when I was still a student. I was genuinely excited - it was a beautifully simple app that could clearly display my transit card balance with a clean, minimal interface. I thought it was one of the best utility apps I had ever used.

Years later, I noticed it had been removed from the Google Play Store. When I checked the GitHub repository, I found the codebase was over a decade old and had not been maintained for years. It was still targeting SDK 22 (Android 5.1), and many of its APIs had long been deprecated. Worse, Google Play Store now requires a minimum target SDK far above 22, making it impossible to publish the original app anymore.

I decided to rewrite it from scratch in Kotlin with modern Android SDK and Jetpack Compose, so that this useful little tool can live on. It now also reads transit cards from more than 30 countries.

## What's Changed from the Original

### Complete Rewrite
- **Java → Kotlin**: Entire codebase rewritten in idiomatic Kotlin
- **SDK 22 → SDK 37**: From Android 5.1 era to Android 17, fixing all deprecated API usage
- **XML Views → Jetpack Compose**: Modern declarative UI with Material 3 design
- **AsyncTask → Coroutines**: Card reading uses Kotlin coroutines instead of the deprecated AsyncTask
- **Gradle Groovy → Kotlin DSL**: Build scripts use type-safe Kotlin DSL with version catalogs

### Bug Fixes
- **PR [#33](https://github.com/sinpolib/nfcard/pull/33)**: Fixed `toStringR()` not padding zero when remainder < 10, which caused incorrect serial number display for Shanghai Card
- **Octopus balance**: Fixed the balance showing HK$15 too much, because Octopus changed the stored offset in 2017
- **PendingIntent crash on Android 12+**: Added `FLAG_MUTABLE` flag
- **NFC Beam removed**: Removed all NFC Beam (Android Beam) code, which was deleted in Android 10
- **ClipboardManager**: Migrated from deprecated `android.text.ClipboardManager` to `android.content.ClipboardManager`
- **System status bar**: Proper light/dark icon handling via `enableEdgeToEdge()`

## Building

Open the project in Android Studio, or build from the command line with JDK 25 and Android SDK 37.2:

```bash
./gradlew :metrodroid:jvmTest :app:testDebugUnitTest :app:lintDebug  # tests and lint
./gradlew :app:assembleDebug                                         # installable debug APK
./gradlew :app:assembleRelease                                       # unsigned release APK
```

The `metrodroid` module holds the card readers and station tables from Metrodroid, with small changes so that it builds without Android. Its strings are in `metrodroid/strings`; run `metrodroid/tools/generate_strings.py` after changing them.

GitHub Actions runs the tests and builds the APK on every push. Pushing a `v*` tag that matches `versionName` publishes a release.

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

## Credits

NFCard is a Kotlin rewrite of the original [NFCard](https://github.com/sinpolib/nfcard) by Sinpo Lib (GPL-3.0).

Projects it is based on or refers to:

- [CoreExtendedNFC](https://github.com/Lakr233/CoreExtendedNFC) by @Lakr233: readers for Japan and South Korea ([MIT](licenses/CoreExtendedNFC-MIT.txt))
- [Metrodroid](https://github.com/metrodroid/metrodroid): the `metrodroid` module, which reads most cards outside of China, Japan and South Korea, with its station tables, card pictures and tests; also Japanese station names and card issuers, and the current Octopus offset ([GPL-3.0-or-later](metrodroid/COPYING), [sources of the station data](metrodroid/STATION_DATA_NOTICES.txt))
- [FareBot](https://github.com/codebutler/farebot): Suica, PASMO and ICOCA test data (GPL-3.0)
- [Wikimedia Commons](https://commons.wikimedia.org/) and Wikipedia: most of the card logos. The others come from the issuers' own sites and apps
- [AndroidPassportReader](https://github.com/jllarraz/AndroidPassportReader) by jllarraz: reference for passport reading
- [passportcerts](https://github.com/hannob/passportcerts) by Hanno Böck: research and data on weak passport certificates
- [ICAO](https://pkddownload1.icao.int/CRLs/CHN.crl): list of revoked Chinese passport certificates

Libraries:

- [JMRTD](https://jmrtd.org) and [SCUBA](https://scuba.sourceforge.net): passport protocols (LGPL-3.0-or-later)
- [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) and [kotlinx-datetime](https://github.com/Kotlin/kotlinx-datetime): card data and dates (Apache-2.0)
- [Bouncy Castle](https://www.bouncycastle.org): cryptography (Bouncy Castle Licence)
- JJ2000: JPEG 2000 photos (JJ2000 license)
- [JNBIS](https://github.com/mhshams/jnbis): WSQ images (Apache-2.0)
- [Jetpack Compose, CameraX](https://developer.android.com/jetpack) and [Material Icons](https://fonts.google.com/icons): interface and camera (Apache-2.0)
- [ML Kit](https://developers.google.com/ml-kit): on-device text recognition (ML Kit Terms of Service)

## License

This project is licensed under the GNU General Public License v3.0 - see the [LICENSE](LICENSE) file for details.

## Trademarks

The card names, logos and pictures belong to their owners and are used only to identify the cards. They are not covered by this project's license, and NFCard is not affiliated with or endorsed by the owners. If you own one and want it removed, please open an issue.
