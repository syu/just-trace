# Just Trace

An Android app that shows a picture over the camera view, so you can copy it onto paper by hand.
Put the phone on a stand above the paper, open a picture and draw while watching the screen.
The phone can lean, up to about 40°: the app corrects the picture, so the drawing keeps its proportions.

## Features

- Opens any picture on the phone, with adjustable opacity
- Outline mode that shows only the lines of the picture, so the paper stays visible
- Tilt correction for a phone that doesn't look straight down: measured by the phone, or set by hand
- Fit to paper: finds the sheet in the camera view and fits the picture to its size, angle and tilt.
  It needs the whole sheet in view, on a darker surface
- Fit to screen: zooms the camera so that the sheet fills the screen
- Move, resize and turn the picture with your fingers; rotate by 90°, flip or reset it with buttons
- Undo for changes to the picture's place
- Lock that keeps the picture in place while you draw, and hides the other controls
- Camera zoom, flashlight and focus lock, where the phone's camera supports them
- Works with the phone upright or on its side: the icons turn with it, and new pictures open upright
- Keeps the screen on, and keeps the picture and settings when the phone is turned

The app works without an internet connection. It shows no ads and doesn't save or send pictures.

## Requirements

Android 6 or newer and a back camera. The only permission the app asks for is the camera.

## Building

Open the project in a current version of Android Studio, or run:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

Gestures have tests that run on a phone or emulator:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

Release builds are unsigned unless these Gradle properties are set. Keep them outside the project,
in `.gradle/gradle.properties` in your home folder. Write the full path, with forward slashes:

```properties
justTraceStoreFile=D:/full/path/to/keystore.jks
justTraceStorePassword=...
justTraceKeyAlias=...
justTraceKeyPassword=...
```

Built with Kotlin, Jetpack Compose, Material 3 and CameraX.

## Privacy and contact

- [Privacy policy](https://simpleyetuseful.com/just-trace/privacy/)
- Questions and problems: simpleyetuseful.dev+support@gmail.com
- Website: [simpleyetuseful.com](https://simpleyetuseful.com)

## Licence

Copyright © 2026 Simple Yet Useful

Just Trace is free software under the [GNU General Public License, version 3](LICENSE). You may use,
change and share it, also for money. If you distribute it, changed or not, you must offer the source
code under the same licence. It comes without any warranty.

The licence gives no trademark rights to the name "Just Trace" or its icon. Please publish changed
versions under another name and icon.
