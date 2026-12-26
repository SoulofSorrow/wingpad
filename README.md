# WingPad

An Android app that turns a phone or tablet into a second cockpit panel for Star Citizen. German: [README.de.md](README.de.md)

This project is unofficial and independent. It is neither endorsed nor supported by Roberts Space Industries or Cloud Imperium Games.

## Screenshots

| Split: cockpit and deck | Deck |
| --- | --- |
| ![Split: cockpit and deck](docs/images/split.jpg) | ![Deck](docs/images/deck.jpg) |
| **Missile alert** | **Pilot** |
| ![Missile alert](docs/images/alert.jpg) | ![Pilot](docs/images/pilot.jpg) |

Demo data on a tablet, German version. The app is also available in English.

## What it does

- **Cockpit:** heading, speed, altitude, climb, G-force, boost, shields per face, hull, fuel, warning lamps, quantum drive, weapons, power systems.
- **Deck:** buttons for the actions the game offers, on nine editable pages and any number of your own (**+**). Buttons for ship systems show the real state reported by the game. The page follows what you are doing.
- **Pilot:** location, tracked contract, credits, CrimeStat and vital signs.
- **Split:** on tablets, cockpit and deck on one screen.
- **Tech:** frame rate, ping, packet loss, server load and shard, with a verdict on what slows the game down.
- **Together with WingView:** the cockpit leaves out the panels that WingView shows on the PC, and shows them again without WingView. You can edit your own deck pages in WingView with mouse and keyboard.
- **Alerts:** sound and a pulsing frame for missiles, hits, going down, low shields, low fuel and the end of a quantum jump.
- **Your layout:** press **Edit** to move buttons and instruments, change their size, add or remove them, and share out the split view.
- **Banner:** drawn for this app, or your own picture (**Settings**). The picture stays on the device.
- **Demo:** everything can be tried without the game.

The app connects directly to the telemetry service of the game over your home network. No extra program runs on the PC.

## Requirements

- Android 8.0 or later.
- A Star Citizen version with the telemetry service (built against the schema of Alpha 5.0.0).
- Phone and PC in the same trusted network.

## Set up

1. In the game, open **Options > Comms, FOIP, VR & Head Tracking** and scroll to the end.
2. Set **Game Telemetry** and **Game Telemetry Actions** to **Yes**.
3. Set **Local Services Access** to **External**.
4. Click **Game Telemetry Passphrase** to copy the passphrase.
5. For the tech screen, set **Game Telemetry Debug Info** to **Yes**.
6. Allow the game in the Windows firewall for private networks (TCP port 2942).
7. In the app, open **Settings**, press **Find PC** or enter the PC address (`ipconfig` shows it), enter the passphrase, and press **Save and connect**.

## Limits and data

- The game does not encrypt the connection. Anyone in the same network could read the passphrase and send actions. The app refuses public addresses. Use it only in a network you trust.
- Telemetry is shown and never stored or passed on. The passphrase is stored encrypted on the phone. There is no account, server or tracking.
- The app never sends an action by itself.
- Eject, emergency exit, self destruct, jettison and switching the IFCS core need a press of 1.5 seconds.
- The app has been tested against a mock of the game, not against the game itself.
- Help and questions about privacy: [open an issue on GitHub](https://github.com/SoulofSorrow/wingpad/issues). Issues are public, so never write your passphrase there.

## Build

Needs JDK 17 or later and the Android SDK (platform 37.2). `make` finds both in their usual folders.

```bash
make test
make build     # app/build/outputs/apk/release/app-release.apk
make mock      # fake game on port 2942, passphrase "demo"
```

Without a key of your own, the debug key of your computer signs the APK. Android installs an update only if the same key signed it. See [docs/operations.md](docs/operations.md).

## License

Own code: [MIT](LICENSE). The protocol files are under the [Star Citizen Developer Terms and Licence](third_party/star-citizen/LICENSE), which allows free, non-commercial Star Citizen projects only. The typeface Saira is under the [SIL Open Font License](third_party/saira/OFL.txt). The icons on the buttons are from Material Design Icons by Pictogrammers under the [Apache License 2.0](third_party/material-design-icons/APACHE-2.0.txt).
