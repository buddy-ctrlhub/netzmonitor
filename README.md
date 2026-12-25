# NetzMonitor

[![APK herunterladen](https://img.shields.io/badge/APK_Herunterladen-0019A5?style=for-the-badge&logo=android&logoColor=white)](https://github.com/buddy-ctrlhub/netzmonitor/releases/latest/download/netzmonitor.apk)

Deutsch · [English](README.en.md) · [العربية](README.ar.md)

## Download

- [Neueste APK herunterladen](https://github.com/buddy-ctrlhub/netzmonitor/releases/latest/download/netzmonitor.apk)
- [Alle Versionen](https://github.com/buddy-ctrlhub/netzmonitor/releases)

Eine kleine Android-App, die dein Mobilfunknetz beobachtet: wie schnell es gerade ist (Download und Upload), wie lange ein Paket zum Server braucht, wie viel du seit dem Neustart gezogen hast. Auf Wunsch schickt sie auch selbst das Wort **„Weiter"** an die o2-Service-Nummer **80112**, wenn das Netz einschläft.

## Warum es das gibt

Bei o2-Tarifen mit „Unbegrenzt on demand" wird das Internet nach dem Highspeed-Volumen gedrosselt, bis man per SMS „Weiter" nachbucht. Jede Bestätigung bringt 1 GB. Wer das mehrmals am Tag braucht, tippt es ständig von Hand: SMS schreiben, warten, hoffen. Die App übernimmt das: Sie prüft laufend (bei Datenverkehr im Sekundentakt), wie viel im laufenden 1-GB-Block verbraucht ist, und schickt „Weiter", sobald 789 MB weg sind.

Es ist bewusst eine App ohne Drittanbieter-Bibliotheken. Zwei Bildschirme und eine Messschleife brauchen kein Gradle und kein Framework; reines Java gegen das Android-SDK reicht und lässt sich in Minuten bauen.

## Funktionen

- **Live-Werte**: Download- und Upload-Geschwindigkeit, Ping
- **Widget und Schnell-Einstellungs-Kachel**: Geschwindigkeit und Block-Verbrauch auf einen Blick
- **Datenverbrauch** seit dem letzten Neustart (aus Androids `TrafficStats`)
- **GB-Zähler**: zählt die „Zusatzvolumen aktiviert"-Bestätigungen von 80112 seit Mitternacht
- **Weiter-Knopf**: schickt „Weiter" an 80112, über die standardmäßige SMS-SIM
- **Automatik**: schickt selbst, sobald 789 MB im laufenden Block verbraucht sind - oder wenn das Netz auf Drossel-Niveau fällt (unter 0,25 Mbps, erst nach zwei langsamen Messungen). Ohne o2-Bestätigung geht einmal eine Wiederholung raus; nach einer Bestätigung startet der nächste Block sofort.
- **80112-Popups**: räumt die SMS-Benachrichtigungen von 80112 automatisch weg; unbekannte Nachrichten von 80112 meldet die App als Warnung
- **Hintergrunddienst**: überwacht weiter, auch wenn die App geschlossen ist, mit einer kleinen Benachrichtigung

## Wie es gebaut ist

| Baustein | Aufgabe |
| --- | --- |
| `MainActivity` | zeigt die Messwerte des Dienstes, Knopf, Automatik-Schalter |
| `MonitorService` | Vordergrunddienst mit der Messschleife: prüft den Blockverbrauch im Sekundentakt bei Datenverkehr (sonst sparsam), misst regelmäßig die Geschwindigkeit und entscheidet über den Auto-Versand |
| `SmsNotifyListener` | nimmt die SMS-Popups von 80112 aus der Statusleiste und warnt bei unbekannten 80112-Nachrichten |

Gemessen wird über einen 200-KB-Download von `speed.cloudflare.com` (alle 15 Minuten bei Benutzung, alle 60 Minuten im Standby). Angezeigt wird der Median der letzten drei Downloads, sonst springt die Zahl zu sehr.

Hinweis zum Autostart: Nach einem Neustart startet der Dienst über `BootReceiver` nur, wenn Android den Hintergrundstart erlaubt. Manche Hersteller blocken das – die App startet dann beim nächsten Öffnen selbst neu (siehe `onCreate`).

## Berechtigungen

| Berechtigung | Wofür |
| --- | --- |
| `SEND_SMS` | das „Weiter" an 80112 |
| `READ_SMS` | den GB-Zähler aus den 80112-Bestätigungen |
| `READ_PHONE_STATE` | Netztyp anzeigen (5G/4G/…) |
| `FOREGROUND_SERVICE(_DATA_SYNC)` | die Überwachung im Hintergrund |
| `POST_NOTIFICATIONS` | die Benachrichtigung des Dienstes |
| Benachrichtigungszugriff | die 80112-Popups wegräumen und unbekannte Nachrichten melden |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Speed-Test |

## Datenschutz

Alles bleibt auf dem Gerät. Keine Konten, kein Tracking, keine Analyse - eigene Netzverbindungen gibt es nur für die Messungen (`speed.cloudflare.com`, Ping an `1.1.1.1`) und die Update-Prüfung (`api.github.com`, höchstens alle 6 Stunden). Die App hat nichts mit o2 oder Telefónica zu tun; 80112 ist bloß die offizielle Service-Nummer des Anbieters, die jeder selbst anrufen oder anschreiben kann.

## Updates

Die App prüft höchstens alle 6 Stunden (und auf Knopfdruck in den Einstellungen unter „Nach Updates suchen“) das neueste GitHub-Release. Gibt es eine neue Version, lädt sie das APK in den Cache und öffnet direkt den Android-Installer – ein Tipp auf „Aktualisieren“ genügt. Einmalig muss Android dafür „Aus dieser Quelle zulassen“ erlauben; danach läuft es automatisch weiter.

## Selbst bauen

Du brauchst JDK 17, die Android-Build-Tools (`aapt2`, `d8`, `apksigner`) und ein `android.jar`. Es gibt Skripte im Repo: `./build-fdroid.sh` (unsigned APK), `./build-aab.sh` (Play-Bundle) und `./test.sh` (Tests der SMS-Regeln, ohne Gerät). Oder von Hand:

1. Ressourcen kompilieren: `aapt2 compile --dir res -o res.zip`
2. Verknüpfen (erzeugt `gen/R.java` für Schritt 3): `aapt2 link -I android.jar --manifest AndroidManifest.xml --java gen -o base.apk --min-sdk-version 26 --target-sdk-version 36 --version-code 25 --version-name 3.4 res.zip`
3. Java übersetzen: `javac --release 8 -classpath android.jar -d classes $(find java gen -name '*.java')`
4. Dexen: `d8 --min-api 26 --lib android.jar --output dex $(find classes -name '*.class')`
5. `classes.dex` in `base.apk` packen und mit `apksigner` signieren

`app.properties` enthält `versionCode`, `versionName` und `minSdk` – sie gehören in Schritt 2 als Flags. Für ein neues Update: Version in `app.properties` anheben, committen, dann `./release.sh` – testet, baut, pusht und veröffentlicht das Release mit `netzmonitor.apk`.

Selbsttest der Logik: `./test.sh` kompiliert `SmsRules` samt `test/SmsFrom80112Test.java` und führt die Fälle aus (Absender-Erkennung, fremde SMS mit „80112" im Text werden nicht gelöscht).

## Lizenz

MIT, siehe [LICENSE](LICENSE).

---

Made with passion by Buddy
