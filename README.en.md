<img src="docs/art/hero.en.svg" width="100%" alt="Sidiya: every payment, on record, in one tap">

Sidiya is an Android app for personal spending in Mauritania. It does not ask you to write down what you spent. It reads the notification of your payment app the moment it arrives (Bankily, Masrvi, Sedad or any you choose), takes out the amount and the other party, and asks one question. You answer with a tap, and the month makes sense.

All of it happens on the phone. The app does not even have the permission to use the internet.

*[اقرأها بالعربية](README.md), the fuller version: the detailed pages are in Arabic.*

## The way of one payment

<img src="docs/art/journey.en.svg" width="100%" alt="Five stops: a notification arrives, only chosen apps get in, plain rules read it, one tap answers, the month makes sense">

## What it looks like

<a href="docs/media/english.mp4"><img align="right" width="34%" src="docs/media/english.webp" alt="Opening the app, the monthly summary, and back"></a>

The whole app speaks Arabic and English, and turns around with the language: reading side, motion and light.

The opening shot starts close to the waves and draws back until they are the card of your month. What you spent, what came in, and what still waits for a word from you.

Money you have not classified yet is never mixed into the total. It is shown beside it.

Watch the [English scene](docs/media/english.mp4), or the [full tour](docs/media/film.mp4) with Arabic captions (39 seconds, no sound).

<br clear="both">

<a href="docs/media/ask.mp4"><img align="left" width="34%" src="docs/media/ask.webp" alt="The question, in a sheet over another app"></a>

**The question comes to you.** Two likely categories sit in the notification itself. "Other…" opens this sheet over the app you are in, and closing it takes you back there.

**The suggestions learn.** First what you chose for this party before, then your habit with this app, then your habit overall. The same sum leaving one of your accounts and entering another is recognised as a transfer and counts as neither spending nor income.

**No answer is fine.** The payment waits, and one reminder in the evening brings them all together.

<br clear="both">

## What gets in, and what never gets out

<img src="docs/art/privacy.en.svg" width="100%" alt="Only chosen apps get in; no internet, no cloud backup; one encrypted copy you make yourself">

The internet permission is removed in the [manifest](app/src/main/AndroidManifest.xml) with `tools:node="remove"`, so no library can bring it back. The backup file is AES-256-GCM, with a key made from your password by 600,000 rounds of PBKDF2-SHA256.

The database itself has no password of its own, and the app has no lock. Android's protection and your screen lock are what guard it.

## Reading a payment

Plain rules, no AI. This is what the parser returns for some invented texts:

| Text | Reading |
|---|---|
| `Vous avez payé 2 500 MRU à 22000000. Frais : 25 MRU. Solde : 15 300 MRU` | 2,500 out to 22000000, fee 25. The balance is recognised and kept apart. |
| `Paiement de 1.250 MRU à BOUTIQUE AHMED` | 1,250 out: here the dot groups thousands |
| `Vous avez reçu 25 000 MRO de 33000000` | 2,500 in: old ouguiya, divided by ten |

## Run it

You need JDK 17, the Android SDK (platform 37), and a phone with Android 8 or later.

```bash
./gradlew :app:installDebug
```

```bash
./gradlew :app:testDebugUnitTest
```

On a Xiaomi phone, do not skip Autostart during setup: without it the system stops the app once it is swiped away, and payments are missed.

## About the videos

No one's phone was recorded. The scenes are the app's own screens, run on a computer and drawn frame by frame over an invented database. There is no real notification, name, number or balance in them, so there was nothing to blur. They show the shape of the motion, not the speed of a particular phone.
