# HomeLink — Android Enterprise, Firebase & WebRTC Setup Guide

## 1. What Is Live Right Now
- **Authentication:** Firebase Authentication with Google Sign-In via Jetpack Credential Manager (`GetSignInWithGoogleOption`).
- **Database:** Cloud Firestore Enterprise Edition (`ai-studio-android-homelink-2fb37f17-f955-45ce-8976-214e304be01f`) protected by hardened zero-trust rules in `/firestore.rules`.
- **Offline Cache:** Room SQLite (`HomeLinkDatabase`) queues GPS locations while offline and caches message history.
- **Native Android Hardware Integrations:** `FusedLocationProviderClient`, `LocationManager`, `BatteryManager`, `ConnectivityManager`, `MediaRecorder` / `MediaPlayer`, `AudioRecord` mic level metering, `ToneGenerator`, `NotificationCompat` channels, `MediaProjectionManager` consent flow, `CameraX` preview, `DevicePolicyManager` status & `lockNow()`, `PickVisualMedia` Photo Picker, `OpenDocument` SAF, and ZXing QR code generation.
- **Maps:** Google Maps Compose SDK with an automatic interactive radar coordinate fallback when `MAPS_API_KEY` is not yet configured.

## 2. Additional Firebase Console Setup Required for Full Production
The automated backend provisioning in this environment sets up **Firestore Enterprise** and **Google Sign-In**. To enable every extended cloud capability across remote networks, configure these in the Firebase Console:

1. **Firebase Cloud Messaging (FCM):** Enable FCM, add `firebase-messaging`, register device tokens, and send push notifications on new messages/SOS/calls when apps are backgrounded or killed.
2. **Firebase Storage:** Enable Storage and deploy Storage Security Rules scoped to `householdId` / `memberUids` to store binary voice-note `.m4a` files, photos, and documents.
3. **Firebase Cloud Functions:** Add server-side triggers for:
   - Dispatching high-priority FCM pushes when `messages` or `alerts` documents are created.
   - Server-side offline device monitoring and automated retention cleanup.
4. **Google Maps Android API Key:** Set `MAPS_API_KEY` in the **AI Studio Secrets panel** (never in `local.properties`) to activate live Google Maps street tiles in the Family Map screen.

## 3. WebRTC & TURN Server Requirements
Firestore `sessions` handles real-time signaling (`REQUESTED`, `ACCEPTED`, `ACTIVE`, `REJECTED`, `ENDED`) for voice calls, video calls, walkie-talkie floor control, screen sharing, and camera sharing.

For live cross-network media transport between phones behind symmetric NAT / cellular carriers:
- Deploy a **TURN/STUN server** (such as self-hosted `coturn` on a small VPS or a managed service like Cloudflare Calls / Twilio Network Traversal / Xirsys).
- **Cost implications:** STUN is free/negligible. TURN relays encrypted media traffic when direct P2P fails (~20–30% of mobile calls). Self-hosted `coturn` on a small VPS typically costs $5–$20/month plus egress bandwidth (~$0.01–$0.09/GB depending on region; video calls consume ~0.5–1.5 GB/hour).

## 4. Android Enterprise Device Owner Enrollment Guide
Ordinary app installation **never** prevents a user from uninstalling an app or allows silent remote control.

For household-owned devices where full `DevicePolicyManager` capabilities are intentionally desired:
1. Inform the device user clearly before provisioning.
2. Back up data and **factory-reset** the target Android phone.
3. Provision `com.aistudio.homelink.kqxmrw/.admin.HomeLinkDeviceAdminReceiver` during initial Android Enterprise QR provisioning (or for dedicated test phones via `adb shell dpm set-device-owner com.aistudio.homelink.kqxmrw/.admin.HomeLinkDeviceAdminReceiver`).
4. Once provisioned, `isDeviceOwnerApp()` returns `true` and `lockNow()` and enterprise policy extensions become active.

## 5. Background Execution & System Restrictions
- Android restricts unrestricted background tasks after **force-stop**, reboot (until unlocked), and aggressive OEM battery savers.
- High-priority FCM pushes and properly declared foreground services (`location`, `microphone`, `camera`, `mediaProjection`) are required for reliable background delivery and active sessions.
- HomeLink **never** secretly activates the camera/microphone, hides screen-capture notifications, silently overrides volume/DND, or injects unauthorized taps/keystrokes.

## 6. Two-Device Verification Checklist
1. Install the APK on Phone A (Parent) and Phone B (Family Member) and sign in with Google on both.
2. On Phone A, create a household and note the Invite Code + 6-digit Pairing PIN (or QR code).
3. On Phone B, select **Join Device**, submit the code & PIN, then approve Phone B from Phone A's **Console**.
4. Send `"HELLO"` from Phone A and verify real-time arrival on Phone B.
5. Share GPS location on both phones; verify both pins appear on the Family Map with freshness (`LIVE` vs `LAST KNOWN LOCATION`) and accuracy badges.
6. Disconnect internet on Phone B, tap **Share My Location**, verify the pending Room offline queue count increments, reconnect, and tap **Sync Now**.
7. Test SOS alert, Acknowledge, Resolve, Voice Note recording/playback, Walkie-Talkie PTT floor, and MediaProjection / CameraX consent flows.

## 7. Build Commands
- Debug APK: `./gradlew :app:assembleDebug`
- Release APK / Bundle: `./gradlew :app:assembleRelease` (configure signing credentials via environment variables — never commit keys or secrets).
- Security rules test suite: `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`
