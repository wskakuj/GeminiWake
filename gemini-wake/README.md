# GeminiWake 0.1.1 (personal test build)

Independent Android APK; does not replace ColorGoogle, Gemini, GPTWake, or the successful GeminiWake Probe. Uses the same system voice session request as Probe and the pinned offline Zipformer KWS model already present in the parent repository. No internet permission, no audio stored or uploaded, no boot receiver, no overlay permission, no root or assistant-role changes. Gemini itself may use the internet once launched.

## Build

`./gradlew -p gemini-wake --no-daemon assembleDebug` (JDK 21, Android SDK 36). ARM64 only, signed with a CI debug key. A subsequent build may require uninstalling the previous debug APK if the signature differs.

## Test

Select phrase; grant microphone and notification permissions, then press Start again. Wait for KWS_READY. Use test-only mode first, say the selected phrase ten times with at least three seconds between attempts, and compare the session hit counter. Test mode continues until Stop. Normal mode remains one-shot. Untick test-only and repeat from app, home screen, and screen off. Wait for the assistant to show and check whether it actually listens. Restart listening manually after every hit; service also stops on explicit Stop, detected call, microphone silencing or a 30 minute safety timeout. Start at threshold 0.20 and keyword score 2.5. Lower threshold or higher score may improve detection at the expense of false positives. Compare at least ten attempts at each setting; also test ordinary speech for false detections. Google has three pronunciation variants; decoding beam is widened to eight paths, which may increase CPU use. No improvement is claimed until tested on the device. Logcat tag GeminiWake. No claim of reliable locked-screen launch until device-tested.

Do not distribute publicly until model/dependency notices and redistribution terms are fully reviewed. Separate GPL-3.0-only subproject; parent GPTWake remains under its original Apache-2.0 license.
