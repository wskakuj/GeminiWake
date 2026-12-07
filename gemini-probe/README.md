# GeminiWake Probe 0.0.1

This standalone project is separate from the Apache-2.0 GPTWake source in the parent directory and does not modify or install over ColorGoogle. It uses GPL-3.0-only code from ColorGoogle v16.3.0 to test the assistant-session invocation. It does not record audio, request permissions, set assistant roles, or persist a service. Android 16/17 hidden API compatibility is unverified. A positive return is not proof of visible assistant UI.

Build using repository's Gradle wrapper, JDK 21, Android SDK 36:

```sh
./gradlew -p gemini-probe --no-daemon assembleDebug
````

Debug APK: gemini-probe/build/outputs/apk/debug/gemini-probe-debug.apk (actual filename may be gemini-probe-debug.apk or project name based; see directory). Debug signing only; remove older test APK if signature differs after rebuilding. No release signing material.

Test with Google still set as default assistant. First press Otworz Gemini teraz; then use Test za 8 sekund and return Home; then repeat with screen off. Do not expect any bypass of secure lockscreen. Check actual UI and logcat tag GeminiWakeProbe. No wake-word detection in this feasibility build. If the OS kills the activity before the timer completes, that test is inconclusive, not a failed Binder call. Stop or close the test app to cancel pending work.
