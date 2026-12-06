# ORBIT PKG SENDER

An Android companion for sending locally stored PS4 PKG files to a jailbroken PS4 over your local network using the Remote Package Installer (RPI) protocol.

## Current implementation status

The first project commit establishes the Android app, folder-based PKG discovery, duplicate filtering, a user-controlled selection queue, and the GitHub Actions release pipeline. Transfer execution and receiver-specific progress handling are being implemented separately and must be tested against a real PS4 before being marked stable.

## Requirements

- Android 8.0 or newer.
- A PS4 on the same local network with a compatible Remote Package Installer receiver running on port 12800.
- The phone and PS4 must be able to reach each other over the LAN.
- Enough free space on the PS4 for the package and its installation process.

## How it works

1. Select the Downloads folder in ORBIT.
2. ORBIT scans that folder and its subfolders for `.pkg` files.
3. Review discovered packages and select the ones to queue.
4. Connect to the PS4 on the same local network.
5. ORBIT serves the selected file from the phone and submits its URL to the PS4 RPI receiver.
6. The PS4 performs the download and installation. Progress is shown only when the receiver exposes it.

## Compatibility notes

- The verified legacy RPI interface uses `POST /api/install` on port `12800`, with a JSON body containing `type: "direct"` and a `packages` URL array.
- The receiver returns a task identifier that can be queried through `/api/get_task_progress`.
- RPI must be running and able to reach the phone's temporary HTTP file server.
- BGFT is a native PS4 service, not a confirmed general-purpose HTTP endpoint. ORBIT does not fake a BGFT fallback. A BGFT adapter will only be added if a reliable, compatible interface is verified.
- Package metadata such as content ID, title, type, and firmware requirement is shown only when it can be read reliably. Filename-derived guesses are labelled as such.
- A locally calculated SHA-256 is an integrity fingerprint. It does not prove that a package is valid unless it is compared with a trusted expected hash.

## Build

Open the project in Android Studio or run:

```bash
./gradlew assembleDebug
```

The GitHub Actions workflow builds the APK and publishes a GitHub Release only after a successful build. Release tags follow the requested sequence:

`v1.0` → `v1.1` → … → `v1.12` → `v2.0` → … → `v2.12` → `v3.0` → …

Android's internal `versionCode` remains monotonically increasing even when the displayed version name rolls over.

## Safety and scope

Use ORBIT only with packages and consoles you are authorized to manage. ORBIT does not provide game downloads, license bypasses, or PSN services.
