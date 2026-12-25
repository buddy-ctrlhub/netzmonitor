# NetzMonitor

[![Download APK](https://img.shields.io/badge/Download_APK-0019A5?style=for-the-badge&logo=android&logoColor=white)](https://github.com/buddy-ctrlhub/netzmonitor/releases/latest/download/netzmonitor.apk)

[Deutsch](README.md) · English · [العربية](README.ar.md)

## Download

- [Get the latest APK](https://github.com/buddy-ctrlhub/netzmonitor/releases/latest/download/netzmonitor.apk)
- [All versions](https://github.com/buddy-ctrlhub/netzmonitor/releases)

A small Android app that watches your mobile network: how fast it is right now (download and upload), how long a packet takes to the server, how much you pulled since the last reboot. If you want, it also sends the word **"Weiter"** ("continue") to o2's service number **80112** by itself when the network falls asleep.

## Why it exists

On o2 plans with "Unbegrenzt on demand" (unlimited on demand), the internet is throttled once the high-speed volume runs out, until you book more by texting "Weiter". Each confirmation adds 1 GB. If you need that several times a day, you type it by hand over and over: write the SMS, wait, hope. The app does it for you: it checks once per second while data is flowing (and backs off when idle) how much of the running 1 GB block is used and sends "Weiter" as soon as 789 MB are gone.

It's deliberately an app without third-party libraries. Two screens and one measuring loop need neither Gradle nor a framework; plain Java against the Android SDK is enough and builds in minutes.

## Features

- **Live values**: download and upload speed, ping
- **Data usage** since the last reboot (from Android's `TrafficStats`)
- **GB counter**: counts 80112's "Zusatzvolumen aktiviert" confirmations since midnight
- **Weiter button**: sends "Weiter" to 80112 over the default SMS SIM
- **Automation**: sends by itself once 789 MB of the running block are used - or when the network drops to throttled levels, below 0.25 Mbps (after two slow measurements). If o2 doesn't confirm, one resend goes out; after a confirmation the next block starts right away.
- **80112 popups**: clears 80112's SMS notifications automatically; unknown messages from 80112 are reported by the app as a warning
- **Background service**: keeps watching with a small notification even when the app is closed

## How it's built

| Part | Job |
| --- | --- |
| `MainActivity` | shows the service's values, the button, the automation switch |
| `MonitorService` | foreground service with the loop: checks the block usage once per second while data flows (otherwise backs off), measures speed regularly and decides on auto-sends |
| `SmsNotifyListener` | removes 80112's SMS popups from the status bar and warns about unknown 80112 messages |

Speed is measured with a 200 KB download from `speed.cloudflare.com` (every 15 minutes while in use, every 60 minutes in standby). The display shows the median of the last three downloads, otherwise the number jumps too much.

## Permissions

| Permission | Why |
| --- | --- |
| `SEND_SMS` | the "Weiter" to 80112 |
| `READ_SMS` | the GB counter from 80112's confirmations |
| `READ_PHONE_STATE` | show the network type (5G/4G/…) |
| `FOREGROUND_SERVICE(_DATA_SYNC)` | watching in the background |
| `POST_NOTIFICATIONS` | the service's notification |
| Notification access | clear 80112's popups and report unknown messages |
| `INTERNET`, `ACCESS_NETWORK_STATE` | the speed test |

## Privacy

Everything stays on the device. No accounts, no tracking, no analytics - the only network connections of its own are the measurements (`speed.cloudflare.com`, ping to `1.1.1.1`) and the version check at startup (`raw.githubusercontent.com`). The app has nothing to do with o2 or Telefónica; 80112 is just the provider's official service number, which anyone can text or call.

## Building it yourself

You need JDK 17, the Android build tools (`aapt2`, `d8`, `apksigner`) and an `android.jar`. No Gradle, straight from the command line:

1. Compile resources: `aapt2 compile --dir res -o res.zip`
2. Link (creates `gen/R.java` for step 3): `aapt2 link -I android.jar --manifest AndroidManifest.xml --java gen -o base.apk --min-sdk-version 26 --target-sdk-version 36 --version-code 25 --version-name 3.4 res.zip`
3. Compile Java: `javac --release 8 -classpath android.jar -d classes $(find java gen -name '*.java')`
4. Dex: `d8 --min-api 26 --lib android.jar --output dex $(find classes -name '*.class')`
5. Pack `classes.dex` into `base.apk` and sign with `apksigner`

`app.properties` holds `versionCode`, `versionName` and `minSdk` – pass them as flags in step 2.

Logic self-check (optional): `javac --release 8 -classpath android.jar:classes -d testclasses test/com/buddyapps/netzmonitor/SelfCheck.java` then `java -cp android.jar:classes:testclasses com.buddyapps.netzmonitor.SelfCheck`.

## License

MIT, see [LICENSE](LICENSE).

---

Made with passion by Buddy
