# Naseem Browser

A minimal Android WebView app focused on the UPSC online application portal.

Its upload handler intercepts HTML file chooser requests and launches Android's
Storage Access Framework using `Intent.ACTION_OPEN_DOCUMENT`, rather than
relying on the browser's default image chooser.

## Important limitation

This app requests the document picker and passes the selected `content://` URI
back to WebView. Android providers expose the selected document's display name
through `OpenableColumns.DISPLAY_NAME`, and WebView/Chromium may use that
metadata when constructing the uploaded file.

This is **not a guarantee** that UPSC will accept the upload. The portal may
validate the filename or file metadata on its own, and WebView/Android provider
behaviour can vary. Test with a non-sensitive copy first. Do not submit the
application until the displayed filename and portal validation both succeed.

The app does not modify, rename, re-encode, or copy the selected image.
It requests read access to the selected document URI.

## Requirements

- Android Studio (current stable)
- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.7.3 / Gradle 8.9

## Build

1. Extract the project.
2. Open the `NaseemBrowser` folder in Android Studio.
3. Allow Gradle sync to complete.
4. Confirm JDK 17 is selected under Android Studio's Gradle JDK settings.
5. Connect your Android phone with USB debugging enabled, or use an emulator.
6. Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

Debug APK output:

`app/build/outputs/apk/debug/app-debug.apk`

To build from a terminal:

```bash
gradle assembleDebug
```

If Gradle is not installed globally, use Android Studio's Gradle integration
or generate a Gradle wrapper from Android Studio.

## Install

Copy `app-debug.apk` to the phone and install it. Android may ask you to allow
installation from the file manager used to open the APK.

## Test the upload flow

1. Open Naseem Browser.
2. Navigate to the UPSC portal and sign in.
3. Open the photograph upload field.
4. The app should launch the Android document picker.
5. Navigate to Downloads and select the JPG/JPEG file.
6. The app displays the document provider's reported display name in a toast.
7. Check the filename shown by the portal before proceeding.

If the portal still displays a numeric name or rejects the image, the issue is
not solved by this browser alone. Do not repeatedly submit or alter the original
photo; contact the portal support team with the exact error.

## Security notes

- Only HTTPS/HTTP pages are kept in the WebView.
- JavaScript and DOM storage are enabled because application portals commonly
  require them.
- File-system access is disabled.
- The selected document is granted to WebView through its content URI.
- This is a focused utility browser, not a general-purpose hardened browser.
  Avoid using it for banking or unrelated sensitive browsing.
