# Schaltplan — innere Verschaltung der App
*Arbeitsdokument für die Entwicklung. Zweck: bei jedem nächsten Schritt einen klaren Kopf behalten — wer hängt woran, wo sind die Komplexitäts-Hotspots, welche Kette löst ein Ereignis aus. Wird nach strukturellen Änderungen gepflegt. Stand: 18.07.2026 (R7).*

---

## 0. Verteiler — Verzeichnis der Vertiefungs-Schaltpläne

**Diese Datei ist die Hauptdatei (Hub).** Bei jeder Anfrage gilt: diesen Verteiler ansehen, die zum Thema passenden Vertiefungs-Schaltpläne lesen UND nach der Änderung pflegen. Schaltpläne, deren Thema die Anfrage nicht berührt, dürfen ignoriert werden.

**Schneller Einstieg (immer zuerst, egal welches Thema):**
- `CODEKARTE.md` — dichter Maschinen-Index: Datei → Rolle → Schlüssel-Symbole → harte Regeln + Änderungs-Rezepte (Setting = 5 Stellen usw.). Ersetzt das Durchsuchen des Call-Graphs.
- `ANTI-PATTERNS.md` — die NIE-Liste (A1–A14): Fehler, die schon einmal Zeit/Build gekostet haben.

| Vertiefung | Thema | Lesen wenn die Anfrage betrifft… |
|---|---|---|
| `SCHALTPLAN-GESTEN.md` | Swipe-/Touch-**Erkennung** (WIE): Detektoren, Diagnose G1–G7, Fixplan, neue Gesten (4b) | Wischen, Tippen, Halten, Zoom, Pager, Leisten-Gesten |
| `SCHALTPLAN-MEDIENWECHSEL.md` | Kontextwechsel Audio/Bild/Video/Text (WOHIN): alle Eingänge, Floating-Medienwechsler, Ziel-Modell Einheit B | Medienwechsel, Floating-Switcher, Wisch-Flächen-Modell, Erreichbarkeit der Modi |
| `SCHALTPLAN-EBENEN.md` | Ebenen-Modell (0/1/2), Leisten-Steuerung, Trackliste/Dateimanager in jedem Modus, NowPlaying nur per Track-Icon | Leisten, Ebenen, Trackliste, Dateimanager-Zugang, NowPlaying/Thumbnail |
| `SCHALTPLAN-DATEIMANAGER.md` | Vollmanager: FsEntry-Listing, FileOperations, Berechtigung, Zwischenablage, Teilen, Demo-Ablage | Dateiliste, Kopieren/Verschieben/Löschen/Umbenennen, Alle-Dateien-Zugriff, Teilen |
| `SCHALTPLAN-EINSTELLUNGEN.md` | Settings-Kreislauf (~70 Werte, DataStore), Import/Export-JSON, Konfig-App-Grundlage | Einstellungen, Defaults, Profil-Import/Export, Konfig-App |
| `SCHALTPLAN-WIEDERGABE.md` | Zwei Player (Audio-Controller vs. pro-Seite Video), Seek/Position, Loop, Musik-unter-Video | Wiedergabe, Player-Lebenszyklus, Seekbar, Hintergrund-Audio |
| `SCHALTPLAN-EDITOREN.md` | Bild-/Video-/Musik-/Text-Editor, „Kopie speichern"-Prinzip, Transformer/Bitmap | Editieren, Trimmen, Filter/Drehen, Text-Editor |
| `SCHALTPLAN-PLAYLISTBUTTONS.md` | **Playlist-System komplett**: Floating-Buttons, Marker in Listen, Ablage-Ordner, Zwei-Ebenen-Zuweisung, Persistenz (P1–P5 ✅) | Playlists, Zuweisung, Floating-Icons, Marker, Mitgliedschaften, Playlist-Ordner |

