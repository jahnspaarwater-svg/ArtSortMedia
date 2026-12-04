# Schaltplan — Playlist-System (Buttons · Marker · Ordner · Zuweisung)
*Vertiefung zu `SCHALTPLAN.md` › Abschnitt Overlays. EIN Thema mit einem Datenfluss: Playlists → Mitgliedschaften → Zuweisungs-Backend → Ordner. Die Floating-Buttons sind der Eingang, die Marker in den Listen die zweite Anzeige derselben Daten, der Ablage-Ordner das Ziel. Stand: 17.07.2026 (R6).*

← zurück zu `SCHALTPLAN.md`

---

## 1. Was ein Playlist-Button alles können soll (Soll-Zustand)

| Geste | Soll-Wirkung | Kontext-Gleichheit |
|---|---|---|
| **Tap (One-Click)** | aktuelles Medium dieser Playlist zuweisen/entfernen | **gleich für Audio, Bild, Video, Text** |
| Tap im Markierungsmodus | ALLE markierten Medien zuweisen (Modus bleibt) | gleich für alle |
| Halten + ziehen | Icon frei verschieben (Position gespeichert) | — |
| Halten 2 s still | Playlist-Einstellungen (Settings → Playlists) | — |
| Aura | leuchtet, wenn das zugewiesene Medium spielt/sichtbar | — |
| Sichtbarkeit | über allem, außer FM/Editor/Settings/Zoom | — |
| **Marker in Listen** | je zugeordneter Playlist ein farbiges Icon nebeneinander an der Zeile (Favoriten = Herz) — in Track-, Bild-, Video- UND Textliste | gleich für alle |
| **Ablage-Ordner** | pro Playlist frei wählbarer Pfad (Playlist-Manager, Pfad antippen) — Ziel aller Datei-Aktionen | gleich für alle |
| **Ergebnis** | Datei/m3u landet im Playlist-Ordner → **im Dateiexplorer mit Inhalt sichtbar** | gleich für alle |

---

## 2. Verschaltung (Ist-Zustand)

```
FloatingPlaylistBar (Stack am rechten Rand)
   │  je Playlist ein FloatingPlaylistIcon
   │
   ├─ onTapPlaylist(pl) ──► MainScreen entscheidet:
   │       selectMode?  ──► VM.assignSelectionTo(pl)      (alle Markierten)
   │       confirmBeforeAssign? ──► settingsAnchor=PLAYLISTS
   │       sonst: currentMediumId!=null ──► VM.toggleAssignment(id, pl)
   │
   ├─ onHold2s ──► settingsAnchor = PLAYLISTS
   └─ onMove(x,y) ──► VM.setPlaylistOffset(pl.id, x, y)

VM.toggleAssignment(id, pl):
   (1) memberships[pl.id] umschalten          ← reaktiv, Icon + Marker SOFORT
   (2) AssignmentStore.setMembership(pl.id,…) ← persistiert JEDE Playlist (P4 ✅)
   (3) Hintergrund: AssignmentExecutor.assign/unassign(media, settings,
                    File(pl.folderPath))      ← Ziel = Ablage-Ordner der Playlist
                    → Kopie / m3u / Referenz  (je nach aktiver Aktion)

Zweite Anzeige derselben Daten (R6):
   PlaylistMarkers(mediaId, playlists, memberships)
      → TrackListPanel / MediaListPanel (Bild, Video, Text)
      → je Playlist mit Mitgliedschaft ein Farbpunkt, Favoriten = Herz

Quellen:
   currentMediumId  = Audio: playerState.currentTrackId ?: erster Track
                      Bild/Video: sichtbare Pager-Seite · Text: textIndex
   memberships      = Map<playlistId, Set<mediaId>>
                      Seed beim Start: AssignmentStore.allMemberships()
                      Persistenz: SharedPrefs "members_<id>" (Favoriten: Alt-Key)
   playlists        = PlaylistRepository (DataStore JSON)
                      folderPath pro Playlist ÄNDERBAR (setFolderPath, Manager-UI)
   Löschen          = deletePlaylist räumt auch members_<id> + memberships auf
```

---

## 3. Diagnose — warum es bisher nur teilweise ging

