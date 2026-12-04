# Schaltplan — Ebenen & Leisten (Trackliste · Dateimanager · NowPlaying)
*Vertiefung zu `SCHALTPLAN.md`. Thema: das Ebenen-Modell (Ebene 0/1/2 je Kontext), wie die Leisten es steuern, und wo NowPlaying, Trackliste und Dateimanager sitzen. Angelegt am 18.07.2026 (R7) — ausgelöst durch die Schaltplan-Pflicht (3. ähnliche Anfrage zu Leisten/Ebenen, siehe `ANFRAGEN-LOGBUCH.md`). Dieser Plan = aktueller Code, lesbar übersetzt.*

← zurück zu `SCHALTPLAN.md` (Verteiler, Abschnitt 0) · Schwester: `SCHALTPLAN-MEDIENWECHSEL.md` (WOHIN Wische schalten) · `SCHALTPLAN-GESTEN.md` (WIE erkannt)

---

## 1. Ebenen-Modell pro Kontext (Ist, R7)

```
Zustand: uiState.level ∈ {0,1,2}   (+ uiState.mediaContext)

AUDIO:
   Ebene 0 = NowPlaying (Thumbnail/Detail)  ← NUR per Track-Icon-Klick erreichbar
   Ebene 1 = TrackListPanel  ← die Audio-"Startfläche"
   Ebene 2 = FileManagerPanel (Vollmanager)

BILD / VIDEO / TEXT:
   Ebene 0 = Viewer (Bild/Video/Text-Fläche)
   Ebene 1 = MediaListPanel (Liste der Bilder/Videos/Texte)  ← OBERER Drawer
   Ebene 2 = Editor (Bild-/Video-Editor bzw. Text-Vollbild-Editor)
```

Unterer Drawer (Audio) vs. oberer Drawer (visuelle Liste) sind GETRENNT: die
Musikleiste unten steuert die Audio-Ebenen, die Medienleiste oben die visuelle Liste.

---

## 2. Wer schaltet die Ebenen (Leisten-Gesten)

```
MusicPlayerBar (unten):
   AUDIO-Modus:
      hoch  → levelUp        (0→1 Trackliste, 1→2 Dateimanager)
      runter→ Ebene 0: Musik-Editor · sonst levelDownConfirming
   BILD/VIDEO/TEXT-Modus (Overlay-Leiste, sichtbar wenn hasQueue):
      hoch  → openAudioList   ← Kontext=AUDIO, Ebene=1 (Trackliste über allem)
      runter→ (nichts)
      links/rechts → Track prev/next (mediaLoop)

MediaTopBar (oben, nur visuelle Modi):
      hoch  → levelDownConfirming   (Achtung: „hoch zur Mitte" = Ebene runter)
      runter→ levelUp               (Liste → Editor)
```

---

## 3. NowPlaying: kein Hauptmodus mehr (Nutzer-Entscheid 18.07.)

```
FRÜHER: „Richtung Audio" wischen → switchContext(AUDIO) → Ebene 0 = NowPlaying
         → man landete beim Browsen von Video/Bild ungewollt auf dem Thumbnail.

JETZT:
   goAudio (alle Wisch-Ausgänge Richtung Audio) = viewModel.openAudioList()
      → landet auf der TRACKLISTE (Ebene 1), nie auf dem Thumbnail.
   ContextSwitcher / FloatingModeSwitcher, Audio-Button = switchOrAudioList
      → für AUDIO ebenfalls openAudioList().
   NowPlaying öffnet NUR über:
      TrackListPanel → Tap auf das runde Track-ICON  → showNowPlayingAt(i)
         = playTrackAt(i) + level=0
      (oder Trackliste nach unten schließen → Ebene 0)
```

Datenfluss:
```
Track-Icon-Tap ─► TrackListPanel.onTrackIconTap(i)
                    ─► MainScreen: viewModel.showNowPlayingAt(i)
                         ─► playTrackAt(i) [Kontext=AUDIO, Queue+Play]
                         ─► level = 0  → NowPlaying sichtbar
Track-ZEILE-Tap ─► onTrackTap: play (bzw. im Markiermodus toggeln) — level bleibt
```

---

## 4. „Trackliste + Dateimanager in JEDEM Modus"

Erfüllt über Abschnitt 2: In Bild/Video/Text öffnet der Hochzieh-Wisch der unteren
Leiste `openAudioList()` (Kontext wird Audio, Ebene 1 = Trackliste); von dort weiter
hoch → Ebene 2 = Dateimanager. Musik läuft weiter; der Video-Player wird beim
Kontextwechsel freigegeben (Video stoppt — bewusst, da Fläche wechselt).

**Bewusste Vereinfachung (offen für später):** Die Trackliste erscheint NICHT als
Overlay über dem laufenden Video, sondern wechselt in den Audiokontext. Overlay-über-
Video wäre Einheit B (eigener Zustand statt Kontextwechsel).

---

## 5. Offene Punkte / Rückweg

1. **Rückweg aus der Trackliste in den vorherigen Bild/Video-Modus:** aktuell über
   Switcher oder NowPlaying-Wisch. Ein „zurück zum letzten visuellen Modus" (BackHandler
   merkt sich den vorherigen Kontext) wäre nutzerfreundlicher — offen.
2. Overlay-Trackliste über laufendem Video (Einheit B).
3. FloatingModeSwitcher-Position nicht persistiert (siehe MEDIENWECHSEL-Plan).
