# ORBIT PKG SENDER

An original Android companion project for managing PS4 PKG files over a local network.

## Current implementation status

The current implementation includes the light-theme Downloads scanner, recursive PKG discovery, SHA-256 duplicate filtering, structural PKG validation, PS4 auto-discovery, an HTTP file server with range support, RPI submission to PS4 BGFT, persistent FIFO queue state, limited transfer history, and detailed error reporting.

The app now polls the RPI `/api/get_task_progress` endpoint and displays reported download percentage, transferred bytes, speed, and remaining time when the receiver provides valid totals. It persists the active BGFT task ID and source file so it can restore the same task after an app restart. If the PS4 or RPI becomes unreachable, ORBIT retries progress checks against that same task and never blindly registers a replacement. If the phone's local IP changes or the source file is missing/changed, recovery stops and asks for attention rather than risking a duplicate task.

PKG identification currently extracts the Title ID when it is present in the header Content ID. The RPI receiver can additionally return the package title from PS4-side metadata when a transfer is registered. Package type inferred from filenames remains explicitly a hint; required firmware and full package metadata are not yet reliably exposed by the Android scanner. Structural validation is not a Sony signature check and does not prove every package payload is valid.

## Requirements planned for the sender

- Android 8.0 or newer.
- A PS4 and phone on the same local network.
- A compatible Remote Package Installer receiver running on the PS4.
- Sufficient PS4 storage for the package and installation process.

## Protocol research

The original legacy RPI interface documents `POST /api/install` on port `12800`, using a JSON body with `type: "direct"` and a `packages` URL array. It returns a task identifier that can be queried through `/api/get_task_progress`.

The phone must host the selected package over HTTP so the PS4 can fetch it. The RPI receiver must be active and able to reach the phone.

### DPI-style BGFT fallback

DirectPackageInstaller's documented fallback order is RPI first, etaHEN second, then a PS4-side payload delivered through the GoldHEN/Mira payload loader. Its PS4 payload loads the native BGFT and AppInstUtil libraries and registers/starts the download task on the console. BGFT itself is never called directly by the Android app.

Reference implementation: [DirectPackageInstaller](https://github.com/marcussacana/DirectPackageInstaller), especially `Tasks/Installer.cs`, `Host/PayloadService.cs`, and the `Payload/` source directory.

ORBIT currently has DPI-style receiver health checks for the RPI API, etaHEN, and GoldHEN's `/status` endpoint. **The PS4 payload delivery, BGFT task registration, package metadata handoff, and task-progress tracking are not implemented yet.** A reachable `/status` endpoint is only a readiness signal; it does not mean ORBIT has submitted a BGFT task.

The payload path must be built and validated for the target GoldHEN/firmware combination before ORBIT can claim working BGFT fallback. Do not fall back to BGFT after RPI has accepted a task unless the accepted task has been reconciled, to avoid duplicate submissions.

Package metadata will be shown only when reliably available. Filename-derived hints must be labelled as estimates. A local SHA-256 fingerprint does not prove package validity unless compared with a trusted expected hash.

## Build and releases

GitHub Actions builds the Android APK and creates a GitHub Release only after a successful build. Release tags follow this sequence:

`v1.0` → `v1.1` → … → `v1.12` → `v2.0` → … → `v2.12` → `v3.0` → …

The Android `versionCode` remains monotonically increasing even when the displayed version name rolls over.

## Scope

Use ORBIT only with packages and consoles you are authorized to manage. ORBIT does not provide game downloads, license bypasses, or PSN services.
