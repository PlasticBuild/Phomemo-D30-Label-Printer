# Label

A small Android app for the **Phomemo D30**. Open it, type a label, and print over Bluetooth. The editor works offline and remembers the printer and formatting. No accounts, ads, or subscriptions.

**[Download Label.apk](https://github.com/PlasticBuild/Phomemo-D30-Label-Printer/releases/latest/download/Label.apk)** · [Release notes](https://github.com/PlasticBuild/Phomemo-D30-Label-Printer/releases) · [Report a problem](https://github.com/PlasticBuild/Phomemo-D30-Label-Printer/issues)

**Printing duplicates** · Tap **Copies** beside **Print**, choose 1–99 and tap **Set**. Check the count on the Print button before printing. For a new design, try one physical label first.

Android 12 or later · Independent project · Hardware testing in progress

<p>
  <img src="docs/editor.png" width="30%" alt="AMOLED black editor with orange accents">
  <img src="docs/style.png" width="30%" alt="Text style panel in the light theme">
  <img src="docs/align.png" width="30%" alt="Dark alignment panel with movement and word wrapping">
</p>

## Print your first label

1. Install the APK from Releases. Turn on the D30 and disconnect any other app using it.
2. Open Label and allow Nearby Devices. Keep only your own D30 switched on during the first connection. Label remembers its Bluetooth address.
3. Tap the paper dimensions to choose the label length and printable height. The default is **40 × 12 mm** (1.57 × 0.47 in).
4. Type a message and check the paper preview. Tap **Print label** once connected. Start with one copy to check alignment.

If the printer changes, tap the connection status and choose **Forget D30**. A sent message confirms the Bluetooth transfer. The printer does not confirm the physical result to the app.

## Editor

- **Text** opens Style, Font, Align and Data. Use auto-fit or set a maximum size. Change weight, slant, underline, strikethrough, pitch, line gap, arch, alignment and word wrap. Drag the preview to position text. The corner grip in Align adjusts text size.
- **Font** includes eight system choices and one imported TTF or OTF slot. Importing another font replaces that slot for all labels that use it.
- **Border** adds a frame, line or shape. **Icon** inserts a symbol and **Time** inserts a date or time.
- **Picture** converts a selected image to black and white. Adjust the threshold and scale, or add a caption.
- **Data** supports QR, Code 128, EAN-13 and QR with a caption. For the last option enter the code on the first line and the caption below it.
- Swipe the tools left to find simple tables, CSV/XLSX cell insertion, barcode scanning from a picture, dictation and PNG export. Separate table cells with a vertical bar and rows with a newline.
- **Save** and **Open** manage local designs, including formatting and pictures. Export a PNG to keep a print-sized copy outside the app. Removing the app deletes private designs.
- **Settings → Appearance** follows the system by default. Choose Dark, Light or AMOLED black. Settings → Accent color offers nine presets and custom hex colors. The paper preview always shows the actual print colors.

The editor uses one layout per label. There are no cloud design services, OCR or arbitrary stacks of movable objects. A spreadsheet import selects one cell at a time. Check the preview after moving content, as the print area clips at its edges.

## Privacy and updates

Editing, file processing and printing run on the device. Label uses Android's file picker. Dictation hands off to the selected speech service, which may use a network even when offline recognition is requested.

By default, opening the app checks this repository's latest stable release at most once a day. GitHub receives the web request, including your IP address. Label sends no label content or printer identifiers. Switch off **Daily GitHub checks** in Settings or choose **Check for updates** manually.

An update downloads only after you choose **Update**. The app checks the package ID, higher version code, release version, signing certificate, size and GitHub digest when provided. Android may ask to allow installation from Label and always handles the installation confirmation. Save your work first. The initial 0.1 beta needs one manual upgrade to get the updater.

## Build and test

Open the root project in Android Studio or use Gradle 8.7 with JDK 17 and the Android 34 SDK.

```sh
gradle assembleDebug
gradle testDebugUnitTest
```

The debug build uses a different certificate from official releases. A debug installation cannot accept an official in-place update. No signing secrets are included.

Tests cover 440 size and mode combinations, word wrapping, barcode round trips, and invalid inputs. They run under Robolectric with Android 14 native graphics. Physical D30 printing and the Android installer still need device validation.

Maintainers should increase the version code, match the version name to a stable tag such as `v0.2.0`, and attach the signed file as `Label.apk`. Keep the release key private. The official signing certificate SHA-256 fingerprint is `036a43342a5cdf556ec89d98a8bff05356753135767b76c49bfd45b948d18e69`.

## Acknowledgments

[ZXing](https://github.com/zxing/zxing) supplies barcode encoding and decoding under the [Apache License 2.0](src/assets/ZXing-License.txt). The [D30 Web Bluetooth project](https://github.com/odensc/phomemo-d30-web-bluetooth) documents the printer protocol. Label is independent of Phomemo.

## License

The [PlasticBuild Source-Available License 1.0](LICENSE) permits free personal and internal business use. You may share original or modified versions for free with corresponding source, attribution and the same license. Selling either version, including in a paid bundle, requires separate written permission. Third-party materials retain their own terms.