**Regel für NEUE Schaltpläne:** Wird ein Thema komplex und fehleranfällig (Faustregel: ≥ 2 Bau-Runden mit Fehlversuchen, oder ≥ 3 zusammenspielende Dateien mit eigenem Zustand), bekommt es einen eigenen `SCHALTPLAN-<THEMA>.md` — und wird SOFORT hier in die Tabelle eingetragen. Ohne Eintrag hier existiert er nicht (wird sonst nie wieder gelesen). Aktuell 9 Vertiefungen (GESTEN, PLAYLISTBUTTONS, MEDIENWECHSEL, EBENEN, DATEIMANAGER, EINSTELLUNGEN, WIEDERGABE, EDITOREN). Nächste Kandidaten bei weiterem Wachstum: Berechtigungs-Feinsteuerung (Roadmap #10), Room-Index (Roadmap #8), Hintergrund-Wiedergabe (Roadmap #4, dann in WIEDERGABE ausbauen).

## 1. Komponenten-Landkarte (Schichten)

```
                         MainActivity
                    (Theme, Permission, Host)
                              │
                         MainScreen  ◄── DER eine Bildschirm (God-Composable)
                    sammelt alle Flows, rendert alles
                              │
        ┌─────────────────────┼──────────────────────────────┐
     Content-Zone         Leisten/Panels                 Overlays
   NowPlaying            MusicPlayerBar/MediaTopBar     FloatingPlaylistBar
   ImageViewer           TrackListPanel                 Auswahl-Zähler-Chip
   VideoViewer           MediaListPanel                 SettingsScreen
                         FileManagerPanel               MusicEditorPanel
                         EditModePanel                  PlaylistManager
                              │
                        MainViewModel  ◄── DER zentrale Knoten (God-ViewModel)
                    hält ALLE StateFlows, wired alles
                              │
        ┌───────────┬─────────┼──────────┬──────────────┬─────────────┐
   PlayerController  Settings  Playlist  Assignment    Folder/Media   Demo
   (ExoPlayer)       Repository Repository Store+Executor Scanner       Installer
        │              │         │           │             │
     Media3         DataStore  DataStore   SharedPrefs   Dateisystem
                    (settings) (playlists JSON) +Dateiops  (Ordner=Wahrheit)
```

---

## 2. Zustandsflüsse (StateFlows im MainViewModel)

| Flow | Typ | Inhalt | Wird gelesen von |
|---|---|---|---|
| `uiState` | UiState | level, mediaContext, folderName, tracks/images/videos, isLoading, isSavingEdit | ganzer MainScreen |
| `fmState` | FmState | currentDir, subDirs, mediaCount, roots, **entries, selected, clipboard(+move), query, busy, hasAllFilesAccess, lastMessageRes** | FileManagerPanel |
| `settings` | AppSettings (~75) | alle Einstellungen | überall (Leisten, Viewer, Icons, Editoren) |
| `favorites` | Set<mediaId> | Favoriten-Marker | Listen (Herz-Marker) |
| `playlists` | List<Playlist> | alle Playlists (Ordner+Meta) | FloatingPlaylistBar, PlaylistManager |
| `memberships` | Map<plId, Set<mediaId>> | Zuordnung je Playlist — **persistiert** (AssignmentStore) | FloatingPlaylistBar (Icon) + **PlaylistMarkers** (alle Listen) |
| `selected` / `selectMode` | Set / Boolean | Markierungsauswahl | Listen, Zähler-Chip, Icon-Tap |
| `playerController.state` | PlayerUiState | isPlaying, trackId, title, duration, shuffle, repeat, volume | Leisten, NowPlaying, Seekbar |

**Lokaler UI-Zustand (nur in MainScreen, nicht im VM):** barsVisible, zoomed, videoPaused, slideshowActive, videoLoop, positionMs, appVolume, **videoPosMs/videoDurMs/videoSeekReq**, **textIndex**, settingsAnchor, musicEditorOpen, interactionTick.

---

## 3. Datenfluss-Ketten (Ereignis → Wirkung)

**Einstellung ändern:**
`SettingsPanel` → `VM.setXxx()` → `SettingsRepository` → DataStore → `settings`-Flow → MainScreen re-komponiert → Composable nutzt neuen Wert. *(reaktiv, sofort)*

**Ordner laden:**
`FileManagerPanel.onConfirm` → `VM.loadFolder(dir)` → `FolderScanner.scan(sort/hidden aus settings)` → `uiState.tracks/images/videos` **+ knownMedia-Map** + `setLastFolderPath`.

**Herz/Icon-Tap (Einzel):**
`FloatingPlaylistBar.onTapPlaylist` → `VM.toggleAssignment(id, pl)` → **(1)** `memberships` sofort umschalten (UI reagiert) → **(2)** bei Favoriten `AssignmentStore.setFavorite` → **(3)** Hintergrund: `AssignmentExecutor.assign/unassign` (Kopie/m3u/Referenz + Duplikatregel).

**Markieren & Mehrfachzuweisung:**
Liste: 1 s Halten → `VM.markMedia(id)` → `selected` wächst → `selectMode=true`. Tap im Modus → `VM.toggleSelection`. Icon-Tap → `VM.assignSelectionTo(pl)` (alle Markierten, Modus bleibt). Zurück/X → `VM.clearSelection`.

**Wiedergabe/Seek:**
Track-ZEILE-Tap (IDLE) → `VM.playTrackAt` → `PlayerController.setQueueAndPlay`. Track-ICON-Tap → `VM.showNowPlayingAt` (spielen + Ebene 0 = NowPlaying). Seekbar Audio: `positionMs` alle 300 ms; Video: aktive Seite meldet alle 400 ms. `onSeek` → `PlayerController.seekTo` bzw. `videoSeekReq`.

---

## 4. Gesten-Verschaltung (die kniffligste Stelle)

**Zwei Zonen** entscheiden zuerst: *Leiste* (steuert Ebenen/Track) vs. *Content* (navigiert Medien/wechselt Kontext).
Dann entscheidet der **Kontext** (Audio/Bild/Video) über die Bedeutung.

| Ebene 0 | Ebene 1 | Ebene 2 |
|---|---|---|
| Audio: **NowPlaying** (nur per Track-Icon) | **Trackliste** (Audio-Start) | File-Manager |
| Bild: Viewer | Bilder-Liste | Bild-Editor |
| Video: Viewer | Video-Liste | Video-Editor |
| Text: Viewer | Text-Liste | Text-Editor |

Sonderfälle (R7): „Richtung Audio" wischen bzw. untere Leiste hochziehen landet auf der **Trackliste** (`openAudioList`), NICHT auf NowPlaying — das öffnet nur per Track-Icon. Audio-Leiste bleibt permanent unten. „2 s Mitte" = Editor je Kontext. „Leiste runter" (Audio, Ebene 0) = Musik-Editor.

**Drei Detail-Pläne** statten diesen Abschnitt aus: `SCHALTPLAN-GESTEN.md` (Erkennung), `SCHALTPLAN-MEDIENWECHSEL.md` (Kontextwechsel), `SCHALTPLAN-EBENEN.md` (Leisten/Ebenen).

---

## 5. Komplexitäts-Hotspots & Risiken (bewusst im Blick behalten)

| Hotspot | Warum heikel | Gegenmaßnahme / Plan |
|---|---|---|
| **Playlist-Buttons (Floating-Icons)** | komplexestes Einzelstück: One-Click + Mehrfach + Drag + Menü + Aura + 2-Ebenen-Zuweisung | **eigener Schaltplan:** → `SCHALTPLAN-PLAYLISTBUTTONS.md` |
| **MainScreen (God-Composable)** | sehr groß, viele lokale States, viele Verzweigungen | vor großen Features ggf. in Unter-Composables splitten; NICHT beiläufig |
| **MainViewModel (God-VM)** | hält allen Zustand + alle Aktionen | bei File-Manager-Ausbau evtl. Fm-Logik in eigenes VM/UseCase auslagern |
| **memberships** | ✅ jetzt persistiert (AssignmentStore, SharedPrefs je Playlist) | Room (Roadmap #8) ersetzt es später durch echten Index |
| **knownMedia-Map** | Workaround, damit Zuweisung ordnerübergreifend geht | ok; mit Room-Index sauberer |
| **Gesten × Kontext × Ebene** | kombinatorisch, Konfliktquelle | Referenz: `SCHALTPLAN-GESTEN.md`/`-MEDIENWECHSEL.md`/`-EBENEN.md`; neue Gesten dort zuerst |
| **Video-Player pro Page** | jeder VideoPage hat eigenen ExoPlayer (Release-Pflicht!) | ✅ ⚠️11 gelöst: Seekbar zieht Position/Seek der aktiven Seite hoch (`SCHALTPLAN-WIEDERGABE.md`) |
| **Bash-Mount zeigt .kt veraltet** | Grep/Build-Checks auf .kt unzuverlässig | Wahrheit = Read/Edit-Tool + echter Gradle-Build auf dem PC |
| **Strings müssen 3-sprachig sein** | fehlender String = Build-Fehler | nach jeder Runde Python-Check values/de/es == gleich |

---

## 6. Regeln, um den Kopf klar zu halten (Checkliste vor jedem Schritt)

1. **Wo greift die Änderung an?** Genau eine Schicht aus Abschnitt 1 benennen.
2. **Welcher StateFlow ist betroffen?** (Abschnitt 2) — neue Zustände in den VM, nicht in MainScreen streuen.
3. **Neue Geste?** → zuerst in Abschnitt 4 eintragen, Konflikt prüfen.
4. **Neuer sichtbarer Text?** → in alle drei strings.xml.
5. **Dateioperation?** → immer off-Main (Coroutine), nie im Main-Thread.
6. **Nach dem Bauen:** Protokoll lesen, dann Referenztabellen + ggf. diesen Schaltplan aktualisieren.

---

## 7. Vollwertiger Dateimanager (R6, umgesetzt)

**Komponenten:**
- `FolderScanner.listEntries(dir, sort, desc, hidden, query) → List<FsEntry>` — Ordner zuerst, dann Dateien; `FsEntry(file, isDir, kind, size, modified)`.
- `FileOperations` — `copy/move/delete/rename/createFolder`, alle off-Main, rekursiv, mit Kollisions-Umbenennung „(2)"; Rückgabe `OpResult(ok, failed)`.
- `MainViewModel.FmState` erweitert: `entries, selected(Set<Pfad>), clipboard, clipboardMove, query, busy, hasAllFilesAccess, lastMessageRes`. VM-Funktionen `fm*` (Auswahl, Zwischenablage, Einfügen, Löschen, Umbenennen, Neuer Ordner, Teilen-Quelle, `refreshStorageAccess`).
- `FileManagerPanel` — Liste/Raster (`fmGridView`), Long-Press-Auswahl, Aktionsleiste bei Auswahl, Einfügen-Leiste bei Zwischenablage, Suche, Sortiermenü, „Alle Dateien"-Banner. Teilen über `FileProvider` (`${applicationId}.fileprovider`, `res/xml/file_paths.xml`).

**Berechtigung:** `MANAGE_EXTERNAL_STORAGE` (Manifest) → `Environment.isExternalStorageManager()`; Erteilen per `Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`; Neu-Prüfung bei jedem `ON_RESUME` (LifecycleObserver im Panel).

**Demo:** `DemoContentInstaller` schreibt bei Zugriff nach `Downloads/HybridMediaPlayer` (inkl. Texte), sonst app-privat; nach Erteilung migriert `refreshStorageAccess` dorthin und setzt die Roots.

**Nächster Schritt:** ⚠️11 Video-Bar-Seekbar (Player-Zustand hochziehen); optionaler SAF-Weg für Nutzer ohne „Alle Dateien"; Kopier-Fortschritt bei großen Mengen.
