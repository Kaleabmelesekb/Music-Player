# Market research: what the best players do, and where they fall short

Done on 10 December 2026 from reviews, project READMEs and user forums. Each finding is tied to a source at the bottom. Where a source did not say something, this document does not claim it.

## Music players

| Player | What it is loved for | What users say it lacks |
|---|---|---|
| **Poweramp** | Speed, deep theming, EQ presets, gapless and crossfade, widgets | A paid app after a 15-day trial. Users on its own forum call the UI "too clever": the queue takes too many steps to reach, Back climbs the library hierarchy instead of returning to the last screen, animations are slow, tapping the artist on Now Playing does nothing, swiping a track does not queue it |
| **Musicolet** | Free, no ads, multiple queues, tag editor, tiny APK | Dated UI, limited theming, crossfade and normalisation behind the paid tier |
| **Namida** | The richest feature list: lyrics editor with sync, queues that persist, backup and sync, video library, parametric EQ, scrobbling | Heavy and complex, "not great for audiophiles" |
| **Oto, Simple Music Player, Retro** | Clean Material design, light | Basic customisation; Retro has no equalizer |
| **Omnia** | Easy to navigate | Equalizer and customisation are behind a paywall |
| **Neutron** | Audiophile engine, parametric EQ, DAC support | Clunky interface, steep learning curve, paid |
| **Plexamp / Symfonium** | Streaming from your own server | Needs a server. Plexamp users ask for a local folder as a source, auto-play and auto-pause on Bluetooth, whole-folder playlists, cross-album shuffle, and music that survives being closed from recents |
| **YouTube Music** | Huge catalogue | Weak as a local player, patchy lyrics, dated UI |
| **Spotify** | Lyrics on almost everything, modern design | Not a local player |

## Video players

| Player | What it is loved for | What users say it lacks |
|---|---|---|
| **VLC** | Plays everything, open source, no ads | Slow, "lumbering" UI with important controls in an overflow menu. A reviewer found: speed changeable only through a menu and it drifts audio from video, swipe-seeking shows no preview, after unlocking the screen it drops to audio-only, the file list shows nothing about what was already played, files can only be selected one at a time |
| **MX Player** | Gestures, long-time favourite | Aggressive ads, subscription to remove them, slow startup |
| **Next Player** | Beautiful Material You design, controls where you expect them | No audio library, no playlists, no casting |
| **Just Player** | Light, polished, no ads, PiP, audio and subtitle tracks, pinch zoom, long-press lock | By design: no media library and no audio |

## The gap

No single app combines a polished, offline **music library** with a **gesture-rich video player** that is free of ads and accounts. The music apps either skip video or bolt it on; the video apps skip music. The recurring complaints cut across both: buried controls, hidden speed settings, no sign of what you already played, paywalled basics, and lyrics that are missing.

## What Sonara took from this

| Finding | Where it came from | In Sonara |
|---|---|---|
| Swiping a track should queue it | Poweramp forum | Swipe any song row right: it plays next |
| Queue is hard to reach | Poweramp forum | Queue is one tap from Now Playing; you can save it as a playlist (Namida keeps queues) |
| "Back should mean back" | Poweramp forum | Navigation is a real back stack |
| Artist and album should be tappable on Now Playing | Poweramp forum | Tap the artist name; "Go to album" and "Go to artist" in every song menu |
| Lyrics missing on many songs | YouTube Music vs Spotify | "Find online" fetches synced or plain lyrics from LRCLIB on request; paste your own too |
| Speed hidden in a menu | VLC review | One-tap speed chip on Now Playing and on the video player |
| Equalizer paywalled | Omnia, Musicolet | Equalizer, bass boost, virtualizer and loudness are free |
| Ads and subscriptions | MX Player | None. No account. The only network call is the optional lyrics lookup |
| No sign of what was watched | VLC review | Video list shows a progress bar on started videos and a tick on finished ones, plus "Continue watching" |
| Swipe-seek with no preview | VLC review | Horizontal swipe shows the target time as you drag |
| Gestures | MX, Just Player, Next Player | Swipe left side for brightness, right side for volume, double-tap to skip 10 s, pinch to fill or fit, hold for 2x |
| Lock, PiP, track pickers, own subtitle files | Just Player, Next Player | All included, plus automatic picture-in-picture when you leave the app |
| Skip silence | Just Player, Namida | Setting in Sound |
| Home-screen widget | Oto, Musicolet, Namida | Widget with cover and transport buttons |
| Audiobooks and podcasts should resume | Plexamp and Namida requests | Tracks over 15 minutes remember their place |
| Abrupt cuts on pause | Poweramp, Namida (fades) | Short fade on play and pause, can be switched off |

