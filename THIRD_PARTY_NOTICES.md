# Third-party notices

## HyperOS 双开角标隐藏（研究参考）

- Project: https://github.com/China-BlueFat/hyperos-dual-badge-hider
- Used as: research reference for the HyperOS 4 launcher badge mechanism (Flutter/Rust reads
  `ic_corp_icon_xspace*.png` through native `AAssetManager`) and the LSPosed `native_init` approach.
- No source files or binaries from that project are bundled here. `app/src/main/cpp/badge_native.c`
  and the compiled `libbadgenative.so` are independently written for this project; the hook is
  limited to xspace assets and controlled by the in-app global switch.

## Miuix

- Project: https://github.com/compose-miuix-ui/miuix
- Used as: `top.yukonga.miuix.kmp:miuix-ui-android:0.9.4`
- License: Apache License 2.0
- The UI screens in `app/src/main/java/com/miro/iconname/MainActivity.kt` are built from Miuix components and theme tokens.

## Facet

- Project: https://github.com/giuiu9527/Facet
- Copyright (c) 2026 giuiu9527
- License: MIT (full text below; also in the upstream repository `LICENSE`)
- Used as reference / adapted code for the HyperOS 4 label hooks, theme icon pack writer,
  `IconCustomizer` styling and config keys. Files adapted in this project:
  `ThemeIcons.java`, `ModernHook.java` (LauncherApps / IPackageManagerBase / SystemUI hooks),
  `Const.java`.

```
MIT License

Copyright (c) 2026 giuiu9527

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## libxposed API

- Project: https://github.com/libxposed/api
- License: Apache License 2.0
- `xposed-stub/` contains compile-time interface declarations derived from the API 102 surface
  (also adapted from the local HBF Compose project). They are `compileOnly` and not packaged.

## AndroidX / Kotlin / Compose

Used as normal Maven dependencies under their respective Apache-2.0 / Kotlin licenses.
