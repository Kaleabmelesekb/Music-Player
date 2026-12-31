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

**Video** (opens in its own full-screen player, MX Player style)
- Library by folder or all videos, grid or list, sort by newest / name / length / size, search, quality tags (1080p, 4K), NEW badges, "Continue watching", multi-select to share or delete, and play a link (files, HLS, DASH)
- Gestures: swipe the left half for brightness, the right half for volume up to 200%, swipe across to seek with a time preview, double-tap either side to skip (5 to 30 s, your choice), long-press for 2x, pinch to zoom and pan
- Layout follows MX Player: audio, subtitle and HW / HW+ / SW decoder buttons on top, a scrollable row of round shortcuts (night mode, shuffle, mute, sleep timer, A-B repeat, audio effect, equalizer, speed, screenshot, background play, rotation, loop, mirror, vertical flip, popup, bookmarks) that you can pick from with Customise Items, and side panels instead of pop-up sheets
- Controls: lock, aspect modes (fit, crop, stretch), rotate, A-B repeat, loop, night mode, sleep timer, speed from 0.25x to 4x, next/previous with an Up next list, file info, remaining-time toggle, clock and battery
- Audio tracks and subtitles: embedded or your own SRT, VTT and ASS files, with delay in either direction, size, colour, background and position; remembered per video
- AC3, E-AC3, DTS and TrueHD audio through bundled FFmpeg decoders
- Screenshot to Pictures/Sonara, bookmarks per video, rename and delete from the player, equalizer and audio effects
- Picture-in-picture with play/pause, optional audio-only background play with notification controls, remembers where every video stopped, opens video files and links from other apps

**Layout**
- Three tabs (Home, Music, Videos) in a floating dock, a floating mini player with a progress ring, Search and Settings in the top bar

**More**
- Home-screen widget, online lyrics lookup (only when you tap it), swipe a song to play it next, save the queue as a playlist
- Fade between songs, skip silence, smooth fade on play/pause, long tracks (audiobooks, podcasts) resume where you stopped

**Sound**
- Equalizer with presets, bass boost, virtualizer and loudness boost
- One-tap effects: 8D and 16D audio (best on headphones), slowed + reverb, nightcore, sped up, vaporwave, lo-fi, underwater, old radio, karaoke (lowers centred vocals on stereo songs), echo, wide stereo, chipmunk and deep voice

**Look**
- Dark, AMOLED black, light or system theme, eight accent colours or Material You wallpaper colours (Android 12+)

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
  ui/        Compose screens: home, library, detail pages, now playing, equalizer, search, settings, video library and the full-screen video player (`VideoActivity`)
```
