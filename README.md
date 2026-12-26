# HomeLink — Private Family Network

HomeLink is a native Android (**Kotlin + Jetpack Compose + Material 3**) household communication, intercom, emergency alerting, two-way location sharing, and parent device management app backed by **Firebase Authentication**, **Cloud Firestore**, **Room SQLite**, and **Google Maps Platform**.

> **Note:** Although the prompt mentioned Flutter as an option, this AI Studio Android environment builds native Kotlin + Jetpack Compose applications directly. All features use native Android SDKs, Jetpack Compose, and real Firebase integrations with honest disclosures for external infrastructure (FCM, Storage, Cloud Functions, TURN servers).

## Key Modules
- **Authentication & Household Pairing:** Google Sign-In via Credential Manager, household creation, ZXing QR pairing, 6-digit PIN rotation, parent approval queue, and immutable audit trail.
- **Messaging & Voice Studio:** Real-time group and 1:1 chat, message search, pin/reply/delete, Photo Picker & SAF attachments, offline Room cache, and real `MediaRecorder` / `MediaPlayer` voice notes with waveform, speed control (`1x–2x`), mute, and in-app volume slider.
- **Walkie-Talkie & Calls:** Hold-to-talk PTT floor signaling with live `AudioRecord` RMS mic meter, speaker/earpiece toggle, and incoming/outgoing voice & video call signaling.
- **Two-Way Family Map:** Mutual GPS sharing via `FusedLocationProviderClient`, Google Maps Compose (when `MAPS_API_KEY` is configured in AI Studio Secrets) with an interactive Radar coordinate fallback, Room offline location queue & sync, `LIVE` vs `LAST KNOWN LOCATION` freshness badges, `geo:` navigation handoff, and Bluetooth/Nearby status.
- **Emergency SOS & Alerts:** SOS trigger with confirmation, alarm tone preview + Stop, optional GPS attachment, Test Alert mode, custom/urgent broadcasts, Acknowledge & Resolve workflow.
- **Parent Console & Mutual Assistance:** Device telemetry (battery, Android version, network, role), permission matrix editor, device revocation, real `DevicePolicyManager` status/`lockNow()`, Android Enterprise guide, real `MediaProjection` screen-share consent flow, and `CameraX` front/rear preview.
- **Family Hub & Settings:** Shared tasks, groceries, reminders, notes, events, Light/Dark theme, English / Hindi bilingual UI, live Android Permission Dashboard, and immutable security audit log.

See [`docs/ANDROID_ENTERPRISE_AND_SETUP.md`](docs/ANDROID_ENTERPRISE_AND_SETUP.md) for complete setup, WebRTC TURN cost notes, Android Enterprise provisioning, and testing instructions.
