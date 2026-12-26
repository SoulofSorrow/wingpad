# WingPad

Eine Android-App, die Handy oder Tablet zum zweiten Cockpit-Panel für Star Citizen macht. Englisch: [README.md](README.md)

Dieses Projekt ist inoffiziell und unabhängig. Es wird von Roberts Space Industries und Cloud Imperium Games weder unterstützt noch empfohlen.

## Bilder

| Geteilt: Cockpit und Deck | Deck |
| --- | --- |
| ![Geteilt: Cockpit und Deck](docs/images/split.jpg) | ![Deck](docs/images/deck.jpg) |
| **Raketenalarm** | **Pilot** |
| ![Raketenalarm](docs/images/alert.jpg) | ![Pilot](docs/images/pilot.jpg) |

Demo-Daten auf einem Tablet.

## Was sie kann

- **Cockpit:** Kurs, Tempo, Höhe, Steigen, G-Kraft, Boost, Schilde je Seite, Hülle, Treibstoff, Warnlampen, Quantum-Antrieb, Waffen, Energiesysteme.
- **Deck:** Tasten für die Aktionen, die das Spiel anbietet, auf neun anpassbaren Seiten und beliebig vielen eigenen (**+**). Tasten für Schiffssysteme zeigen den echten Zustand aus dem Spiel. Die Seite folgt deiner Situation.
- **Pilot:** Ort, verfolgter Auftrag, Credits, CrimeStat und Vitalwerte.
- **Geteilt:** auf Tablets Cockpit und Deck auf einem Bildschirm.
- **Technik:** Bildrate, Ping, Paketverlust, Serverlast und Shard, dazu eine Einschätzung, was das Spiel bremst.
- **Gemeinsam mit WingView:** Das Cockpit lässt die Anzeigen weg, die WingView auf dem PC zeigt. Ohne WingView sind sie wieder da. Deine eigenen Deck-Seiten kannst du in WingView mit Maus und Tastatur bearbeiten.
- **Alarme:** Ton und pulsierender Rand bei Raketen, Treffern, Kampfunfähigkeit, schwachen Schilden, wenig Treibstoff und kurz vor Ende eines Quantum-Sprungs.
- **Dein Layout:** Mit **Bearbeiten** verschiebst du Tasten und Anzeigen, änderst ihre Größe, fügst sie hinzu oder entfernst sie und teilst die geteilte Ansicht neu auf.
- **Banner:** für diese App gezeichnet oder dein eigenes Bild (**Optionen**). Das Bild bleibt auf dem Gerät.
- **Demo:** Alles lässt sich ohne das Spiel ausprobieren.

Die App verbindet sich über dein Heimnetz direkt mit dem Telemetrie-Dienst des Spiels. Auf dem PC läuft kein Zusatzprogramm.

## Voraussetzungen

- Android 8.0 oder neuer.
- Eine Star-Citizen-Version mit Telemetrie-Dienst (gebaut gegen das Schema von Alpha 5.0.0).
- Handy und PC im selben vertrauenswürdigen Netzwerk.

## Einrichten

1. Öffne im Spiel **Options > Comms, FOIP, VR & Head Tracking** und scrolle ans Ende.
2. Stell **Game Telemetry** und **Game Telemetry Actions** auf **Yes**.
3. Stell **Local Services Access** auf **External**.
4. Klick auf **Game Telemetry Passphrase**, um die Passphrase zu kopieren.
5. Stell für die Technikseite **Game Telemetry Debug Info** auf **Yes**.
6. Erlaube das Spiel in der Windows-Firewall für private Netzwerke (TCP-Port 2942).
7. Öffne in der App **Optionen**, tippe auf **PC suchen** oder trag die Adresse des PCs ein (`ipconfig` zeigt sie), trag die Passphrase ein und tippe auf **Speichern und verbinden**.

## Grenzen und Daten

- Das Spiel verschlüsselt die Verbindung nicht. Wer im selben Netzwerk ist, könnte die Passphrase mitlesen und Aktionen senden. Die App lehnt öffentliche Adressen ab. Nutze sie nur in einem Netzwerk, dem du vertraust.
- Telemetrie wird angezeigt und nie gespeichert oder weitergegeben. Die Passphrase liegt verschlüsselt auf dem Handy. Es gibt kein Konto, keinen Server und kein Tracking.
- Die App sendet nie von selbst eine Aktion.
- Schleudersitz, Notausstieg, Selbstzerstörung, Frachtabwurf und das Schalten des IFCS-Kerns brauchen 1,5 Sekunden Druck.
- Die App wurde gegen eine Nachbildung des Spiels getestet, nicht gegen das Spiel selbst.
- Hilfe und Fragen zum Datenschutz: [Issue auf GitHub öffnen](https://github.com/SoulofSorrow/wingpad/issues). Issues sind öffentlich, schreibe dort also nie deine Passphrase hinein.

## Bauen

Nötig sind JDK 17 oder neuer und das Android SDK (Plattform 37.2). `make` findet beides in den üblichen Ordnern.

```bash
make test
make build     # app/build/outputs/apk/release/app-release.apk
make mock      # nachgebildetes Spiel auf Port 2942, Passphrase "demo"
```

Ohne eigenen Schlüssel signiert der Debug-Schlüssel deines Rechners die APK. Android installiert ein Update nur, wenn derselbe Schlüssel es signiert hat. Siehe [docs/operations.md](docs/operations.md).

## Lizenz

Eigener Code: [MIT](LICENSE). Die Protokolldateien stehen unter der [Star Citizen Developer Terms and Licence](third_party/star-citizen/LICENSE), die nur kostenlose, nicht kommerzielle Star-Citizen-Projekte erlaubt. Die Schrift Saira steht unter der [SIL Open Font License](third_party/saira/OFL.txt). Die Symbole auf den Tasten stammen aus Material Design Icons von Pictogrammers und stehen unter der [Apache License 2.0](third_party/material-design-icons/APACHE-2.0.txt).
