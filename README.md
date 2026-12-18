# ZFlip5-OuterAssistant

A dedicated Android assistant for the Samsung Galaxy Z Flip5 cover display.

## Current milestone

- The main screen keeps a single enable/disable switch.
- Long-press the switch to customize the toolbar: 2–5 actions and icon size (8–14 dp).
- The switch guides the user to enable the app's Accessibility Service when needed.
- The service uses an accessibility overlay (not the ordinary application overlay permission).
- It identifies the square-ish secondary cover display and reads the display cutout bounds.
- The black capsule with white line icons is placed in the free lane next to the physical cutout.
- Display changes/rotation trigger geometry recalculation.
- The five actions are ordered: Back, Home, Recents, Notifications, Quick Settings. When fewer than five are selected, the leading actions are shown.

## Build

Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17, compile SDK 35.

GitHub Actions produces a debug APK artifact. Hardware behavior still requires validation on a real Galaxy Z Flip5; no emulator result can prove Samsung's cutout geometry or touch feel.
