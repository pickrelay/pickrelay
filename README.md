# PickyRelay

**English** · [한국어](README.ko.md)

An Android app that sends only the texts (SMS) and app notifications you choose to a server you choose. Open source, no account, and no server of ours in between.

| Pick what to send | Enter where it goes | See what left |
|---|---|---|
| <img src="fastlane/metadata/play/en-US/images/phoneScreenshots/3-saved.png" width="240" alt="Saved notifications: 97 from 7 apps, kept on this phone only. U.S. Bank and Venmo are switched on."> | <img src="fastlane/metadata/play/en-US/images/phoneScreenshots/6-server.png" width="240" alt="Where should it go? Your server address, and below it what will be sent: a payment alert from U.S. Bank."> | <img src="fastlane/metadata/play/en-US/images/phoneScreenshots/2-home.png" width="240" alt="The home screen. Only 6 of today’s 48 alerts left this phone."> |

- **Only what you choose leaves the phone.** Pick senders, apps or single chats, or send everything. What you don't choose stays on the phone.
- **Straight from your phone to your address.** Nothing passes through us, and a recipe can't change where it goes.
- **No ads, no usage stats, no crash reports.** "Where this app connects" in the app shows every place it has connected to.
- **It asks for little.** Text access, notification access, or both, whichever you use. It never uses accessibility access.
- **It runs on its own.** What you chose is sent even while the app is closed, and anything that fails is tried again.

## Get the app

