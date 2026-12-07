# OPPO A16 — Android shell smoke test

This checklist is for the first physical-device validation of the VYRON AI Android shell. It does not validate AI inference.

## Before installation

- [ ] Download the `VYRON-AI-android-debug` artifact from the successful Android Actions run.
- [ ] Extract the ZIP and locate `app-debug.apk`.
- [ ] On the phone, confirm Settings → About device → Android version.
- [ ] Record free internal storage before installation.
- [ ] Keep the phone charged above 30% during testing.

## Install and launch

- [ ] Transfer the APK to the phone using USB or another trusted local transfer method.
- [ ] If prompted, allow installation from the file manager/browser used to open the APK.
- [ ] Install the APK and launch VYRON AI.
- [ ] Confirm the app opens without crashing.
- [ ] Confirm the title, offline-shell notice, chat area, message field, and Send button are visible.
- [ ] Rotate the phone if supported by the device settings and check that the layout remains usable.
- [ ] Close and reopen the app; note that chat history is currently in-memory and is not expected to persist.

## Basic interaction

- [ ] Send a short message such as `Hello VYRON`.
- [ ] Confirm the user message appears in the chat.
- [ ] Confirm the response clearly states that no on-device model is connected.
- [ ] Try sending an empty message; it should not add a blank chat entry.
- [ ] Try a longer message and check that the chat remains scrollable and the input remains usable.

## Offline and permissions check

- [ ] Enable airplane mode, then explicitly confirm Wi-Fi and mobile data are off.
- [ ] Launch the app and repeat the basic interaction.
- [ ] Confirm the shell still opens and displays its placeholder response.
- [ ] In Android App info → Permissions, confirm no network-related permission is requested.
- [ ] Do not interpret the placeholder response as proof of offline AI inference.

## Record results

| Field | Result |
|---|---|
| Device | OPPO A16 |
| Installed Android version | Pending device-owner confirmation |
| RAM configuration | 4 GB (reported target configuration) |
| Free storage before install | Not recorded |
| APK version/build | Debug CI artifact |
| Install successful | Pending |
| Launch successful | Pending |
| Chat UI interaction | Pending |
| Airplane-mode shell check | Pending |
| Crash or layout issues | Pending |

## Exit criteria

The shell-validation phase is complete only after installation, launch, chat interaction, and airplane-mode shell checks are performed on the physical phone and the results above are recorded. This does not authorize an offline-AI claim or runtime/model selection.
