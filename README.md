# NetzMonitor

Eine schlanke Android-App, die deine Mobilfunk-Verbindung im Blick behält: Geschwindigkeit (Download & Upload), Ping, Datenverbrauch – und die auf Wunsch automatisch das Wort **„Weiter"** an die o2-Service-Nummer **80112** schickt, wenn das Netz zu langsam wird (für Tarife mit „Unbegrenzt on demand", bei denen jedes „Weiter" 1 GB Highspeed-Volumen nachbucht).

Kein Gradle, keine Drittanbieter-Bibliotheken – reines Java gegen das Android-Framework.

## Funktionen

- **Live-Messung**: Download-, Upload-Geschwindigkeit und Ping
- **Datenverbrauch** seit dem letzten Neustart (Android `TrafficStats`)
- **GB-Zähler**: zählt die „Zusatzvolumen aktiviert"-Bestätigungen von 80112 seit Mitternacht
- **Weiter-Knopf**: sendet „Weiter" per SMS an 80112 (nutzt die Standard-SMS-SIM)
- **Automatik**: schickt „Weiter" selbstständig, wenn das Netz unter 1,5 Mbps fällt – höchstens alle 15 Minuten
- **Hintergrunddienst**: die Überwachung läuft mit einer kleinen Benachrichtigung weiter, auch wenn die App geschlossen ist

## Funktionsweise

| Baustein | Aufgabe |
| --- | --- |
| `MainActivity` | UI: zeigt die Messwerte des Dienstes, Knopf, Automatik-Schalter |
| `MonitorService` | Vordergrunddienst: messend in einer eigenen Schleife, aktualisiert die Benachrichtigung, entscheidet über den Auto-Versand |

Gemessen wird über einen kleinen Download (`speed.cloudflare.com`), der Upload über einen 256-KB-POST – die Anzeige nutzt den Median der letzten drei Download-Messungen, damit die Zahl nicht springt.

## Berechtigungen

| Berechtigung | Wofür |
| --- | --- |
| `SEND_SMS` | das „Weiter" an 80112 |
| `READ_SMS` | den GB-Zähler aus den 80112-Bestätigungen |
| `READ_PHONE_STATE` | Netztyp anzeigen (5G/4G/…) |
| `FOREGROUND_SERVICE(_DATA_SYNC)` | die Überwachung im Hintergrund |
| `POST_NOTIFICATIONS` | die kleine Benachrichtigung des Dienstes |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Speed-Test |

## Datenschutz

Alles bleibt auf dem Gerät: keine Konten, kein Tracking, keine Analyse. Die einzige Netzverbindung neben deinen normalen SMS sind die Speed-Tests an `speed.cloudflare.com`. Die App steht in keiner Verbindung zu o2/Telefónica – 80112 ist nur die offizielle Service-Nummer des Anbieters.

## Selbst bauen

Voraussetzungen: JDK 17, Android-SDK-Build-Tools (`aapt2`, `d8`, `apksigner`) und ein `android.jar`. Ohne Gradle:

1. Ressourcen kompilieren: `aapt2 compile --dir res -o res.zip`
2. Verknüpfen: `aapt2 link -I android.jar --manifest AndroidManifest.xml -o base.apk res.zip`
3. Java übersetzen: `javac --release 8 -classpath android.jar -d classes $(find java -name '*.java')`
4. Dexen: `d8 --min-api 26 --lib android.jar --output dex $(find classes -name '*.class')`
5. `classes.dex` in `base.apk` packen, mit `apksigner` signieren

(`app.properties` enthält `versionCode`, `versionName` und `minSdk`.)

## Lizenz

MIT – siehe [LICENSE](LICENSE).