| # | Symptom | Ursache | Status |
|---|---|---|---|
| **P1** | „Anclicken funktioniert nicht" (Audio) | `currentMediumId` war für Audio = **nur der spielende Track** → null, solange nichts läuft → Tap ohne Wirkung | ✅ behoben (Fallback auf ersten Track, R4) |
| **P2** | „nur eine Datei pro Playlist" (gefühlt) | Folge aus P1: nur der eine spielende Track hatte eine gültige ID; alle anderen ließen sich per Herz gar nicht anfassen | ✅ mit P1 behoben; Mehrere gehen über Markierungsmodus |
| **P3** | „im Dateiexplorer nicht mit Inhalt sichtbar" | Default war nur Verknüpfung (app-intern) → keine Datei im Ordner | ✅ Default auf **m3u** umgestellt (R4) |
| **P4** | Zuweisung weg nach Neustart | `memberships` lag nur im Speicher | ✅ behoben (R6): AssignmentStore persistiert jede Playlist; Seed via allMemberships() |
| **P5** | FM zeigt Playlist-Ordner nicht mit Dateien | File-Manager listete keine einzelnen Dateien | ✅ behoben (R6): Vollmanager listet Dateien+Ordner (FsEntry) |

---

## 4. Zwei-Ebenen-Modell der Zuweisung (wichtig zu verstehen)

Eine Zuweisung hat **zwei getrennte Ebenen**, die man nicht verwechseln darf:

1. **Referenz-Ebene (App-intern):** `memberships` + `AssignmentStore`. Steuert nur, ob das **Icon gefüllt** ist und die Aura leuchtet. Kostet keine Datei.
2. **Datei-Ebene (Dateisystem):** `AssignmentExecutor` legt **echte Dateien** an — Kopie und/oder m3u-Eintrag im Playlist-Ordner. **Nur diese Ebene ist im Dateiexplorer sichtbar.**

→ „Im Explorer mit Inhalt sehen" verlangt zwingend die Datei-Ebene, d. h. **Kopieren oder m3u aktiv**. Reine Verknüpfung ist absichtlich unsichtbar (spart Speicher), erfüllt aber „Playlist = Ordner mit Inhalt" nicht.

---

## 5. Entschieden

**P3 — Standard-Zuweisungsaktion: `m3u-Eintrag`** (Entscheidung 16.07., R4). Default umgestellt: `actionM3u=true`, `actionReference=false`. Jede Zuweisung schreibt einen Eintrag in eine `.m3u`-Datei im Playlist-Ordner. ⚠ **Aber:** der Dateiname ist aktuell hartcodiert `Favoriten.m3u` für ALLE Playlists (Fehler Z2, Abschnitt 7b) — soll `<Playlistname>.m3u` werden. Originale bleiben am Ort; Kopieren bleibt zuschaltbar.

---

## 6. Nächste Schritte für das Playlist-System