- **In South Korea**: [Google Play](https://play.google.com/store/apps/details?id=io.github.pickyrelay.play).
- **Everywhere else**: it isn't on Google Play yet. [Build it yourself](#build-it-yourself). There's no APK to download on GitHub.

It runs on Android 8.0 and later.

## What your server receives

One text or notification is one `POST` with a JSON body. Here is a made-up payment alert, sent just as it arrived:

```json
{
  "schema": 1,
  "eventId": "01JF8N5H0V2C4E6G8J0M2P4R6V",
  "test": false,
  "recipe": null,
  "raw": {
    "type": "raw.v1",
    "source": "push",
    "from": null,
    "app": "com.usbank.mobilebanking",
    "title": "You received a Zelle® payment",
    "text": "Jane Doe sent you $120.00. Memo: Order 1042",
    "receivedAt": "2026-11-04T14:14:07-05:00",
    "redacted": false
  }
}
```

- Answer with any 2xx status. Anything else counts as not delivered, and it is sent again later.
- The same alert can come twice, for example when your answer got lost. Skip it if you already have its `eventId`.
- Set a secret key in the app and every request is signed (HMAC-SHA256), so your server can check that it came from your phone. [How to check it](contracts/signing.md), with code for Node.js and Python.
- When a recipe knows the wording, a `parsed` part comes along, with the amount, the name, the balance and the time as fields. [Every shape there is](contracts/README.md).
- You can also run the recipes on your own server, with the [parsers](parsers/README.md) for JavaScript and Python.
- No server? [Receive into a Google Sheet](receivers/google-sheets/README.en.md).

## Recipes

A recipe fills in the settings for you: which senders and apps to read, and how to sort what they say. New recipes reach the app without an app update.

| Recipe | Where | What is sent |
|---|---|---|
| Messenger notifications (WhatsApp, Messenger, Signal, Telegram, LINE and others) | Every country | The original text |
| Bank transactions | South Korea | The amount, name, balance and time as fields, with the original text. For some banks' apps, the original text only |
| Card payments | South Korea | The original text |

Any other bank, sender or app works through "Custom setup": what it sends goes out as the original text. There's no recipe for US banks yet, so your server reads the amount from that text. The [status table](recipes/STATUS.md) shows what is covered. To get a recipe started for your bank, tap "Contribute this format" in the app.

## Build it yourself

You need JDK 17 and the Android SDK, which comes with Android Studio.
Set the environment variable `ANDROID_HOME` to the folder the SDK is in, then:

```bash
git clone https://github.com/pickyrelay/pickyrelay.git
cd pickyrelay
./gradlew :app:assembleDirectDefaultDebug
```

The app is `app/build/outputs/apk/directDefault/debug/app-direct-default-debug.apk`. Copy it to your phone and tap it to install.
On Windows, use `gradlew.bat` instead of `./gradlew` (so far we've only tried macOS and Linux).

- If you can't turn on notification access: open the app's "App info" page in your phone's settings, tap the three dots at the top right, then "Allow restricted settings."
- It installs next to the app from Google Play, as a separate app. With both turned on, the same text is sent twice, so keep only one on.
- This is a debug build. It adds a second icon, "PickyRelay screens." For an app you'll keep using, make a release build and sign it with your own key: [the release guide](docs/내놓기.md) (in Korean) says how.

### Make it your own app

1. Make a folder such as `brands/myapp/`, and in it a `brand.json` with your app's name and package name.
   Start from a copy of the [shortest example](contracts/brand/examples/valid/smallest.json) (`id` has to match the folder's name). The other fields are described [here](contracts/README.md#for-your-own-app-brand).
   For the icon, copy the folder `brands/default/icon/` into it and replace the pictures with yours.
2. Build it with the folder's name: `./gradlew :app:assembleDirectMyappDebug`.
3. Write a privacy policy of your own. The words the app shows are the lines that begin with `policy_` in [the list of screen words](docs/화면-글.md).
4. Make the file you'll hand out with `tools/build-release.sh`. Change its `brand=default` line to your folder's name, and commit your changes before you run it.
   How to make your key and sign with it is in [the release guide](docs/내놓기.md) (in Korean). To put your app on Google Play, you have to ask Google for permission to read texts.

## Check that the app is real

Look at the fingerprint (SHA-256) of the app on your phone with another app, such as [AppVerifier](https://github.com/soupslurpr/AppVerifier), and compare it with the one below. If they match, it's the real app.

The app from Google Play (`io.github.pickyrelay.play`):

- Android 16 and earlier: `CF:D9:76:97:EF:5A:02:FD:D2:51:02:F5:16:55:3F:73:63:A0:4D:DA:85:8C:F0:5C:0B:69:71:CB:BE:DE:3B:D7`
- Android 17 and later: both `F3:D6:9F:75:44:48:1D:84:A3:50:35:D8:A1:2E:61:C4:DC:63:EF:9A:80:D8:B9:23:27:00:0B:F2:4D:1C:AA:88` and `5E:75:77:C6:7C:55:8F:72:BB:E3:42:F1:9A:45:CB:20:E1:B0:4F:CC:9B:AC:11:09:60:AD:57:C9:25:17:40:34`

There is no app of ours on GitHub or F-Droid.

## Help out

- [CONTRIBUTING.md](CONTRIBUTING.md): the ways to help, what to do before you send something, and what isn't accepted.
- [GOVERNANCE.md](GOVERNANCE.md): who decides, and how.
- [SECURITY.md](SECURITY.md): found a security problem? Report it privately, not in a public issue.
- Questions are welcome as [issues](https://github.com/pickyrelay/pickyrelay/issues).

## What's in this repository

| Folder | What it is |
|---|---|
| [`app/`](app) | The Android app (Kotlin, Jetpack Compose) |
| [`contracts/`](contracts/README.md) | What others can rely on: what the app sends, the signature, the recipe files and more |
| [`recipes/`](recipes/README.md) | The recipes, with their test texts |
| [`parsers/`](parsers/README.md) | Run the recipes on your server (JavaScript, Python) |
| [`receivers/google-sheets/`](receivers/google-sheets/README.en.md) | Receive into a Google Sheet |
| [`brands/`](brands) | The name, the icon and the addresses of each app built from this code |
| [`relay/`](relay/README.md) | Posts contributions for people without a GitHub account (in Korean) |
| [`site/`](site/README.md) | Makes [pickyrelay.github.io/pickyrelay](https://pickyrelay.github.io/pickyrelay/): the daily status table and the signed recipe list (in Korean) |
| [`www/`](www/README.md) | Makes [pickyrelay.com](https://pickyrelay.com), the page for people who are new to the app (in Korean) |
| [`docs/`](docs) | Design notes, the work log and how a version is released (in Korean) |

## License

The code is under [Apache-2.0](LICENSE) (see also [NOTICE](NOTICE)). The recipes are [CC0 1.0](recipes/README.md#license), so anyone can use them without conditions.

PickyRelay isn't affiliated with any bank, card company or messenger. Their names belong to them.