## Second pass: what the first build got wrong

Feedback on the first build was that the layout looked amateur (five tabs) and the video player was nowhere near MX Player. Changes:

| Problem | Fix |
|---|---|
| Five bottom tabs, search and settings buried | Three tabs (Home, Music, Videos); Search and Settings moved to the top bar; floating dock and mini player |
| Video player lacked MX basics | Lock, aspect modes, pinch zoom, 200% volume, A-B repeat, loop, night mode, sleep timer, 0.25x to 4x speed, configurable double-tap skip, Up next queue |
| Subtitles limited to the system defaults | Own renderer: delay both ways, size, colour, background, position, remembered per video |
| Missing audio codecs (the classic MX complaint) | FFmpeg audio decoders for AC3, E-AC3, DTS and TrueHD |
| Video was a separate silo | Video shares the music player: background audio, notification controls, equalizer and sleep timer all work |
| Video library was a flat list | Folders, grid/list, sort, search, NEW and quality tags, multi-select share/delete, play a link |

## Not built yet, and why

These came up repeatedly but were left out of this round rather than done badly:

- **Android Auto and Chromecast**: need a media browser service and the Cast SDK; large, and not testable here.
- **True overlapping crossfade**: needs two players mixed together. Sonara dips the volume out and in between songs ("Fade between songs") on top of gapless playback.
- **Tag editing and ReplayGain**: need a tag library (taglib); Android's scoped storage also makes writing tags involved.
- **Scrobbling, network sources (SMB, WebDAV, Jellyfin)**: need accounts and new permissions; against the "no accounts" design for now.
- **Software video decoding**: Sonara bundles FFmpeg for audio (AC3, DTS, TrueHD), but video uses the phone's hardware decoders, so very unusual video codecs may not play.
- **Subtitle delay for embedded tracks**: delay and styling work for loaded SRT/VTT/ASS files; embedded tracks use the system renderer.
- **Online subtitle search**, SMB/WebDAV network browsing, and a built-in file-manager view.
- **Auto-play when Bluetooth connects**: Plexamp users want it; needs a broadcast receiver and a background-start policy decision.

## Sources

- Android Authority, [best Android music players](https://www.androidauthority.com/best-android-music-players-208990/)
- Beebom, [10 best Android music players](https://beebom.com/best-music-players-android)
- Poweramp forum, [A small rant about Poweramp's UI](https://forum.powerampapp.com/topic/26483-a-small-rant-about-poweramps-ui/)
- Plex forums, [Plexamp: what should have been](https://forums.plex.tv/t/plexamp-what-should-have-been-2-cents/909113)
- Android Authority, [VLC vs Next Player](https://www.androidauthority.com/vlc-player-vs-next-player-3582811/)
- Karl Voit, [VLC for Android](https://karl-voit.at/2024/03/09/vlc-for-android)
- Next Player, [README](https://github.com/anilbeesetti/nextplayer)
- Just Player, [README](https://github.com/moneytoo/Player)
- Namida, [README](https://github.com/namidaco/namida)
- MX Player review summary, [marlvel.ai](https://marlvel.ai/apps/mx-player-video-player)
- Android Authority, [YouTube Music vs Spotify: missing features](https://www.androidauthority.com/youtube-music-vs-spotify-missing-features-3600357)
- LRCLIB, [API reference](https://context7.com/tranxuanthang/lrclib/llms.txt)
