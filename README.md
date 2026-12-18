# ZFlip5-OuterAssistant

A dedicated Android assistant for the Samsung Galaxy Z Flip5 cover display.

## Current milestone

- The main screen has two independent entries: **开启外屏助手** and **快捷栏设置**.
- The enable switch starts/stops the accessibility overlay; if permission is missing, the app explains why and offers to open Android Accessibility Settings.
- Shortcut settings are independent of the enable switch and are retained when the assistant is turned off.
- Configure the visible action limit (2–5), icon size (8–22 dp), enabled actions, and action order.
- The toolbar uses a black capsule with white line icons and is positioned relative to the cover display cutout.
- Display changes and rotation trigger geometry recalculation.
- Actions: Back, Home, Recents, Notifications, and Quick Settings.

## Build

Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17, compile SDK 35.

GitHub Actions produces a debug APK artifact. Hardware behavior still requires validation on a real Galaxy Z Flip5; no emulator result can prove Samsung's cutout geometry, icon legibility, or touch feel.
