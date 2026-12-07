<div align="center">

# ORBIT PKG SENDER

### Your PS4 package-transfer companion.

A clean Android app for discovering local PKG files, connecting to your PS4, and sending packages over your home network.

[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](#requirements)
[![Platform](https://img.shields.io/badge/Platform-PS4-003791?style=for-the-badge&logo=playstation&logoColor=white)](#requirements)
[![Build](https://img.shields.io/github/actions/workflow/status/bubbleyt702/ORBIT-PKG-SENDER/release.yml?branch=main&style=for-the-badge&label=build)](https://github.com/bubbleyt702/ORBIT-PKG-SENDER/actions)
[![Latest Release](https://img.shields.io/github/v/release/bubbleyt702/ORBIT-PKG-SENDER?style=for-the-badge)](https://github.com/bubbleyt702/ORBIT-PKG-SENDER/releases/latest)

**[Download latest APK](https://github.com/bubbleyt702/ORBIT-PKG-SENDER/releases/latest) · [View releases](https://github.com/bubbleyt702/ORBIT-PKG-SENDER/releases) · [Report a bug](https://github.com/bubbleyt702/ORBIT-PKG-SENDER/issues)**

</div>

---

## ✨ What ORBIT does

ORBIT helps you move your own PS4 PKG files from Android to a compatible PS4 receiver. It focuses on a straightforward workflow: find packages, connect to the console, queue what you want, and start the transfer.

- **Modern interface** — light and dark themes, with a Settings button in the header.
- **PS4 discovery** — checks your saved console address and configured Ethernet/Wi-Fi addresses; manual IP entry is available.
- **Downloads scanner** — searches the Android Downloads folder and its subfolders for `.pkg` files.
- **Duplicate filtering** — SHA-256 fingerprints help hide identical files.
- **Simple package list** — discovered entries show the package filename without extra technical clutter.
- **Structural checks** — checks PKG header and metadata ranges before a file can be queued.
- **Fixed FIFO queue** — selected packages are added to a persistent first-in, first-out queue.
- **Phone-side file hosting** — serves the selected PKG over HTTP so the PS4 can fetch it.
- **RPI transfer** — submits the hosted package to a compatible Remote Package Installer receiver.
- **Transfer recovery groundwork** — stores active task details and can re-check the same task instead of immediately submitting another.
- **Recent activity** — keeps a limited history of recent transfer events.

## 🚀 How the transfer works

```text
Android Downloads
       │
       ▼
Scan for .pkg files
       │
       ▼
Validate structure + identify duplicates
       │
       ▼
Select packages → FIFO queue
       │
       ▼
ORBIT hosts the selected PKG over HTTP
       │
       ▼
PS4 Remote Package Installer (RPI)
       │
       ▼
PS4 BGFT download task
```

The phone and PS4 need to be able to communicate over the same local network. During a transfer, keep ORBIT running until the PS4 has finished fetching the file; Android may restrict background activity if the app is closed or stopped.

## ⚙️ Requirements

- Android 8.0 or newer.
- A jailbroken/compatible PS4 setup with a supported RPI receiver.
- Phone and PS4 connected to the same reachable local network.
- Android **All files access** permission, so ORBIT can scan Downloads and its subfolders.
- Enough free storage on the PS4 for the package and installation process.

ORBIT does not include PKG files. You must provide packages you are authorized to use.

## 📦 Current feature status

| Feature | Status |
|---|---|
| Light and dark themes | Implemented |
| Settings entry point | Implemented |
| Recursive Downloads scan | Implemented |
| SHA-256 duplicate filtering | Implemented |
| Structural PKG validation | Implemented |
| Automatic PS4 discovery | Implemented |
| Manual PS4 IP entry | Implemented |
| Persistent FIFO queue | Implemented |
| Phone HTTP file server with Range support | Implemented |
| RPI task submission | Implemented and tested for a successful PS4 download |
| Active task persistence and recovery logic | Implemented; further console testing needed |
| Reliable title / firmware metadata extraction | Partial |
| Automatic next-package processing | Not yet implemented |
| Native GoldHEN/Mira payload delivery for BGFT fallback | Not implemented |

**Important:** A successful RPI submission or download does not mean the package has installed successfully. Confirm the download and installation state on the PS4 itself.

## 🧩 RPI first; BGFT fallback is not ready

ORBIT's current working transfer route uses RPI. The phone hosts the package, then sends RPI a URL that the PS4 can fetch.

The app also checks receiver endpoints, including GoldHEN's status endpoint. A **Connected** indicator means the configured PS4/RPI connection check succeeded; it does not mean ORBIT's native BGFT payload sender is available.

A future DPI-style fallback would require a PS4-side payload that loads the native BGFT and AppInstUtil libraries and registers the task on the console. ORBIT does **not** currently deliver that payload or implement this fallback. It must be developed and tested against the target GoldHEN and firmware versions before being described as supported.

Reference research: [DirectPackageInstaller](https://github.com/marcussacana/DirectPackageInstaller).

## 🔍 Validation notes

ORBIT's PKG validation is structural. It checks the package header and metadata bounds for consistency. It is **not** a Sony signature verification, decryption, or complete content-integrity check.

A SHA-256 value is used as a local file fingerprint for duplicate detection and recovery checks. By itself, it does not prove that a package is genuine or valid.

Package names are shown in the library. Additional metadata such as title, content ID, package type, and required firmware is not guaranteed to be available or fully decoded.

## 🛠️ Build and releases

This repository uses GitHub Actions to build and sign the Android APK. A GitHub Release is published only after the release workflow completes successfully.

- [Latest APK and release notes](https://github.com/bubbleyt702/ORBIT-PKG-SENDER/releases/latest)
- [Build workflow](https://github.com/bubbleyt702/ORBIT-PKG-SENDER/actions/workflows/release.yml)
- [All workflow runs](https://github.com/bubbleyt702/ORBIT-PKG-SENDER/actions)

Release version names follow this cycle:

```text
v1.0 → v1.1 → … → v1.12
    → v2.0 → … → v2.12
    → v3.0 → …
```

Android's internal `versionCode` increases monotonically and is independent of the displayed release name.

## 🐛 Bugs and feedback

Found a bug or have an improvement in mind? [Open an issue](https://github.com/bubbleyt702/ORBIT-PKG-SENDER/issues) and include:

- ORBIT app version.
- Android version and device model.
- PS4 firmware and GoldHEN version, if relevant.
- What you expected to happen and what actually happened.
- Relevant error text or a screenshot. Never post passwords, signing keys, or other secrets.

## 📄 Scope

ORBIT is an independent companion utility. It is not affiliated with or endorsed by Sony Interactive Entertainment. It does not provide game downloads, license bypasses, or PSN services.

<div align="center">

**ORBIT PKG SENDER**  
*Find it. Queue it. Send it.*

</div>
