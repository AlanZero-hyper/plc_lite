# Third-Party Notices

## usb-serial-for-android

Parts of the CH340/CH341 and CP210x control-request sequences in this project were
adapted from the [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android)
project.

- Copyright 2011-2013 Google Inc.
- Copyright 2013 mike wakerly <opensource@hoho.com>
- Copyright 2014 Andreas Butti
- Project home: https://github.com/mik3y/usb-serial-for-android
- License: Apache License, Version 2.0

The adapted code is limited to protocol constants, control-transfer sequences, and the
endpoint/claim handling needed by the D2 loopback test. It has been rewritten as Kotlin
for this project; the upstream project does not endorse this app.

The Apache License 2.0 text is reproduced in `LICENSE`.
