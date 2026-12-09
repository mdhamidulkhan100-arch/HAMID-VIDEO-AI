# HAMID VIDEO AI — Starter v0.1.0

First Android project shell for the HAMID VIDEO AI app.

## Current working features
- Native Android home screen
- Open a video from the phone using Android's document picker
- Preview the selected video
- Basic navigation placeholders for AI Studio, projects, and reward center

## Not implemented yet
- Timeline editing, trimming, transitions, export/rendering
- AI image/video generation
- AdMob rewarded ads and secure credit validation

These are deliberately labeled as upcoming features; no paid API or ad SDK is included in this starter.

## Build
Requires JDK 17, Gradle 8.9, Android SDK platform 35 and build tools.
Run: `gradle assembleDebug`
APK: `app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions workflow is included at `.github/workflows/build.yml`.
