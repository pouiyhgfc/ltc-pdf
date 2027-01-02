# LTC PDF

[<img src="docs/download.svg" alt="Download LTC PDF" width="360">](https://github.com/pouiyhgfc/ltc-pdf/raw/download/LTC-PDF.apk)

A simple PDF reader for Android. Open, read, search. That's it.

## What it does

- **All your PDFs in one list**, with what you opened recently on top. Turn folders off with **Choose folders**.
- **Opens where you stopped.**
- **Search** in the whole PDF and step through the results.
- **Dark pages** for reading at night.
- **Go to page**, **Share** and **Print**.
- **PDFs with a password.**
- **Sign** opens the PDF in [LTC Signature](https://github.com/pouiyhgfc/ltc-signature), if you have it.

## Install

1. On your phone, tap the **Download** button above, or [this link](https://github.com/pouiyhgfc/ltc-pdf/raw/download/LTC-PDF.apk). Your browser may warn about `.apk` files: choose to download anyway.
2. Open the file. Android asks once whether your browser may install apps: allow it, go back and tap **Install**.
3. Open LTC PDF. Tap **Allow access**, see below.

You need Android 13 or newer and a 64-bit (arm64) phone, which is nearly every phone from recent years. Updates install over the old version and keep your settings.

Android only shows PDFs to apps with **All files access**. The app opens that settings screen for you: turn on **Allow access to manage all files** and go back. The app uses it to find PDFs and to move one to the trash when you ask.

To open PDFs from other apps with it: tap a PDF, choose LTC PDF and then **Always**. If another app opens by itself, go to that app's info in Android settings and clear its defaults.

## Good to know

- You can't edit a PDF or fill in forms.
- In a scanned PDF there is no text to search, only a picture of it.
- It uses Google's AndroidX PDF library, which is still a beta version.
- Tested on an emulator, not yet on many real phones. PDFs with a password have not been fully tested.

## Privacy

The app has no internet permission, so it can't send anything. No account, no ads, no tracking. If you have Android's own backup turned on, that backup also holds what this app remembers, such as your settings, what you opened and where you stopped.

## Build it yourself

You need JDK 21 and the Android SDK (platform 37).

```
./gradlew testDebugUnitTest :app:assembleRelease
```

The app ends up in `app/build/outputs/apk/release/`. Without the signing key you get a test version, signed with Android's own debug key. Android won't install that over the version from the Download button: remove that one first, which also removes its settings.

Notes on how it's built (in Dutch): [docs/techniek.md](docs/techniek.md).

## Credits and licence

- [AndroidX PDF](https://developer.android.com/jetpack/androidx/releases/pdf), Apache 2.0
- [Jetpack Compose and AndroidX](https://developer.android.com/jetpack/androidx), Apache 2.0
- [Figtree](https://github.com/erikdkennedy/figtree) typeface, SIL Open Font License 1.1 ([text](deel/src/main/assets/OFL-Figtree.txt))

This app is free software under the [GNU GPL 3.0](LICENSE). You may use, change and share it, as long as you share the source code under the same licence.
