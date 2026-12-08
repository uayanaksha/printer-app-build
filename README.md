# NEW MITRA ELECTRIC – Android Billing App

This Android Studio project contains a native billing app for New Mitra Electric, Habra.

## Included
- GST and non-GST bill modes
- Multiple line items, quantities and rates
- Automatic subtotal, discount, GST and grand total
- Invoice numbering and date
- Local saved-bill history
- Bluetooth classic ESC/POS thermal printing to an already-paired printer

## Build the APK
1. Install Android Studio (Hedgehog or newer) with Android SDK Platform 35.
2. Open this folder (`NewMitraElectric`) in Android Studio.
3. Allow Gradle sync and install any prompted SDK/build components.
4. Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. Android Studio creates the APK under `app/build/outputs/apk/debug/app-debug.apk`.

## Build and test with Docker
The repository includes a `Dockerfile` that builds the debug APK and a Compose
setup that launches it in a headless Android emulator.

Requirements: Docker with Compose v2, on a Linux host with hardware
virtualization enabled (`/dev/kvm`). The emulator image is
`budtmo/docker-android:emulator_11.0` (Android 11 / API 30).

Build the APK only (written to `dist/app-debug.apk`):
```sh
make docker-apk
# equivalent: docker build --target apk --output type=local,dest=dist .
```

Build the APK, boot the emulator, install and launch the app, and run the smoke
test:
```sh
make docker-test
```

The smoke test verifies that `MainActivity` is the focused window and writes
`artifacts/screenshot.png` and `artifacts/logcat.txt`. The emulator's web UI is
available at <http://localhost:6080>. Stop it afterwards with:
```sh
make docker-stop
```

Ports and the emulator image can be overridden with `EMULATOR_ADB_PORT`,
`EMULATOR_VNC_PORT` and `ANDROID_EMULATOR_IMAGE`. Bluetooth printing cannot be
exercised on an emulator; test that on a physical phone.

## Release a new version
Publishing is driven by version tags. Tag a commit that is already on `main`
and push the tag:
```sh
git tag v1.2.0
git push origin v1.2.0
```

The GitHub Actions workflow then:
1. Verifies the tagged commit is on the default branch (`main`).
2. Builds the debug APK with `versionName` taken from the tag (`1.2.0`) and a
   monotonically increasing `versionCode` from the workflow run number.
3. Uploads the APK as a workflow artifact and attaches it to a GitHub Release
   for the existing tag.

Tags with a hyphen, such as `v1.2.0-beta.1`, are published as pre-releases.
Pushing an ordinary branch or an untagged commit no longer publishes a release.
An existing tag can be rebuilt manually from **Actions > Build and Release
Android APK > Run workflow** by entering the tag name.

## First use
- Pair the thermal printer from Android Settings > Bluetooth before printing.
- Grant the Bluetooth permission when prompted.
- The printer must support Bluetooth Classic Serial Port Profile (SPP) and ESC/POS.
- Many 58mm/80mm ESC/POS printers work; printer models using BLE-only or proprietary protocols may need a different driver.

## Notes
- Bills are stored locally on this phone. Uninstalling the app or clearing app data removes them.
- GST rate defaults to 18% and can be edited per bill. Confirm the correct GST rate and tax treatment for each product with your accountant.
- The app does not yet include GSTIN, HSN/SAC, split CGST/SGST/IGST fields, backup/sync, inventory, or PDF/A4 printing.
