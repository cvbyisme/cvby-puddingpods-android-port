# cvby PuddingPods Android Port

Android/LSPosed integration for MOONDROP PUDDING (MD-TWS-056), using Qualcomm GAIA v4.

## 0.2.0-test live battery test

This build adds a Material 3 UI, paired Pudding selection, Classic Bluetooth RFCOMM/SPP connection, periodic GAIA battery queries, three battery indicators, and copy/share/clear diagnostic logs. The current build displays battery in this app only; it does not write Android Bluetooth metadata and does not implement ANC. Logs include the Bluetooth address and raw GAIA payloads; inspect before sharing.

On Android 12+, grant Nearby devices / Bluetooth Connect permission. Pair MOONDROP Pudding in system Bluetooth settings, tap Refresh, then Connect. Use only while the app is open. If SPP connection fails while audio is connected, disconnect audio in system Bluetooth settings and retry.

## References
- [PuddingPods project/adaptation notes](https://github.com/cvbyisme/PuddingPods)
- [3.47 GAIA framing fix](https://github.com/cvbyisme/puddingpods-battery-fix)
- [LibrePods](https://github.com/kavishdevar/aln) (architecture only; different headset protocol)
- [AOSP advanced Bluetooth header](https://github.com/LineageOS/android_packages_apps_Settings/blob/lineage-23.0/src/com/android/settings/bluetooth/AdvancedBluetoothDetailsHeaderController.java)

GAIA framing uses total frame length `8 + payloadLength`; battery IDs 1/2/3 are left/right/case. Includes offline tests for split frames, concatenated frames, and invalid levels.

## Build
GitHub Actions runs JVM tests and builds `app-debug.apk`; see Actions artifacts.

## License
GPL-3.0-or-later. This is a development test build, not a finished system integration.
