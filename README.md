# cvby PuddingPods Android Port

An Android/LSPosed integration project for MOONDROP PUDDING (MD-TWS-056), using its Qualcomm GAIA v4 protocol.

## Status

Initial development scaffold only. CI builds a debug APK and runs offline protocol tests. It does **not** yet connect to the headset, publish Bluetooth metadata, or provide ANC controls. Do not install it expecting those features.

## Roadmap

1. Verify GAIA v4 stream framing and three-component battery response parsing.
2. Implement and validate RFCOMM/SPP communication with the paired headset.
3. Publish cached left/right/case battery metadata to Android Bluetooth details.
4. Add ANC set/query controls with GAIA state readback.
5. Validate Android 17 SettingsGoogle behavior and scope hooks narrowly to PUDDING.

## References

- [PuddingPods project and adaptation notes](https://github.com/cvbyisme/PuddingPods)
- [PuddingPods 3.47 GAIA framing/battery fix](https://github.com/cvbyisme/puddingpods-battery-fix)
- [LibrePods](https://github.com/kavishdevar/aln), architecture reference only (different headset protocol)
- [AOSP advanced Bluetooth header](https://github.com/LineageOS/android_packages_apps_Settings/blob/lineage-23.0/src/com/android/settings/bluetooth/AdvancedBluetoothDetailsHeaderController.java)

The framing tests follow the public battery-fix notes: GAIA v4 total frame length is `8 + payloadLength`; PUDDING battery IDs 1/2/3 denote left/right/case. This is an independent integration project; the old APK is not bundled.

## Build

GitHub Actions builds `app-debug.apk` and runs JVM tests. Download the artifact from the Actions run.

## License

GPL-3.0-or-later. See `LICENSE` and preserve upstream attributions for any reused code.
