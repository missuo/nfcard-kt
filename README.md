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

Cards that need secret keys are not supported. They are [listed separately](#cards-that-need-keys).

### Card Types

| Type | NFC technology | Used by |
|---|---|---|
| ISO 7816 | NFC-A or NFC-B (ISO 14443-4) | Most cards in China and South Korea, Calypso cards, bank cards, passports |
| CEPAS | NFC-A or NFC-B (ISO 14443-4) | Singapore |
| FeliCa | NFC-F | Japan, Octopus, older Shenzhen Tong, Jakarta |
| MIFARE DESFire, MIFARE Plus | NFC-A (ISO 14443-4) | Many cards in Europe, North America, Australia and the Middle East |
| MIFARE Classic | NFC-A | A few cards. Not every phone can read this type |
| MIFARE Ultralight | NFC-A | Single-use tickets, Amiibo |
| NFC-V | ISO 15693 | NDEF tags |

### Mainland China, Hong Kong and Macau

| Card | Type | What is read | Status |
|---|---|---|---|
| Octopus (八达通), Hong Kong | FeliCa | Balance | ✅ |
| Macau Pass (澳门通) | ISO 7816 | Balance, validity, transactions | ✅ |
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
| T-money | ISO 7816 (KS X 6924) | Balance, validity, records | ✅ |
| Cashbee | ISO 7816 (KS X 6924) | Balance, validity, records | 🧪 |
| MOIBA | ISO 7816 (KS X 6924) | Balance, validity, records | 🧪 |
| EB Card | ISO 7816 (KS X 6924) | Balance, validity, records | 🧪 |
| K-Cash | ISO 7816 (KS X 6924) | Balance, validity, records | 🧪 |
| Hyundai Card (transit purse) | ISO 7816 (KS X 6924) | Balance, validity, records | 🧪 |

### Singapore

| Card | Type | What is read | Status |
|---|---|---|---|
| EZ-Link, NETS FlashPay, other CEPAS cards | CEPAS | Balance, validity, records with station names | 🧪 |

### Rest of the World

These cards are read with code from [Metrodroid](https://github.com/metrodroid/metrodroid). All of them are 🧪.

What is read depends on the card: usually the balance, tickets and recent trips, with station names where Metrodroid has them. *Number only* means that everything else on the card is locked.

| Country or region | Card | Type | Notes |
|---|---|---|---|
| Australia | Opal, Sydney | MIFARE DESFire | |
| | metroCARD, Adelaide | MIFARE DESFire | No balance |
| | Myki, Victoria | MIFARE DESFire | Number only |
| New Zealand | Snapper, Wellington | ISO 7816 (KS X 6924) | |
| | BUSIT, Waikato | MIFARE Classic | |
| | SmartRide, Rotorua | MIFARE Classic | |
| | AT HOP, Auckland | MIFARE DESFire | Number only |
| United States | Clipper, San Francisco | MIFARE DESFire | |
| | Clipper single-ride tickets | MIFARE Ultralight | |
| | ORCA, Seattle | MIFARE DESFire | |
| | Ventra single-ride tickets, Chicago | MIFARE Ultralight | |
| | HOLO, Oʻahu | MIFARE DESFire | Number only |
| | Hop Fastpass, Portland | MIFARE DESFire | Number only |
| | SunRail SunCard, Orlando | MIFARE Classic | Number only |
| Canada | Compass single-ride tickets, Vancouver | MIFARE Ultralight | |
| | Opus, Québec | ISO 7816 (Calypso) | |
| | PRESTO, Ontario | MIFARE DESFire | Number only |
| France | Navigo, Paris | ISO 7816 (Calypso) | |
| | Envibus, Sophia Antipolis | ISO 7816 (Calypso) | |
| | KorriGo, Brittany | ISO 7816 (Calypso) | |
| | OùRA, Grenoble | ISO 7816 (Calypso) | |
| | Pass Pass, Hauts-de-France | ISO 7816 (Calypso) | |
| | Pastel, Toulouse | ISO 7816 (Calypso) | |
| | TaM, Montpellier | ISO 7816 (Calypso) | |
| | TransGironde, Gironde | ISO 7816 (Calypso) | |
| | Selecta vending machines | MIFARE Classic | |
| Belgium | Mobib, Brussels | ISO 7816 (Calypso) | |
| Netherlands | OV-chipkaart, single-use | MIFARE Ultralight | |
| Germany, Switzerland | Intercard | MIFARE DESFire | |
| | MagnaCarta | MIFARE DESFire | |
| | TPF card, Fribourg | MIFARE DESFire | Number only |
| Italy | Venezia Unica, Venice | ISO 7816 (Calypso) | |
| | Venice single-use tickets | MIFARE Ultralight | |
| | Carta Mobile, Pisa | ISO 7816 (Calypso) | |
| | Pisa single-use tickets | MIFARE Ultralight | |
| Portugal | Lisboa Viva, Lisbon | ISO 7816 (Calypso) | |
| Finland | HSL, Helsinki | MIFARE DESFire | |
| | HSL single-use tickets | MIFARE Ultralight | |
| | Waltti | MIFARE DESFire | |
| | Tampere Travelcard | MIFARE DESFire | |
| | Tampere single-use tickets | MIFARE Ultralight | |
| Norway | Ruter Travelcard, Oslo | MIFARE DESFire | Number and expiry date only |
| | t:card, Trondheim | MIFARE DESFire | Number and expiry date only |
| | Tromskortet, Troms | MIFARE DESFire | Number and expiry date only |
| Sweden | Norrbotten Bus Pass | MIFARE DESFire | Number and expiry date only |
| | LLT Bus Pass, Luleå | MIFARE DESFire | Number and expiry date only |
| Estonia | Tartu Bus | MIFARE Classic | Number only |
| Ukraine | Kyiv digital | MIFARE Plus | Number only |
| Russia | Troika paper tickets, Moscow | MIFARE Ultralight | |
| Türkiye | IstanbulKart, Istanbul | MIFARE DESFire | Number only |
| Israel | Rav-Kav | ISO 7816 (Calypso) | |
| United Arab Emirates | Hafilat, Abu Dhabi | MIFARE DESFire | No balance |
| | Nol, Dubai | MIFARE DESFire | Number only |
| Indonesia | Kartu Multi Trip, newer cards, Jakarta | FeliCa | |
| | Jelajah MRT card, Jakarta | FeliCa | |
| Singapore | MRT single-use tickets | MIFARE Ultralight | Number only |
| Several countries | Other Nextfare cards | MIFARE DESFire | Number only |
| | Other Nextfare tickets | MIFARE Ultralight | |
| Not transit | NDEF tags | FeliCa, MIFARE Classic, Plus and Ultralight, NFC-V (ISO 15693) | Stored records |
| | Amiibo | MIFARE Ultralight | Figure |
| | Cifial hotel keys | MIFARE Classic | Room number, check-in and check-out |

### Bank Cards

| Card | Type | What is read | Status |
|---|---|---|---|
| UnionPay QuickPass debit (银联闪付借记卡) | ISO 7816 (PBOC) | E-cash balance and transactions | ✅ |
| UnionPay QuickPass credit (银联闪付信用卡) | ISO 7816 (PBOC) | E-cash balance and transactions | ✅ |
| UnionPay QuickPass quasi-credit (银联闪付准贷记卡) | ISO 7816 (PBOC) | E-cash balance and transactions | ✅ |
| Visa | ISO 7816 (EMV) | Last 4 digits, expiry date, transaction count, stored transactions if any | ✅ |
| Mastercard | ISO 7816 (EMV) | Last 4 digits, expiry date, transaction count, stored transactions if any | ✅ |
| Maestro | ISO 7816 (EMV) | Last 4 digits, expiry date, transaction count, stored transactions if any | 🧪 |
| Other contactless cards | ISO 7816 (EMV) | Last 4 digits, expiry date, stored transactions | 🧪 |

### Electronic Passports

**Type:** ISO 7816 (ICAO Doc 9303). Unlocked with BAC or PACE. NFCard needs the passport number, date of birth and expiry date; type them in or scan them with the camera.

| Data | Source |
|---|---|
| Name, nationality, passport number, date of birth, sex, expiry date | DG1 |
| Photo (JPEG or JPEG 2000) | DG2 |
| Signature image | DG7 |
| Full name, place of birth, address and other personal details | DG11, if present |
| Issuing authority and date of issue | DG12, if present |
| Extra details from the issuing country, emergency contact | DG13 and DG16, if present |
| Signing certificate | EF.SOD |

### Cards That Need Keys

NFCard **does not support** these cards. Their data is locked with secret keys, which NFCard does not include and cannot ask for. Readers for them exist in [Metrodroid](https://github.com/metrodroid/metrodroid), but are not part of NFCard. All of them are MIFARE Classic, except Leap.

| Country or region | Card | Notes |
|---|---|---|
| Australia | Go card, Brisbane | |
| | Manly Fast Ferry, Sydney | |
| | MyWay, Canberra | |
| | SmartRider, Western Australia | |
| New Zealand | GoCard, Otago | |
| | Metrocard, Christchurch | Only cards from before 2016 |
| United States | CharlieCard, Boston | |
| | Go-To card, Minneapolis | |
| | Metro Q, Houston | |
| | Transit Access Pass (TAP), Los Angeles | |
| Brazil | Bilhete Único, São Paulo | |
| Chile | bip!, Santiago | |
| United Kingdom | Oyster, London | Only the first generation |
| Ireland | Leap | MIFARE DESFire. Its keys come from a server |
| Netherlands | OV-chipkaart | Single-use tickets need no key |
| Italy | RicaricaMi, Milan | |
| Spain | Bonobús, Cádiz | |
| Denmark | Rejsekort | |
| Sweden | SLaccess, Stockholm | |
| | Västtrafikkortet, Gothenburg | |
| Poland | Warszawska Karta Miejska, Warsaw | Number only |
| Ukraine | Kyiv Metro | Only cards from before 2016, trips only |
| Georgia | Metromoney, Tbilisi | |
| Russia | Troika, Moscow | Paper tickets need no key |
| | Strelka, Moscow | Number only |
| | Podorozhnik, Saint Petersburg | |
| | Zolotaya Korona | |
| | Krasnodar ETK | |
| | Orenburg EKG | |
| | Samara ETK | |
| | Yaroslavl ETK | |
| | YarGorTrans, Yaroslavl | |
| | Kazan transport card | |
| | Yoshkar-Ola transport card | |
| | Strizh, Izhevsk | |
| | Electronic Barnaul | |
| | SitiCard, Nizhny Novgorod | |
| | SitiCard, Vladimir | |
| | Kirov transport card | |
| | OMKA, Omsk | |
| | Penza transport card | |
| | Ekarta, Yekaterinburg | |
| Crimea | Trolleybus card | |
| | Parus school card | |
| South Africa | Gautrain, Gauteng | |
| Malaysia | Touch 'n Go | |
| | KomuterLink | |
| Taiwan | EasyCard (悠遊卡) | |

### Limits

- Cards that are fully locked, such as current Oyster cards, cannot be read by any app without the operator's keys.
- Japanese station names come from a built-in table. Unlisted stations are shown as the code stored on the card.
- To read a card in a phone, open it in the wallet app first and hold the phones together until the result appears. The vibration only means that a card was found.
- Visa and Mastercard cards do not store the account balance. In a phone, the digits are those of a virtual card number.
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
apksigner sign --ks your-key.jks NFCard-v1.2.4-unsigned.apk
```

## Motivation

I first discovered the original NFCard project about six or seven years ago when I was still a student. I was genuinely excited - it was a beautifully simple app that could clearly display my transit card balance with a clean, minimal interface. I thought it was one of the best utility apps I had ever used.

Years later, I noticed it had been removed from the Google Play Store. When I checked the GitHub repository, I found the codebase was over a decade old and had not been maintained for years. It was still targeting SDK 22 (Android 5.1), and many of its APIs had long been deprecated. Worse, Google Play Store now requires a minimum target SDK far above 22, making it impossible to publish the original app anymore.

I decided to rewrite it from scratch in Kotlin with modern Android SDK and Jetpack Compose, so that this useful little tool can live on. It now also reads transit cards from more than 20 countries.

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
- [TU-Reader](https://github.com/HaoTian22/TU-Reader) by @HaoTian22: card format of Macau Pass (MIT)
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
