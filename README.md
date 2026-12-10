# Sonara

A fast, good-looking local **music and video** player for Android, written in Kotlin with Jetpack Compose and Media3. No ads, no account, no tracking.

The feature set comes from studying the best players and what their users complain about: see [docs/MARKET_RESEARCH.md](docs/MARKET_RESEARCH.md).

[![Android build](https://github.com/Kaleabmelesekb/Music-Player/actions/workflows/android.yml/badge.svg)](https://github.com/Kaleabmelesekb/Music-Player/actions/workflows/android.yml)

## Features

**Library**
- Songs, albums, artists, folders and playlists, built from the audio on your phone
- Sort songs by title, artist, album, date added, length or play count
- Smart lists: favorites, recently added, most played, recently played
- Search across songs, albums and artists, with search history
- Hide very short clips (voice notes, ringtones)

**Player**
- Now Playing screen tinted with colours taken from the album art
- Queue with jump, play next, remove and clear
- Shuffle, repeat one/all, sleep timer (minutes or end of song)
- Playback speed and pitch
- Lyrics per song: paste plain text or LRC for lines that follow the music
- Live spectrum (needs the microphone permission, Android requires it for audio visuals)
- Media notification, lock-screen controls and headset buttons (Media3 `MediaSession`)
- Resumes your queue and position after the app is closed
- Opens audio files from file managers and browsers

**Video**
- Video library by folder or newest first, with previews, a progress bar on started videos and a tick on finished ones, and "Continue watching"
- Gesture player: swipe the left side for brightness, the right for volume, swipe across to seek with a time preview, double-tap to skip 10 s, pinch to fill or fit, hold for 2x
- Audio and subtitle track pickers, load your own subtitle file (SRT, VTT, ASS, TTML), one-tap speed, lock, rotate, picture-in-picture
- Remembers where every video stopped; opens video files from file managers

**More**
- Home-screen widget, online lyrics lookup (only when you tap it), swipe a song to play it next, save the queue as a playlist
- Skip silence, smooth fade on play/pause, long tracks (audiobooks, podcasts) resume where you stopped

**Sound**
- Equalizer with presets, bass boost, virtualizer and loudness boost

**Look**
- Dark, AMOLED black, light or system theme, eight accent colours

## Build

Requires JDK 17 and the Android SDK (platform 35).

```sh
./gradlew assembleDebug        # app/build/outputs/apk/debug/
./gradlew testDebugUnitTest
```

Every push builds the app on GitHub Actions (`.github/workflows/android.yml`) and uploads the debug APK as a workflow artifact, so you can download and install it from the run page.

## Layout

```
app/src/main/java/dev/sonara/player/
  data/      MediaStore reader, models, LRC parser, SharedPreferences store
  player/    PlayerHub (shared ExoPlayer), PlaybackService, effects, visualizer, art loader
  ui/        Compose screens: home, library, detail pages, now playing, equalizer, search, settings
```
