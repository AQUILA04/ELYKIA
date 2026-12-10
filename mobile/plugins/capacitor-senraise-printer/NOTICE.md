# Notices

## Vendor AIDL

`android/src/main/aidl/recieptservice/` is the print-service contract supplied with the
Senraise / receipt-service SDK (package `recieptservice.com.recieptservice`, document
« The printing service development document » 1.2.0, and the vendor demo).

The archive shipped for this prototype did **not** include a license file for those
AIDL sources, the `printer-release.aar`, or `printer.jar`. The AIDL files are committed
because the Android plugin cannot compile the client stub without them. They are adapted
only by an `import android.graphics.Bitmap` (and a small `Bitmap.aidl` parcelable) so the
current Android Gradle Plugin can compile `printBitmap`.

The binary AAR and JAR are **not** committed. This plugin binds the preinstalled service
`recieptservice.com.recieptservice.service.PrinterService` directly.

Until the vendor license is confirmed, treat these AIDL files as third-party material
with an unclear license. Do not republish them outside this repository.

## This plugin

The Java and TypeScript in this package are original Elykia code (proprietary, same as
the rest of the mobile app). They are not a copy of
https://github.com/Mrkrabss/flutter_senraise_printer_sdk (BSD-3-Clause). That project
was only used as a public reference for the service class name and the broadcast action
strings.