1. ✅ P1–P5 alle behoben (Stand R6). One-Click für alle vier Medienarten, m3u-Default, Persistenz, Dateiliste im FM.
2. **Bestehende Datei-Ebene beim Ordnerwechsel:** `setFolderPath` ändert nur das ZIEL künftiger Zuweisungen — bereits kopierte Dateien/m3u im alten Ordner bleiben liegen (bewusst; Umzug wäre eine eigene Operation).
3. → Der große offene Punkt „differenziertes Zuordnen" ist in Abschnitt 7 aufgearbeitet.
4. Später (Room, Roadmap #8): AssignmentStore durch echten Index mit Selbstheilungs-Scan ersetzen — API ist schon passend geformt (membersOf/setMembership/allMemberships).

---

## 7. Logik-Review „differenziertes Zuordnen" (R7, Nutzer-Auftrag 18.07.)

### 7a. Wie „Track zu Playlist" heute WIRKLICH läuft (code-genau)

```
Playlist-Icon getippt  →  MainScreen entscheidet:
   selectMode?          → assignSelectionTo(pl)   (alle MARKIERTEN Medien)
   confirmBeforeAssign? → nur Sprung in die Einstellungen (weist NICHT zu)
   sonst                → toggleAssignment(currentMediumId, pl)

currentMediumId (Audio) = SPIELENDER Track  ?:  erster Track der Liste
   → man weist IMMER den spielenden/ersten Track zu, NICHT den, den man
     gerade in der Liste ansieht.

toggleAssignment(id, pl):
   (1) memberships[pl.id] umschalten      → Icon/Marker füllt sich SOFORT
   (2) AssignmentStore.setMembership(...)  → persistiert
   (3) launch { AssignmentExecutor.assign(media, settings.value, File(pl.folderPath)) }
        → nutzt die GLOBALEN Aktionen actionCopy/actionM3u/actionReference
        → Rückgabewert (Fehlermeldung!) wird IGNORIERT
```

### 7b. Schwachstellen (warum es sich „nicht richtig" anfühlt)

| # | Problem | Wirkung für dich |
|---|---|---|
| **Z1** | **Keine Aktion pro Playlist.** Alle Playlists nutzen dieselben globalen Aktionen. | „Favoriten kopiert, Später-Prüfen merkt nur" geht nicht — alles gleich. (= Entscheidung #9, noch nicht gebaut.) |
| **Z2** | **m3u-Dateiname hartcodiert `Favoriten.m3u`** (`AssignmentExecutor.M3U_NAME`). Jeder Playlist-Ordner bekommt eine Datei namens *Favoriten.m3u* — auch „Rock". | Alle Playlists heißen im Ordner gleich; nicht unterscheidbar. (Doku Abschnitt 5 behauptet fälschlich `<Ordner>.m3u`.) |
| **Z3** | **Nur das „aktuelle" Medium wird zugewiesen**, nicht das in der Liste angesehene. | In der Trackliste einen BESTIMMTEN Titel zuweisen geht nur über Markieren (1 s halten) — kein direkter „diesen Titel zu Playlist X". |
| **Z4** | **Zwei Ebenen laufen auseinander.** Entfernen löscht Referenz + m3u-Eintrag, aber NICHT kopierte Dateien. Mit „Playlist liest Ordner frisch" (Entsch. #5) zeigt der Ordner die Kopie weiter. | Marker sagt „nicht zugeordnet", Datei liegt aber noch im Ordner — Widerspruch. |
| **Z5** | **Fehler werden verschluckt.** `assign()` gibt eine Fehlermeldung zurück (z. B. „Ordner nicht anlegbar"), der Aufrufer ignoriert sie. | Icon füllt sich (Referenz gesetzt), aber im Ordner passiert nichts — ohne Hinweis. |
| **Z6** | **`confirmBeforeAssign` blockiert nur.** Ist es an, springt der Tap in die Einstellungen, statt eine Auswahl anzubieten. | Umständlich; passt nicht zum gewünschten Erst-Popup (#9). |

### 7c. Was Sinn macht (Zielbild) — mit Nutzer-Entscheidungen 18.07.

- **Aktion pro Playlist (Entscheidung #9, bestätigt).** Jede Playlist hat ihre eigene Ablage-Art (Kopie / m3u-Merkliste / nur Verknüpfung). **Einstellbar je Playlist im Playlist-Manager (Einstellungen).** `assign()` nutzt DIESE statt der globalen. Beim ersten Zuweisen ohne gesetzte Art → Popup als Schnellweg; global nur Fallback. Ersetzt die alte `confirmBeforeAssign`-Umleitung (Z6).
- **m3u pro Playlist benannt:** `<Playlistname>.m3u` (Playlist an den Executor durchreichen).
- **Direktes Zuweisen eines bestimmten Titels: Variante C (Nutzer-Entscheid).** KEIN neues Zeilen-Element. Weg bleibt: Titel **markieren** (1 s halten) → Playlist-Icon tippen → dieser Titel wird zugewiesen (Auswahl bleibt für Mehrfachzuweisung). Aufgabe: diesen Weg **zuverlässig** machen (Marker-Feedback, klare Rückmeldung). Der Einzel-Tap ohne Markierung weist weiterhin das aktuelle/spielende Medium zu.
- **Ergebnis sichtbar:** Erfolg/Fehler von `assign()` als kurze Einblendung (Toast). ✅ bestätigt.
- **Entfernen (Entscheidung 18.07.):** Ist der Titel eine **Kopie**, fragt beim Entfernen ein **Popup** „Kopie wirklich löschen?". Existiert der erwartete (alte) Ordner NICHT mehr, erscheint stattdessen eine Meldung, dass die Datei in den **Downloads-Ordner** verschoben würde (sicherer Auffangort statt Datenverlust).

## 8. Markieren & Auswahl — zwei getrennte Modi + Fehlerquellen (R10)

### 8a. Die zwei Modi (Nutzer-Modell, verbindlich)
```
LISTENMODUS   = eine Liste ist offen (Ebene ≥ 1: Track-/Bild-/Video-/Textliste)
                UND Einträge sind markiert
      → Playlist-Icon-Tap weist ALLE MARKIERTEN zu (auch nicht gespielte).
        Markieren = Zeile lange drücken (~0,5 s, mit Vibration).

NEUTRALMODUS  = Einzelansicht (Ebene 0) ODER nichts markiert
      → Playlist-Icon-Tap weist NUR das AKTUELLE Medium zu
        (spielender Track / gezeigtes Bild/Video/Text) — „so als wäre es
        schon markiert". Eine noch offene Auswahl aus einer geschlossenen
        Liste wird hier IGNORIERT (Level-Gate `selectMode && ui.level >= 1`).
```

### 8b. Detektor (MarkableRow)
`combinedClickable(onClick, onLongClick)` — der Compose-Standard, der Tippen/
Langdruck **sauber mit dem Listen-Scrollen abstimmt**. Tippen = spielen/auswählen,
Langdruck (~0,5 s System-Timeout, passt zum 0,5-s-Wunsch) = markieren + Haptik.

### 8c. Fehlerquellen — geprüft & Status
| # | Möglicher Fehler | Ursache früher | Status |
|---|---|---|---|
| **M1** | Markieren bricht ab / unzuverlässig | eigener Halte-Timer konkurrierte in der scroll­baren Liste mit dem Scrollen — jede Mini-Bewegung brach ab | ✅ R10: `combinedClickable` (koordiniert mit Scroll) |
| **M2** | Nur 1 von mehreren Markierten wird zugewiesen | pro-Stück-Schleife, einzelne konnten übersprungen werden | ✅ R9: `performAssignAddMany` (alle, 1 Toast) |
| **M3** | Icon-Tap wirkt nicht (bes. Video) | `currentMediumId` leer bei stalem Pager-Index | ✅ R9: Index geklemmt + Fallback |
| **M4** | Neutralmodus nutzt alte Auswahl | kein Level-Gate | ✅ R10: `selectMode && ui.level >= 1` |
| **M5** | Zuweisen blockiert | `confirmBeforeAssign`-Umleitung | ✅ R9: entfernt (Erst-Popup ersetzt sie) |
| **M6** | Playlists im Ordner ununterscheidbar | m3u hieß immer `Favoriten.m3u` | ✅ R8: `<Playlistname>.m3u` |
| **M7** | Fehler unsichtbar | assign()-Rückgabe ignoriert | ✅ R9: Toast + Laufzeit-Log |
| **M8** | Ablage-Art unklar | global statt pro Playlist | ✅ R8: pro Playlist + Erst-Popup |
| **M9** | **Bild/Video: Toast aber falsches/kein Medium** — es wurde IMMER der zuerst gesehene (Audio-)Titel zugewiesen | Der Tap-Handler lag in `pointerInput(playlist.id)` (stabiler Key) → er fror den `onTap` samt `currentMediumId` beim ERSTEN Anzeigen ein und aktualisierte nie | ✅ R12: `rememberUpdatedState(onTap/onHold/onMove)` in FloatingPlaylistIcon → immer das aktuelle Medium |

**Noch offen (bewusst):** Verliert man die Ring-Fortschrittsanzeige beim Halten (M1-Fix) — dafür Vibration + Ripple als Rückmeldung. Bei Bedarf später ein eigener Ring wieder ergänzbar.

---

### 7d. Ausbau-Reihenfolge (Stand R8)

1. **Z2 ✅** m3u-Name = `<Playlistname>.m3u` (`m3uNameFor`, an Executor durchgereicht).
2. **Z5 ✅** `assign()`-Ergebnis → Toast (`_toast`-Flow, „Zugewiesen"/„Zuweisung fehlgeschlagen").
3. **Z1 + #9 ✅** Feld `Playlist.action` (-1 nicht gesetzt / 0 Kopie / 1 m3u / 2 Verknüpfung). Einstellbar pro Playlist im Playlist-Manager (Chips). Erst-Zuweisung ohne gesetzte Art → Popup (`pendingAssign` → `choosePendingAction`). `performAssignAdd` nutzt die Playlist-Aktion. Favoriten-Playlist default m3u (kein Popup am Herz). Alte `confirmBeforeAssign`-Umleitung wird durch das Popup ersetzt (Setting bleibt vorerst, greift nur wenn Aktion schon gesetzt — später ganz entfernen).
4. **Z3 (Variante C):** Markieren→Icon läuft über denselben `performAssignAdd`-Weg + Popup. Zuverlässigkeit am Gerät prüfen.
5. **Z4/#5 — NÄCHSTE EINHEIT (noch offen):** Entfernen einer **Kopie** → Popup „Kopie wirklich löschen?"; fehlt der Ordner → „nach Downloads verschoben". Plumbing steht schon (`unassign(..., deleteCopy)`, `copyExists`), UI-Popup + Downloads-Auffang fehlen noch. Aktuell entfernt `performAssignRemove` nur Referenz + m3u-Eintrag (Kopien bleiben).
6. Später Room (Selbstheilungs-Scan) — dann verschwindet Z4 strukturell.
