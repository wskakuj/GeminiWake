# GeminiWake

Separate GPL-3.0-only application. CtsProtocol.java adapted from ColorGoogle v16.3.0, with package/log tag changes. Original copyright headers and upstream notice retained. AndroidHiddenApiBypass 6.1 (LSPosed), Apache-2.0; source: https://github.com/LSPosed/AndroidHiddenApiBypass .

# MindTrigger Assist — upstream and modification notice

MindTrigger Assist is distributed under GNU GPL-3.0-only.

MindTrigger Assist modifications:
Copyright (C) 2026 EvokerUniverse

## CTS upstream

The Circle to Search invocation path was implemented with reference to:

- Project: MiCTS
- Repository: https://github.com/parallelcc/MiCTS
- Upstream maintainer: parallelcc
- Upstream license: GNU GPL version 3

MindTrigger Assist does not claim endorsement by MiCTS or its contributors.

## MindTrigger Assist-specific work

Project-specific work includes ColorOS long-press signal detection, the isolated
`:watcher` foreground-service lifecycle, trigger classification/debounce,
privileged logcat session recovery, the transparent Log Session Bridge, Google
readiness handling, Shizuku/PC setup, ColorOS setup guidance, localization, and
the Material 3 application interface.

Modified for MindTrigger Assist by @EvokerUniverse.

AI coding assistance: Chat GPT.

Bundled activation audio provenance: generated with Claude Code at the project
author's direction; see `AUDIO_PROVENANCE.md`.

Third-party dependencies retain their own licenses and copyright notices. See
`THIRD_PARTY_NOTICES.md` and `LICENSE_AUDIT.md`.

## ColorGoogle modifications

Copyright (C) 2026 joeyandu and ColorGoogle contributors.
Based on MindTrigger Assist v16.2.0 by EvokerUniverse, retaining its GPL-3.0-only
license and MiCTS-derived invocation path. See CHANGELOG.md and docs/ARCHITECTURE.md
for modifications. ColorGoogle is not an official OPPO or Google product.
Brand names and artwork do not imply endorsement or grant trademark rights.


## Wake-word engine

- Uses the pinned sherpa-onnx v1.13.4 Android JNI/API binaries already present in the parent GPTWake fork; Apache-2.0, see third_party/sherpa-onnx/v1.13.4/LICENSE and VERSION.
- Model: sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20, quantized graphs and tokens from the parent fork. Origin: https://www.modelscope.cn/models/pkufool/icefall-kws-zipformer-zh-en-3M-2025-12-20 (declared Apache-2.0); upstream release: https://github.com/k2-fsa/sherpa-onnx/releases/tag/kws-models. The upstream GPTWake README cautions that exact redistribution terms for bundled weights should be confirmed; this build is a personal feasibility test, not a public release. No Japanese model or pronunciation dictionary is packaged.
- Original GPTWake source (https://github.com/suddenBook/GPTWake) Apache-2.0, used as reference for sherpa-onnx Java API and audio capture settings.
- ONNX Runtime native library distributed as part of sherpa-onnx Android binaries, MIT: https://github.com/microsoft/onnxruntime/blob/main/LICENSE.

## Local ADB integration (opt-in)
- LibADB Android 3.1.1 (https://github.com/MuntashirAkon/libadb-android), GPL-3.0-or-later or Apache-2.0; used under GPL-compatible terms.
- Bouncy Castle (https://www.bouncycastle.org/), MIT-like license; Conscrypt (https://github.com/google/conscrypt), Apache-2.0. Dependencies retain their own notices.
