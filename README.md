# Fugue

<p align="center">
  <img src="docs/icon_round.png" alt="Fugue app icon" width="144"/>
</p>

A Wear OS companion app for [Tractive](https://tractive.com) GPS pet trackers. Fugue turns your watch into a pointing compass: it shows the direction and distance to your animal relative to your exact position, updating in real time as you rotate your wrist.

## Features

- **Compass dial** — a live rotating compass ( driven by the watch's rotation vector sensor: accelerometer + gyroscope + magnetometer) with a marker pointing toward your pet. North stays pinned to geographic north as you turn your wrist.
- **Distance & direction** — great-circle distance (Haversine) and bearing from your watch's GPS position to the tracker's last reported position, plus a plain-language hint ("ahead, to your right", "behind you"...).
- **Live mode toggle** — enable/disable Tractive's live tracking mode directly from the watch. While live is on, Fugue polls the tracker position every 3 seconds for near-real-time updates.
- **Multi-pet support** — sign in once, pick which animal to track.
- **On-watch login** — enter your Tractive credentials directly on the watch; they are stored encrypted in DataStore and never leave the device except to authenticate with the Tractive API.

## How it works

Fugue talks to the unofficial Tractive REST API (`https://graph.tractive.com/4/`), the same endpoints reverse-engineered by the excellent [zhulik/aiotractive](https://github.com/zhulik/aiotractive) Python client:

| Action | Endpoint |
|---|---|
| Authenticate | `POST auth/token` (`grant_type: tractive`) |
| List pets | `GET user/{id}/trackable_objects` → `GET trackable_object/{id}` |
| Pet position | `GET device_pos_report/{tracker_id}` |
| Battery | `GET device_hw_report/{tracker_id}/` |
| Live tracking | `GET tracker/{id}/command/live_tracking/on\|off` |

Position relative to you is computed on-device:

- **Yours**: `FusedLocationProviderClient` (GPS, high accuracy, ~5 s interval)
- **Theirs**: Tractive `device_pos_report` (`latlong: [lat, lon]`)
- **Heading**: `Sensor.TYPE_ROTATION_VECTOR` with a low-pass filter for smooth dial rotation

```
bearing (initial great-circle)  →  angle from you to your pet, 0° = North
distance (Haversine)            →  meters between you and your pet
dial rotation                   →  -deviceHeading (N stays geographic)
pet marker                      →  bearingToPet - deviceHeading
```

## Requirements

- A Wear OS 3+ watch (API 30+) with GPS and a magnetometer/rotation sensor
- A Tractive tracker with an active subscription
- Your Tractive account credentials

## Build

Open the project in Android Studio (Ladybug or newer) and run on a device or emulator, or:

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The Android SDK must provide platform `android-36` and build-tools `36.0.0`.

## Local configuration file (testing)

Instead of typing your Tractive credentials on the watch, you can drop a
`fugue.properties` file on the device. **If the file exists, it is used at
startup, ahead of the on-screen login and stored credentials.**

```properties
email=you@example.com
password=your-tractive-password
# optional: go straight to the compass, skipping pet selection
#tracker_id=abcdef123456
#pet_name=Rex
```

Push it with the provided script (debug builds only, uses `adb run-as` so it
works on every Android version), then relaunch the app:

```bash
cp fugue.properties.example fugue.properties   # then edit in your credentials
./scripts/push-config.sh                       # pushes and force-stops the app
```

When the compass is fed from the file, a discreet `via fugue.properties`
caption appears under the animal's name. The paths searched are logged in
Logcat under the `FugueFileConfig` tag.

To go back to manual login:

```bash
adb shell run-as fr.fugue.wear rm files/fugue.properties
```

Note: signing in from the file also stores the credentials in the app's
DataStore, so use **Sign out** (or clear the app's data) to fully remove them.
The file holds your password in clear text inside the app's private storage:
do not commit it (`fugue.properties` is git-ignored) and prefer a test account.

## Project structure

```
app/src/main/java/fr/fugue/wear/
├── data/
│   ├── TractiveApiService.kt    # Retrofit interface for the Tractive REST API
│   ├── TractiveRepository.kt    # Auth, pets, position, live-tracking commands
│   ├── AuthManager.kt           # Credential/token storage (DataStore)
│   └── models/TractiveModels.kt # Serializable API models
├── sensors/CompassSensorManager.kt  # Rotation vector → heading Flow
├── location/LocationHelper.kt       # GPS location + Haversine/bearing math
└── ui/
    ├── FugueViewModel.kt        # App state, live polling loop
    ├── FugueApp.kt              # Screen routing
    ├── LoginScreen.kt           # Tractive credentials entry
    ├── PetSelectionScreen.kt    # Pick which animal to track
    ├── CompassScreen.kt         # Main screen: dial, distance, live toggle
    ├── components/CompassDial.kt# The rotating compass canvas
    └── theme/Theme.kt           # Dark "field green" Wear Material3 theme
```

## Disclaimer

This project is **not affiliated with Tractive GmbH**. It relies on their private API, which may change or break at any time. An active Tractive subscription is required to use the live tracking features. Use responsibly and never rely solely on this app for your pet's safety.

Inspired by [zhulik/aiotractive](https://github.com/zhulik/aiotractive).
