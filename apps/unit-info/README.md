# NightDrive Unit Info

A small app that shows the screen and hardware details of an Android head unit, so NightDrive can be made to fit screens we do not own.

- **It cannot send anything.** It asks for no permissions, so Android gives it no internet access. The build fails if a permission is ever added.
- **What you see is all there is.** The list on the screen, the saved file and the QR code hold the same text.
- **You send it yourself**, after reading it: scan the QR code with your phone (it opens a new email with the text in it, which you send or not), or save the file to a USB stick.
- **It asks one question.** The unit's second processor (the MCU) has its own version. The app asks the factory controller app for it, as the factory Settings app does each time the unit
  starts, and then disconnects. The controller sends every listener all of its messages; this app keeps the two that hold the version and drops the rest unread (`McuVersion.kt`).
- It changes nothing on the unit. Uninstall it when you are done (take the USB stick out first: Android deletes the app's folder on it, with your file).

It collects: screen pixels, density, modes, system bars and cutout; Android version, firmware name, model and board names, memory, storage, update slots,
kernel version; MCU version; main chip, module firmware, touch chip, number of cameras, video decoders; the factory settings that describe the hardware (sound chip type,
unit type, Bluetooth type, camera types, microphone, 360 camera); names and version of the factory's config templates (the same on every unit with that firmware; your unit's own config is not read); version numbers of thirteen factory apps (named in `AndroidManifest.xml`); names of internal i2c ports if Android shows them; and your answers to three
optional questions (unit, screen size and car).

It never reads: location, contacts, calls, messages, paired phones, Wi-Fi, accounts, serial numbers, hardware addresses, the apps you installed, your files, or anything
from your car. All of the reading is in two files: `Collector.kt` and `McuVersion.kt`.

## Install

Get the APK from this repository's Releases page, copy it to a USB stick, and open it in the unit's file manager. It needs Android 9 or later.

Releases are signed with a certificate whose SHA-256 is
`db4b4e78c84149ca715ddf71e2f491434c7df7ea2f140fbd05d3cb2f61523131` (check it with `apksigner verify --print-certs`).

## Build

`gradle test assembleRelease -PresultsEmail=you@example.com` with JDK 17 or later and the Android SDK (API 34). The address is where the QR code's email goes; a release build
without one fails. The result is unsigned.

## Licence

Apache 2.0, see `LICENSE`. The app uses the [ZXing](https://github.com/zxing/zxing) core library (Apache 2.0) to draw the QR code.

An unofficial community project, not affiliated with RSNAV or Audi AG.
