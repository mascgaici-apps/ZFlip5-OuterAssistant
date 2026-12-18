# ZFlip5-OuterAssistant

A clean Android project for a Samsung Galaxy Z Flip5 cover-display assistant.

## First milestone
- A single on/off switch in the app.
- User-authorized overlay foreground service.
- Discover a secondary cover display instead of hard-coding a display ID.
- Read `DisplayCutout` insets and position a minimal black capsule with white line icons at the detected cutout.
- Re-evaluate display geometry when Android reports display changes/rotation.

Target test device: Galaxy Z Flip5 (SM-F7310 / SM-F731N), cover display around 748x720. Device-specific behavior must be verified on hardware; Android/OEM overlay and cutout-inset dispatch varies by build.

## Build
Use Android Gradle Plugin 8.7.3, JDK 17, compile SDK 35.

The first CI build is a debug APK. It is not a signed release/update package.
