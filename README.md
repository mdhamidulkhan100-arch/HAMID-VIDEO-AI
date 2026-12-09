# HAMID VIDEO AI v0.2.0

First functional editing milestone.

## Implemented in this milestone
- Pick a video from Android's document picker.
- Preview and playback using AndroidX Media3 ExoPlayer.
- Trim by entering start/end time in seconds.
- Export an MP4 using AndroidX Media3 Transformer.
- Choose the final save location with Android's document picker.
- No account, subscription, watermark, or network permission is required for basic editing.

## Not yet implemented
- Multi-clip timeline and clip rearrangement
- Split tool and non-destructive project save
- Image/video overlay tracks, text/subtitles, and separate audio tracks
- Undo/redo
- AI image/video generation

These are next milestones, not falsely advertised as working features.

## Build
Requires JDK 17, Gradle 8.9, Android SDK 35.
Run `gradle assembleDebug`.
APK: `app/build/outputs/apk/debug/app-debug.apk`.

Media3 Transformer documentation:
https://developer.android.com/media/implement/editing-app
