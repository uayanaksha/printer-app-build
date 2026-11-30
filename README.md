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

## First use
- Pair the thermal printer from Android Settings > Bluetooth before printing.
- Grant the Bluetooth permission when prompted.
- The printer must support Bluetooth Classic Serial Port Profile (SPP) and ESC/POS.
- Many 58mm/80mm ESC/POS printers work; printer models using BLE-only or proprietary protocols may need a different driver.

## Notes
- Bills are stored locally on this phone. Uninstalling the app or clearing app data removes them.
- GST rate defaults to 18% and can be edited per bill. Confirm the correct GST rate and tax treatment for each product with your accountant.
- The app does not yet include GSTIN, HSN/SAC, split CGST/SGST/IGST fields, backup/sync, inventory, or PDF/A4 printing.
