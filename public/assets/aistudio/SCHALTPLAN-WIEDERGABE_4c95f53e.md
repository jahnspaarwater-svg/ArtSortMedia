# Schaltplan — Wiedergabe & Player-Lebenszyklus
*Vertiefung zu `SCHALTPLAN.md`. Thema: die zwei getrennten Player (Audio-Controller vs. pro-Seite Video-Player), Position/Seek, Stummschaltung, Loop, Musik-unter-Video. Code als lesbarer Plan, geprüft am 18.07.2026 (R7).*

← zurück zu `SCHALTPLAN.md` (Verteiler, Abschnitt 0)

---

## 1. Zwei getrennte Player (wichtig!)

```
AUDIO: PlayerController.kt — EIN langlebiger ExoPlayer (Musik-Queue)
        besitzt: Play/Pause, next/previous(loop), Shuffle, RepeatMode, Seek, Volume, Speed
        publish(): PlayerUiState (isPlaying, currentTrackId/Title/Artist, hasQueue,
                   shuffle, repeatMode, durationMs) via StateFlow
        Lebt so lange wie das ViewModel.

VIDEO: VideoViewer.VideoPage — pro Pager-Seite EIN kurzlebiger ExoPlayer
        remember(video.id){ ExoPlayer… }  +  DisposableEffect{ onDispose{ release() } }
        → beim Verlassen der Seite/des Videokontexts wird der Player FREIGEGEBEN.
        Kein MediaSessionService → keine Hintergrund-Wiedergabe (Roadmap #4).
```

---

## 2. Audio-Navigation (mit Loop, R6)

```
next(loop):     hasNext ? seekToNext : (loop ? seekTo(0. Titel) : nichts)
previous(loop): pos>3 s ? Titel neustarten
                        : hasPrev ? seekToPrevious
                                  : (loop ? seekTo(letzter Titel) : Anfang)
Aufrufer: MusicPlayerBar (Buttons + Wisch links/rechts) → immer mit settings.mediaLoop
```

## 3. Seekbar-Position (⚠️11, hochgezogen)

```
AUDIO:  MainScreen pollt  positionMs = playerController.positionMs()  alle 300 ms
        (LaunchedEffect key: currentTrackId + isPlaying) → an beide Musikleisten
VIDEO:  VideoPage meldet (pos, dur) alle 400 ms via onProgress, NUR wenn isCurrent
        Seek von der Bar: seekRequestMs ↓ in die aktive VideoPage → player.seekTo
        (nur die CURRENT-Seite reagiert; onSeekConsumed setzt zurück)
```

## 4. Zustands-Kopplungen Video

```
isActive (== currentPage && !isPaused) → player.playWhenReady
isCurrent (== currentPage)             → beim Verlassen seekTo(0); Pause behält Position
isMuted   → volume 0/1        loopEnabled → REPEAT_MODE_ONE/OFF
onEnded (Loop aus) → MainScreen blättert zum nächsten Video (mediaLoop-Wrap)
pauseMusicInVideo (Setting) → beim Wechsel in Video pausiert der AUDIO-Controller
```

---

## 5. Hotspots / Fallstricke

| Punkt | Achtung |
|---|---|
| Zwei Player | Audio- und Video-Lautstärke/Seek sind UNABHÄNGIG — nicht verwechseln |
| Video-Player-Leak | jede VideoPage MUSS `release()` im onDispose; sonst Leak beim Blättern |
| Position bei Pause | nur `isCurrent`-Wechsel spult zurück, reines Pausieren NICHT (sonst springt die Seekbar) |
| Polling-Schleifen | `while(true){ … delay }` in LaunchedEffect — Key-Wechsel startet neu; kein manuelles Cancel nötig |
| Hintergrund | ohne MediaSessionService stoppt Musik bei bestimmten Lifecycle-Zuständen — bewusst offen |

## 6. Offen
- MediaSessionService + Notification (Hintergrund, Lockscreen, Audio-Focus) — Roadmap #4.
- Gapless, Picture-in-Picture — Kür.
