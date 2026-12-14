# GeminiWake

**Hey Google and ColorGoogle recovery for Android — designed for Chinese ColorOS.**

GeminiWake is an independent Android companion app developed for my OnePlus 13 (PJZ110) running ColorOS 17 CN. It brings back hands-free access to Google Gemini and helps keep ColorGoogle's Circle to Search agent working without repeatedly connecting a computer.

[Download APK / Releases](https://github.com/wskakuj/GeminiWake/releases) · [v0.4.4](https://github.com/wskakuj/GeminiWake/releases/tag/geminiwake-v0.4.4) · [ColorGoogle](https://github.com/joeyandu/ColorGoogle)

> The application interface is currently available in Polish only. Developers are welcome to use this project as a reference for a similar app or a localized fork, subject to the applicable licenses.

## Features

| Feature | What it does |
| --- | --- |
| Hey Google | Detects the wake phrase locally and requests a Google Gemini voice session. |
| Background listening | Uses a microphone foreground service and resumes recognition after assistant activity ends. |
| Driver mode | Listens only while a selected paired Bluetooth hands-free (HFP) device is connected; releases the microphone and model on disconnect. |
| ECO mode | Optional experimental energy gate that reduces decoding during quiet periods; battery savings are not established. |
| Boot resume | Opt-in recovery after the first unlock, with notification, visible resume panel or optional local ADB start without a window. |
| Google service repair | Restores an empty Google voice interaction service setting when Google is already configured as assistant. |
| ColorGoogle recovery | Restarts or reconnects the Circle to Search agent through authenticated local Wireless ADB. |
| Dashboard | OLED, light and system themes, listening status, session statistics and sensitivity controls. |
| Updates | Optional GitHub release checks and verified APK updates, subject to Android installation policy. |

No root, Magisk, Shizuku or unlocked bootloader is required.

## Why use it with ColorGoogle?

ColorGoogle handles the system trigger for Circle to Search. GeminiWake handles voice activation and optional recovery of the ColorGoogle agent.

A useful setup on ColorOS CN is:

- Hold Power: Circle to Search (configured in ColorGoogle).
- Say Hey Google: Gemini (handled by GeminiWake).
- Hold Power + Volume Up: power menu (configured in ColorOS).

GeminiWake does not replace ColorGoogle or implement the power-button trigger itself.

### Local ADB recovery

After one-time pairing and permission setup, GeminiWake can temporarily enable Wireless debugging when needed, discover the local TLS port, connect to the same phone over loopback, and start the ColorGoogle agent from its installed APK. It checks the returned agent status rather than assuming success.

It supports manual forced reconnection and opt-in automatic recovery, including recovery after power saver ends. Failed automatic attempts are bounded; a notification can report failure. If GeminiWake enabled Wireless debugging itself, it attempts to turn it off afterwards. Its pairing identity is encrypted using Android Keystore-backed protection. There is no general-purpose shell interface.

## Installation

1. Download the GeminiWake APK from [Releases](https://github.com/wskakuj/GeminiWake/releases) and install it on the phone.
2. Install Google and Gemini, and configure Google as the system assistant. On ColorOS CN this may require ADB.
3. Open GeminiWake and grant microphone and notification permissions.
4. Allow background activity and auto-launch in ColorOS if available.
5. Start listening and say **Hey Google**. Use test mode to tune detection without opening Gemini.

### Optional ColorGoogle and assistant recovery setup

Install and configure ColorGoogle separately first. Enable USB debugging and grant GeminiWake the optional secure-settings permission from an authorized computer:

```sh
adb shell pm grant pl.wskakuj.geminiwake android.permission.WRITE_SECURE_SETTINGS
```

This is a powerful permission and is not required for basic wake-word recognition.

For ColorGoogle recovery, enable Wi-Fi and Wireless debugging, open Android's pairing-code screen, and enter the pairing port and six-digit code in GeminiWake. Enable automatic ColorGoogle recovery and test manual repair. The initial pairing is user-authorized; subsequent recovery does not require a computer, but does require Wi-Fi and valid pairing.

Enable the optional Google service repair if ColorOS clears the voice interaction service. It only repairs an empty service setting when the expected Google assistant is already selected; it does not replace another assistant.

To revoke the optional permission:

```sh
adb shell pm revoke pl.wskakuj.geminiwake android.permission.WRITE_SECURE_SETTINGS
```

Disable recovery in the app and remove its Wireless debugging pairing if you no longer want to use it.

### Boot resume and driver mode

Enable boot resume before starting a normal listening session. Microphone resume is intended for after the first unlock, not before it. Depending on the selected options and Android restrictions, resume may use a notification action, a visible panel (requires display-over-other-apps permission), or the paired local ADB connection. If automatic resume fails, use the notification or open the app.

For driver mode, grant Nearby devices permission, select a paired HFP device and arm listening. The app waits for that device to connect without continuously recording audio.

## Privacy and limitations

- Wake-word recognition runs locally using sherpa-onnx. GeminiWake does not store or upload microphone audio. Gemini itself may use the internet.
- Internet access is used for updates and local ADB integration.
- Background microphone access, lock-screen assistant launch, automatic startup and Wireless debugging depend on Android and OEM restrictions. Force-stop, missing Wi-Fi, revoked permissions or network filtering can prevent recovery.
- Audio activity is used to infer when the assistant session ends; it is not direct knowledge of Gemini's UI state.
- Continuous listening consumes power. ECO mode may miss quiet speech.
- Developed for OnePlus 13 PJZ110 / ColorOS 17 CN; other devices and ROM versions are not guaranteed compatible.
- Android 12L (API 32) or later, ARM64. Polish UI only.

## Source and build

The GeminiWake application lives in the separate `gemini-wake/` subproject. The parent GPTWake project is retained as upstream reference; it is not the GeminiWake APK.

Use the [v0.4.4 source tree](https://github.com/wskakuj/GeminiWake/tree/geminiwake-v0.4.4/gemini-wake) for this version.

Build from the matching source checkout with JDK 21 and Android SDK 36:

```sh
./gradlew -p gemini-wake --no-daemon assembleDebug
```

## Credits and licensing

GeminiWake is GPL-3.0-only. The parent [GPTWake](https://github.com/suddenBook/GPTWake) project retains its Apache-2.0 license.

Thanks to [ColorGoogle](https://github.com/joeyandu/ColorGoogle), MindTrigger Assist, [MiCTS](https://github.com/parallelcc/MiCTS), [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) and [LibADB Android](https://github.com/MuntashirAkon/libadb-android) and their contributors. GeminiWake includes adapted ColorGoogle protocol code and uses the upstream offline Zipformer keyword model.

See the [GeminiWake license](https://github.com/wskakuj/GeminiWake/blob/geminiwake-v0.4.4/gemini-wake/LICENSE) and [third-party notices](https://github.com/wskakuj/GeminiWake/blob/geminiwake-v0.4.4/gemini-wake/NOTICE.md). Review bundled model redistribution terms before distributing modified builds.

This is an unofficial personal project, not affiliated with Google, OnePlus or OPPO.
