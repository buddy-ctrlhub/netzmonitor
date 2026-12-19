# NetzMonitor

[![APK herunterladen](https://img.shields.io/badge/APK_Herunterladen-0019A5?style=for-the-badge&logo=android&logoColor=white)](https://github.com/buddy-ctrlhub/netzmonitor/releases/latest/download/netzmonitor.apk)

Deutsch · [English](README.en.md) · [العربية](README.ar.md)

## Download

- [Neueste APK herunterladen](https://github.com/buddy-ctrlhub/netzmonitor/releases/latest/download/netzmonitor.apk)
- [Alle Versionen](https://github.com/buddy-ctrlhub/netzmonitor/releases)

Eine kleine Android-App, die dein Mobilfunknetz beobachtet: wie schnell es gerade ist (Download und Upload), wie lange ein Paket zum Server braucht, wie viel du seit dem Neustart gezogen hast. Auf Wunsch schickt sie auch selbst das Wort **„Weiter"** an die o2-Service-Nummer **80112**, wenn das Netz einschläft.

## Warum es das gibt

Bei o2-Tarifen mit „Unbegrenzt on demand" wird das Internet nach dem Highspeed-Volumen gedrosselt, bis man per SMS „Weiter" nachbucht. Jede Bestätigung bringt 1 GB. Wer das mehrmals am Tag braucht, tippt es ständig von Hand: SMS schreiben, warten, hoffen. Die App übernimmt das - aber höchstens alle 15 Minuten, damit sie dir nicht ungefragt GB um die Ohren wirft.

Es ist bewusst eine App ohne Drittanbieter-Bibliotheken. Zwei Bildschirme und eine Messschleife brauchen kein Gradle und kein Framework; reines Java gegen das Android-SDK reicht und lässt sich in Minuten bauen.

## Funktionen

- **Live-Werte**: Download- und Upload-Geschwindigkeit, Ping
- **Datenverbrauch** seit dem letzten Neustart (aus Androids `TrafficStats`)
- **GB-Zähler**: zählt die „Zusatzvolumen aktiviert"-Bestätigungen von 80112 seit Mitternacht
- **Weiter-Knopf**: schickt „Weiter" an 80112, über die standardmäßige SMS-SIM
- **Automatik**: schickt selbst, wenn das Netz unter 1,5 Mbps fällt - erst nach zwei langsamen Messungen, frühestens alle 15 Minuten, bei ausbleibender o2-Bestätigung einmal erneut, und höchstens 4-mal pro Stunde
- **Hintergrunddienst**: überwacht weiter, auch wenn die App geschlossen ist, mit einer kleinen Benachrichtigung

## Wie es gebaut ist

| Baustein | Aufgabe |
| --- | --- |
| `MainActivity` | zeigt die Messwerte des Dienstes, Knopf, Automatik-Schalter |
| `MonitorService` | Vordergrunddienst mit der Messschleife: aktualisiert die Benachrichtigung und entscheidet über den Auto-Versand |

Gemessen wird über einen 1-MB-Download von `speed.cloudflare.com` und einen 256-KB-POST für den Upload (nur jede zweite Runde, um Daten zu sparen). Angezeigt wird der Median der letzten drei Downloads, sonst springt die Zahl zu sehr.

## Berechtigungen

| Berechtigung | Wofür |
| --- | --- |
| `SEND_SMS` | das „Weiter" an 80112 |
| `READ_SMS` | den GB-Zähler aus den 80112-Bestätigungen |
| `READ_PHONE_STATE` | Netztyp anzeigen (5G/4G/…) |
| `FOREGROUND_SERVICE(_DATA_SYNC)` | die Überwachung im Hintergrund |
| `POST_NOTIFICATIONS` | die Benachrichtigung des Dienstes |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Speed-Test |

## Datenschutz

Alles bleibt auf dem Gerät. Keine Konten, kein Tracking, keine Analyse - die einzige eigene Netzverbindung sind die Speed-Tests an `speed.cloudflare.com`. Die App hat nichts mit o2 oder Telefónica zu tun; 80112 ist bloß die offizielle Service-Nummer des Anbieters, die jeder selbst anrufen oder anschreiben kann.

## Selbst bauen

Du brauchst JDK 17, die Android-Build-Tools (`aapt2`, `d8`, `apksigner`) und ein `android.jar`. Ohne Gradle, direkt auf der Kommandozeile:

1. Ressourcen kompilieren: `aapt2 compile --dir res -o res.zip`
2. Verknüpfen: `aapt2 link -I android.jar --manifest AndroidManifest.xml -o base.apk res.zip`
3. Java übersetzen: `javac --release 8 -classpath android.jar -d classes $(find java -name '*.java')`
4. Dexen: `d8 --min-api 26 --lib android.jar --output dex $(find classes -name '*.class')`
5. `classes.dex` in `base.apk` packen und mit `apksigner` signieren

`app.properties` enthält `versionCode`, `versionName` und `minSdk`.

## Lizenz

MIT, siehe [LICENSE](LICENSE).

---

Made with passion by Buddy
