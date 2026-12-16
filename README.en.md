# Mobile IR

[简体中文](README.md) | **English**

**Mobile IR · An enhanced Android client designed specifically for GUIDE CB360**

Mobile IR connects to the **GUIDE CB360 USB-C thermal camera** for thermal inspection, temperature-difference observation, surface-temperature estimates, and optional phone-camera overlays. It is a community adaptation inspired by the interaction patterns of other GUIDE product lines, including MobIR Air. “Enhanced” describes this project's features; it does not mean an official GUIDE edition. The app does not modify device firmware.

**Built specifically for CB360:** the implementation targets its verified USB protocol and calibration layout. It is not a universal thermal-camera client and does not require MobIR Air or the original CB360 app.

App: **Mobile IR**, version **0.4.1 / versionCode 41**, package `com.zane.cb360`. [Repository](https://github.com/CroissanTTs/MobileIR) · [Releases](https://github.com/CroissanTTs/MobileIR/releases) · [Issues](https://github.com/CroissanTTs/MobileIR/issues). Repository metadata is in [repository.json](config/repository.json).

**Current stable release: [v0.4.1](https://github.com/CroissanTTs/MobileIR/releases/tag/v0.4.1)** · [Download MobileIR-0.4.1.apk](https://github.com/CroissanTTs/MobileIR/releases/download/v0.4.1/MobileIR-0.4.1.apk) · [Checksums](https://github.com/CroissanTTs/MobileIR/releases/download/v0.4.1/SHA256SUMS)

## Background and current stage

The project began with a CB360 originally intended for face/body-temperature screening. The maintainer found that the original app's temperature behavior and usability did not adequately support object inspection. Mobile IR adapts this hardware for inspecting objects and finding thermal differences, with a phone interface influenced by features available in other product lines.

The maintainer has confirmed stable behavior in their use and designated **0.4.1 as a stable release**. No reliable reference thermometer has yet been used to establish absolute temperature accuracy or a verified error specification. Functional stability does not establish temperature accuracy. Use the thermal image to find relative differences, then examine surface estimates under stable conditions.

Project-authored code, documentation, and configuration, including the independent imaging and temperature cores, use the [MIT license](LICENSE). The current app runs **only the project's independent core**. Its build contains no original NativeCore, FFmpeg, x264, or vendor color tables and requires no vendor APK. Build and test tools retain their own licenses: see [NOTICE](NOTICE), [third-party materials](docs/THIRD_PARTY.md), and [provenance](docs/PROVENANCE.md).

The old vendor-based implementation is kept only in the maintainer's private local backup. It is excluded from the public source and current build. There is no algorithm selector or dual-comparison view in the app.

## Screenshots

These are real CB360 captures supplied by the maintainer, taken on 2026-10-03. They show thermal-only and RGB-blended views. Readings are surface estimates from that session, not accuracy evidence. Some wording and borders have changed in later versions.

<table>
  <tr><th>Thermal view, spot and H / L</th><th>Phone RGB blended with thermal</th></tr>
  <tr>
    <td><img src="docs/screenshots/thermal-inspection.jpg" alt="Mobile IR CB360 thermal view with spot and high/low markers" width="320" /></td>
    <td><img src="docs/screenshots/rgb-overlay.jpg" alt="Mobile IR phone-camera blend with CB360 temperature readings" width="320" /></td>
  </tr>
</table>

Image provenance is recorded in [docs/screenshots](docs/screenshots/README.md).

## Features

- Live thermal imaging with automatic contrast for temperature differences, detail enhancement, and temporal stabilization; one rainbow presentation.
- Movable spot measurement, four surrounding samples, nine-point region sampling, and averages of valid pixels inside a manually positioned face rectangle.
- High/low markers and optional on-image H/L temperature labels.
- Unified **Objects / Myself / Someone else** scenes, matching thermal-camera mounting direction and the phone's front/back lens selection.
- Four screen orientations, separate portrait/landscape layouts, and an orientation lock.
- RGB transparency blending and edge overlays; joystick translation, independent scaling, point matching, and advanced rotation/mirroring.
- Freeze/resume, photo saving, manual shutter correction, and High/Default/Low automatic correction frequency.
- Connection status, local logs, and user-initiated diagnostic export.
- Chinese/English UI with a saved language choice; About includes the current version, release summary, and repository link.

The interface keeps the image central: portrait places the main reading beside A/H/L; landscape uses side rails. Measurement, freeze, and image controls occupy the main tool strip, with floating photo/correction icons. Rounded image corners and short corner accents frame the view; status notices do not resize it.

RGB provides visible outlines only. Temperatures and measurement coordinates always come from CB360. Display interpolation and enhancement do not increase sensor resolution or physical field of view.

## Hardware and platform

| Item | Current support |
| --- | --- |
| Thermal camera | GUIDE CB360; verified USB VID `0x0525`, PID `0xa4a0` |
| Raw thermal grid | 120 × 90 |
| Android | Android 5.0 / API 21 or newer, with USB Host / OTG |
| Algorithm runtime | Java; no bundled native libraries |
| SDK | compileSdk 36 / targetSdk 35 |
| Optional phone camera | Front/back Camera2 YUV capture |
| Permissions | System USB authorization; CAMERA requested when RGB is enabled |

USB power, connector direction, and Camera2 capabilities differ by phone. Compatibility with every Android phone or other GUIDE models is not claimed. Actual devices and OS versions still need testing.

## Quick start

### Install and choose a language

1. Download `MobileIR-0.4.1.apk` from the [v0.4.1 release page](https://github.com/CroissanTTs/MobileIR/releases/tag/v0.4.1), rather than a source ZIP.
2. Open the APK on Android, allow installation from your browser or file manager when prompted, and install it.
3. Connect CB360, choose Mobile IR, and grant USB access. RGB is optional; camera permission is needed only when enabling the phone camera.

This stable release retains the maintainer-tested **Debug build and its existing signing certificate**. The filename omits `debug`; the APK has not been rebuilt or re-signed. “Stable” describes the project's release status, not the Gradle `release` build type. The APK retains its debuggable flag and is distributed as a GitHub download. See [releasing](docs/RELEASING.md) for signing, updates, and future non-Debug builds.

An older project build signed with the same certificate can be updated in place while preserving settings. Self-built APKs or other apps with the same package name may use a different certificate. Android rejects an in-place update when signatures differ; uninstalling clears private app settings, so preserve anything needed first. Compare the APK's SHA-256 with the release's `SHA256SUMS`.

The app defaults to Chinese. Tap the top settings icon, open **语言 / Language**, and select **中文** or **English**. Your choice survives restart. Changing the language rebuilds the interface; acquisition resumes according to the device connection, and measurement/alignment settings are retained. The repository's default README is [Chinese](README.md).

### Run public core checks

Requirements: **JDK 17** and **Python 3.9+**. No Android SDK, vendor APK, signing key, or hardware is required. From the repository root:

```bash
python3 -m unittest discover -s scripts/tests -v
python3 scripts/export_source.py --check
bash android/gradlew --no-daemon -p android/core test
```

The first Gradle invocation downloads pinned Gradle and JUnit dependencies from the official distribution service and Maven Central. On Windows use `android\gradlew.bat --no-daemon -p android/core test`; Python must be available on PATH.

Public CI runs these same checks against production classes for USB framing, coordinates, RGB fusion, gestures, and resource-independent algorithms. These checks do not establish complete Android UI or hardware measurement validity.

### Build the Android app

Requirements: JDK 17 and Android SDK Platform 36. No vendor APK, NDK, or recorded device calibration is required.

1. Open `android/` in Android Studio and select Gradle JDK 17.
2. Copy `config/local.properties.example` to `android/local.properties` and set the SDK path, or set `ANDROID_HOME`.
3. Run:

```bash
bash scripts/build.sh
```

The script runs Android unit tests, assembles Debug, runs lint, and audits the APK. Outputs: `android/app/build/outputs/apk/debug/app-debug.apk` and `artifacts/cb360-verification-0.4.1.apk`. Your local Debug certificate may differ from the distributed APK's; source builds are not guaranteed to be byte-identical. The existing distributed APK and certificate are retained, while future non-Debug builds require a separate release signing configuration. Calibration is read from the attached device over USB, not bundled with the app.

See [building](docs/BUILDING.md) for environments, Windows commands, test scope, and troubleshooting, and [releasing](docs/RELEASING.md) for signing and distribution.

## Using the app

### Connection and scenes

Connect CB360, choose **Mobile IR** in Android's USB app chooser, and allow device access. If the chooser does not appear, open the app directly and check OTG and connection status.

Both tabs under **Image** provide the same scene control:

| Scene | Thermal-camera mounting | Phone lens preset | Distance compensation |
| --- | --- | --- | --- |
| Objects | Same direction as the phone's back camera | Back | Retain object setting; initially 1 m |
| Myself | Facing the user, same direction as the front camera | Front | Default to 0.5 m on entry |
| Someone else | Facing away from the user, toward the person | Back | Default to 0.5 m on entry |

Scenes are a user declaration of mounting direction; the app cannot automatically detect which way the external camera faces. With RGB off, switching scenes selects a phone lens without starting it. Measuring someone else needs no extra mirroring. Both phone lenses use natural image coordinates by default; advanced mirroring is for special alignment needs.

0.5 m / 1 m are temperature-algorithm compensation inputs, **not automatic range measurements**. Advanced settings allow changing them. Restart retains an explicitly saved value for the same scene; switching into a human scene reapplies the 0.5 m default.

### Tools and A / H / L

| Tool | Main reading and scope |
| --- | --- |
| Spot | Starts at the center; tap the image to move the point |
| Surrounding | Average of four samples 8 sensor pixels above/below/left/right of the anchor; excludes the center |
| Region | Drag a rectangle; mean of a 3 × 3 sampling grid, not every pixel in the rectangle |
| Face rectangle | Default in human scenes; mean of eligible pixels throughout the manually selected rectangle |

**A** is the eligible-pixel mean inside the face rectangle for the face tool, and the surrounding four-point mean for other tools. The region tool's nine-point mean is its main reading; A remains the surrounding summary. **H / L** read the highest/lowest signal locations in the current scope. Spot/surrounding search the full frame; region/face tools restrict extrema to the selection. Isolated noise can affect extrema. Image settings can hide on-image H/L numbers while retaining their position markers.

An idle face rectangle shows only corner points. Drag inside to move, drag corners to resize, or drag outside to redraw. During interaction a full border and faint oval guide appear, then hide on release. Selection changes are retained immediately; ordinary and face rectangles save separately. **This is manual framing, not automatic face recognition.** Keep similar-temperature backgrounds out of the selection.

### Reading rules

- Each value is independent: below 28°C displays `<28°C`, above 40°C displays `>40°C`, and unavailable values display `—`.
- Ordinary surrounding A and region averages use valid samples in `[28,40]°C`; human-scene surrounding A uses `(30,40]°C`.
- The face main reading and A average valid pixels in `(30,40]°C` throughout the rectangle. H/L still search the whole rectangle. No eligible pixels means no invented average; an entire-selection limit is shown only when all pixels are explicitly outside that limit.
- Face statistics convert at most 2,048 distinct signal values. If this budget is exceeded, reduce the rectangle; the app does not present a partial result as a complete average.
- Correction, an expired reference, abnormal signal, or observation state can temporarily withhold numbers. Valid new measurement evidence is needed to restore them.

28–40°C is the **current interface's reading boundary**, not a verified hardware accuracy range. Colors automatically emphasize relative thermal differences and should not be treated as a fixed Celsius scale. Human readings estimate skin-surface temperature; they do not convert to core body temperature or diagnose fever. Stable readings do not prove accuracy.

### RGB and dual-camera alignment

Under **Image → Camera**, use the same control to enable/disable RGB, then choose transparency blending or edges. Grant camera permission to use the phone lens selected by the scene. If the required lens is missing, the app reports it rather than silently choosing another.

Open dual-camera alignment. The joystick moves the image and a separate slider adjusts scale. You can also select thermal T1 and RGB R1 positions and align those points. Changes apply immediately and are retained on return; no Save step is needed. Front/back lenses keep separate alignment parameters. Recheck alignment when target distance changes.

Versions before 0.3.11 used mirrored front-camera coordinates. The new natural-coordinate alignment storage means the front camera needs realignment on its first use after upgrading from an older version. The two cameras are not hardware synchronized. If RGB is stale or cannot be paired, the app returns to thermal-only; it never derives temperature from RGB.

### Freeze, photos, and correction

The central tool-strip control freezes/resumes the view. The lower-left floating icon saves a photo; the lower-right icon requests shutter correction. Android 10+ saves photos under `Pictures/CB360`; older Android versions open a file picker. Photos include temperature summaries from the same frame. Review faces and environment details before sharing.

The floating correction control first checks whether a quick shutter-reference refresh is possible and performs full correction when necessary. **Settings → Full correction (about 3 s)** explicitly requests the full cycle. Keep the target and camera steady; readings return after a valid reference is restored.

Automatic correction offers **High / Default / Low** frequency. All levels retain required reference-validity checks. Changing frequency does not change a single shutter operation's duration or improve temperature accuracy. The shutter click indicates reference correction; it does not prove automatic ranging or focus adjustment. The app has no target-distance sensor.

## Project layout

```text
android/
  app/src/main/java/     Android UI, USB sessions, measurements and algorithms
  app/src/main/res/      Project-authored icons and UI resources
  app/src/test/java/     Algorithm tests; hardware captures stay private
  core/                  JVM checks without Android SDK or vendor resources
  gradle/wrapper/         Pinned Gradle Wrapper
scripts/                 Build, APK audit and public-source export
config/                  SDK/signing examples and public-source allowlist
docs/                    Building, releasing, privacy and provenance
docs/screenshots/         Approved real-device examples
.github/                 CI, issue and pull-request templates
licenses/                Third-party license texts
backup/                  Local legacy backup, excluded from public source/build
```

Vendor APKs, native libraries/LUTs, test captures, analysis materials, and generated `artifacts/` are excluded by `.gitignore`. The exporter additionally uses a positive allowlist, verifies the Wrapper JAR, and rejects symlinks and private keys. Approved screenshots are included only by explicit path and SHA-256. The original `ScreenShots/` folder is not automatically published.

## Validation and limitations

Automated checks cover independent imaging, per-signal temperature conversion, continuous USB framing, measurement areas, coordinates, RGB fusion, and display states. Public CI uses production source without vendor libraries. Android tests that depend on private hardware captures are explicitly excluded when those captures are absent; see [building](docs/BUILDING.md).

The independent core currently supports the verified CB360 layout with six FPA groups, two distance curves, and 600 samples per curve. Unknown layouts, abnormal signals, and unsupported compensation branches limit temperature readings explicitly; there is no vendor fallback. A 0–60°C curve axis in the code is not a confirmed physical accuracy range.

Absolute accuracy has not been established with reference instruments. Static drift, distant detail, phone-camera support, USB continuity, and camera alignment still need device testing. The camera is powered through USB; monitor power and device temperature during extended use.

## Privacy and feedback

The app declares no INTERNET permission and has no account, telemetry, or automatic upload. Repository links open in an external browser. RGB runs in the foreground. Photos and user-exported diagnostics remain local. Diagnostics may include phone details, temperatures, thermal frames, and calibration; sanitize them before public sharing. See [privacy](docs/PRIVACY.md).

Use the repository's [issue templates](https://github.com/CroissanTTs/MobileIR/issues/new/choose). Include app/phone/Android versions, mounting direction, scene, and reproduction steps. For accuracy reports, supply a reliable measurement of the same surface and the measurement conditions. Color and core-body-temperature readings alone are not sufficient references. Do not upload vendor APKs, complete diagnostic ZIPs, unauthorized face photos, or keys.

## Contributing and licensing

See [CONTRIBUTING](CONTRIBUTING.md), [SECURITY](SECURITY.md), and [CHANGELOG](CHANGELOG.md).

See [the algorithm guide](docs/ALGORITHM.md) for the independent core's data flow and supported inputs, and [the distribution audit](docs/DISTRIBUTION_AUDIT.md) for the boundary between public materials and private legacy backups.

Project-authored code, documentation, and configuration are under [MIT](LICENSE), permitting use, modification, and distribution with the copyright and license notice retained. Gradle Wrapper and build/test dependencies retain their own licenses; see [NOTICE](NOTICE) and [third-party materials](docs/THIRD_PARTY.md). MIT does not grant rights to vendor materials, GUIDE trademarks, device firmware, or diagnostics. Mobile IR is a community adaptation, not an official GUIDE product.
