<img src="docs/art/hero.en.svg" width="100%" alt="Sidiya: every payment, on record, in one tap">

Sidiya is an Android app for personal spending in Mauritania. It does not ask you to write down what you spent. It reads the notification of your payment app the moment it arrives (Bankily, Masrvi, Sedad or any you choose), takes out the amount and the other party, and asks one question. You answer with a tap, and the month makes sense.

All of it happens on the phone. The app does not even have the permission to use the internet.

**[Download the APK](https://github.com/melaynine-abdellah/sidiya/releases/latest/download/sidiya.apk)** (2.5 MB, Android 8 or later) or **[try the question on the website](https://melaynine-abdellah.github.io/sidiya/en/)**.

*[اقرأها بالعربية](README.ar.md)*

<a href="docs/media/film-en.mp4"><img src="docs/media/film-en.webp" width="100%" alt="A tour of the app: opening, the question, sorting, the review, the month"></a>

The whole tour in 1080p, without sound: [film-en.mp4](docs/media/film-en.mp4). Every name, number and amount in it is [invented](#about-the-videos).

## The way of one payment

<img src="docs/art/journey.en.svg" width="100%" alt="Five stops: a notification arrives, only chosen apps get in, plain rules read it, one tap answers, the month makes sense">

## In your hand

<a href="docs/media/ask-en.mp4"><img align="right" width="34%" src="docs/media/ask-en.webp" alt="The question, in a sheet over another app"></a>

### The question comes to you

Two likely categories sit in the notification itself, and one of them is usually the answer. If not, "Other…" opens this sheet over the app you are in. Closing it takes you back there, not to Sidiya.

The amount can be corrected in place. A tap on a category saves and closes; there is no Save button.

The suggestions follow five questions, from the closest to the most general:

1. Did the same sum just leave one of your accounts and enter another? Then it is a transfer, neither spending nor income.
2. What did you choose for this party before?
3. What do you usually choose in this payment app?
4. What do you use most?
5. No history yet? Then groceries and phone credit.

<br clear="both">

<a href="docs/media/review-en.mp4"><img align="left" width="34%" src="docs/media/review-en.webp" alt="Selecting the payments that wait and sorting them together"></a>

### What you missed is not lost

Busy, or is it late? The payment waits. At nine in the evening, or whenever you choose, one reminder brings them all together, and you can sort them in one go.

Until then they stay out of your sums. The total counts only what is sorted, and what waits is shown beside it.

Quiet hours, off at first, keep every question away at night.

<br clear="both">

<a href="docs/media/month-en.mp4"><img align="right" width="34%" src="docs/media/month-en.webp" alt="From the summary of the month to one category, and back with a swipe"></a>

### Where did the money go?

The days say when, the categories say on what. Touch a category and its payments come out of it; swipe from the edge and they go back in.

What comes out of a thing returns to it. That is the rule of motion in the whole app, in Arabic from the right and in English from the left.

<br clear="both">

## How a text is read

<img src="docs/art/reading.en.svg" width="100%" alt="The parts of a payment text: direction, amount, phone number, fee, balance">

Plain rules, no AI and no server. The words live in one file, [`keywords.txt`](app/src/main/resources/parsing/keywords.txt), in Arabic, French and English. This is what the parser returns for some invented texts:

| Text | Reading |
|---|---|
| `Vous avez payé 2 500 MRU à 22000000. Frais : 25 MRU. Solde : 15 300 MRU` | 2,500 out to 22000000, fee 25. The balance is recognised and kept apart. |
| `Paiement de 1.250 MRU à BOUTIQUE AHMED` | 1,250 out: here the dot groups thousands |
| `Vous avez reçu 25 000 MRO de 33000000` | 2,500 in: old ouguiya, divided by ten |
| `Votre code de vérification est 482913` | Not a payment |

Every captured text is kept as it arrived, so an error in the rules can be repaired later for old payments too. What you sorted or corrected by hand is never touched.

## What gets in, and what never gets out

<img src="docs/art/privacy.en.svg" width="100%" alt="Only chosen apps get in; no internet, no cloud backup; one encrypted copy you make yourself">

The internet permission is removed in the [manifest](app/src/main/AndroidManifest.xml) with `tools:node="remove"`, so no library can bring it back. The backup file is AES-256-GCM, with a key made from your password by 600,000 rounds of PBKDF2-SHA256.

The database itself has no password of its own, and the app has no lock. Android's protection and your screen lock are what guard it.

## Staying alive

Reading is not the hard part. Being there when the notification arrives is. Xiaomi phones above all stop apps in the background without a word: the permission stays granted, everything looks well, and nothing is captured.

So Sidiya writes down every ten minutes that it is alive. When it returns after a gap of more than half an hour, it tells you from when to when payments may be missing. A check every six hours, and every opening of the app, reconnects what the system has cut off.

## Install it

1. [Download the APK](https://github.com/melaynine-abdellah/sidiya/releases/latest/download/sidiya.apk) on your phone and open it. Android asks you to allow installs from your browser.
2. Allow notification access. If the switch is greyed out, open **App info**, then the **⋮** menu, and choose **Allow restricted settings**.
3. Choose your payment apps, and follow the remaining steps in the app.
4. On a Xiaomi phone, do not skip **Autostart**. Without it the system stops the app once it is swiped away, and payments are missed.

The SHA-256 of each APK is in its [release notes](https://github.com/melaynine-abdellah/sidiya/releases).

## How it is built

<img src="docs/art/layers.en.svg" width="100%" alt="Six layers: capture, reading, question and answer, memory, watch and backup, screens">

Kotlin and Jetpack Compose, with Hilt, Room, DataStore and WorkManager, in one Gradle module. To understand it in a quarter of an hour, follow one payment: `CaptureService`, `CaptureFilter`, `IngestPipeline`, `TransactionParser`, `PaymentAsker`, `TransactionRepository.classify`.

The amber waves are not pictures. [`Folds.kt`](app/src/main/java/app/sidiya/ui/three/Folds.kt) paints each fold once on a sheet of its own, and from then on the sheets only slide over one another. That is what makes them affordable on a modest phone.

You need JDK 17 and the Android SDK (platform 37).

| Command | What it gives you |
|---|---|
| `./gradlew :app:installDebug` | A development build with a package name of its own, `app.sidiya.debug` |
| `./gradlew :app:installPhone` | The same build and data, at the speed of a finished app |
| `./gradlew :app:assembleRelease` | The shrunk release, unsigned unless you [set up a key](docs/code.md) |
| `./gradlew :app:testDebugUnitTest` | 94 tests on your computer, among them the screens themselves, opened and tapped |

The large amounts are set in Brunson, whose rights are reserved, so the font is not in this repository. Without it they appear in Mulish Bold and everything else is the same.

### In more depth

These pages are in Arabic: [capture](docs/capture.md), [reading](docs/reading.md), [question and answer](docs/asking.md), [staying alive](docs/alive.md), [privacy and backup](docs/privacy.md), [all screens](docs/screens.md), [light and motion](docs/light.md), [code and tests](docs/code.md), and the [original specification](docs/spec-v1.md).

## About the videos

No one's phone was recorded. The scenes are the app's own screens, run on a computer and drawn frame by frame over an invented database. There is no real notification, person, number or balance in them, so there was nothing to blur. They show the shape of the motion, not the speed of a particular phone.

The names of the payment apps belong to their owners. Sidiya is not connected with them.
