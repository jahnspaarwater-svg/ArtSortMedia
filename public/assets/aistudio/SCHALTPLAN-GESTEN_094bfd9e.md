# Schaltplan — Gesten & Swipes (Erkennung)
*Vertiefung zu `SCHALTPLAN.md`. Thema: WIE Eingaben technisch erkannt werden (Detektoren pro Bauteil). WOHIN sie schalten steht in `SCHALTPLAN-MEDIENWECHSEL.md` (Kontexte) und `SCHALTPLAN-EBENEN.md` (Leisten/Ebenen). Code als lesbarer Plan, gegen den Code geprüft am 18.07.2026 (R7).*

← zurück zu `SCHALTPLAN.md` (Verteiler, Abschnitt 0)

---

## 1. Detektoren pro Bauteil (Ist-Zustand, verifiziert)

| Bauteil | Detektor(en) | Kernlogik |
|---|---|---|
| **BarSurface** (PlayerBar) | `detectDragGestures` + `VelocityTracker`, gekeyt nach `swipeThreshold` | hoch/runter (+ links/rechts bei Musik): Distanz ODER Fling; Buttons/Seekbar koexistieren |
| **NowPlaying** (Audio-Ebene 0) | (a) `detectTapGestures` Tap + `onPress`-2s-Halt · (b) `awaitEachGesture` Wisch | 18 px Achsen-Sperre, Distanz ODER Fling 900, 2. Finger bricht ab, unterste 20 % = nur Leisten zeigen |
| **ImageViewer** | `HorizontalPager(userScrollEnabled=false)` + `detectHorizontalDragGestures` (Blättern MIT Loop) + `detectVerticalDragGestures` (Kontext) + je Seite `detectTapGestures` + `transformable(canPan= scale>1.03)` | horizontales Blättern läuft über EIGENEN Detektor (nicht Pager-Scroll) → Umlauf möglich; Pinch nur bei Zoom |
| **VideoViewer** | `VerticalPager(userScrollEnabled=false)` + **zentrales Feld** (55 %×60 %) `awaitEachGesture` + `detectTapGestures` (Tap + 2s-Halt) + je Seite `transformable` | 1 Finger = Blättern/Kontext, 2 Finger = Zoom (durchgereicht); nur Mittelfeld blättert |
| **TextViewer** | Rand-Strips (28 dp) `detectVerticalDragGestures` (Text blättern) + Lesefläche `detectHorizontalDragGestures` (Ausgang, aus wenn editing) + `detectTapGestures` (Tap + 2s-Halt→Editor) | im Editier-Modus sind Blätter-/Ausgangs-Gesten AUS |
| **TextEdgeStrip** (MainScreen, global) | Box 40 dp × 60 % Höhe, li+re Mitte, EIN `awaitEachGesture` (kombiniert) | drei Gesten aus einem Handler: **1 Finger ↑/↓** → Textmodus (`onEnterText`); **2 Finger vertikal spreizen** (>60 px auseinander) → Textliste (`onOpenList` = `openTextList`); **1 Finger Rand→Mitte** → Zurück-Ersatz (`onEdgeInward`). Nur bei aktiver Geste konsumiert; optional `systemGestureExclusion()` wenn Zurück-Block an |
| **MarkableRow** (Listen) | `detectTapGestures` Tap + `onPress`-Halt mit Fortschrittsring | Tap = spielen/auswählen, Halten `holdMs` = markieren |
| **FloatingPlaylistIcon** | `detectDragGestures` + Halte-Job | Tap = zuweisen, Ziehen = verschieben, ~1,6 s = Menü |

**Prinzip nach R5–R7:** Konkurrierende Detektoren wurden dort, wo sie hakten, durch
**einen** `awaitEachGesture`-Handler mit früher Achsen-Sperre ersetzt (NowPlaying, Video-
Mittelfeld). Pager blättern nicht mehr selbst (Bild/Video), damit Umlauf + saubere
Achsen-Trennung möglich sind.

---

## 2. Gesten-Inventar (kompakt — Details in MEDIENWECHSEL/EBENEN)

| Ort | Geste | Wirkung |
|---|---|---|
| Leiste unten | hoch | Ebene tiefer (Audio: Trackliste→FM; visuell: openAudioList) |
| Leiste unten (Audio, Eb. 0) | runter | Musik-Editor |
| Leiste unten | links/rechts | Track prev/next (Loop) |
| Leiste oben (Bild/Video/Text) | hoch/runter | Ebene wechseln (Liste ↔ Editor) |
| Content Bild | ←/→ · ↑ · ↓ | Bild blättern (Loop) · →Video · →Trackliste |
| Content Video (Mitte) | ↑/↓ · ←/→ · 2 Finger | Video blättern (Loop) · →Bild/Trackliste · Zoom |
| Content Text | Rand ↑/↓ · Fläche ←/→ · 2s-Halt | Text blättern · verlassen · Vollbild-Editor |
| Rand (jeder Modus) | 1 Finger ↑/↓ | Textmodus (Viewer) öffnen (TextEdgeStrip) |
| Rand (jeder Modus) | 2 Finger spreizen (Mitte→↑ + ↓) | Textdokument-Liste öffnen (`openTextList`) — Schalter „Text-Liste per Zwei-Finger-Rand-Geste" |
| Rand-Streifen (Zurück-Block an) | Rand→Mitte | 1. Wisch = Textliste, 2. Wisch = Editor; ersetzt System-Zurück (`systemGestureExclusion`, Zonen-Kompromiss) |
| Content (Bild/Video) | 2 Finger | Pinch-Zoom |
| Content (alle) | Tap · 2s-Mitte-Halt | Leisten ein/aus · Editor |
| Trackliste | Tap Zeile · Tap Icon · 1s-Halt | spielen · NowPlaying öffnen · markieren |

---

## 3. Diagnose-Historie G1–G7 (aufgelöst)

| # | Ursprüngliches Problem | Lösung | Status |
|---|---|---|---|
| G1 | Audio-Wische unzuverlässig (Tap/Drag getrennt) | NowPlaying auf `awaitEachGesture` (ein Handler, Achsen-Sperre) | ✅ |
| G2 | Kontextwechsel Bild (↑/↓) griff selten | Pager blättert nicht selbst; eigener Vertikal-Detektor + Velocity + Key | ✅ |
| G3 | Kontextwechsel Video (←/→) selten | zentrales `awaitEachGesture`-Feld, Achsenvergleich | ✅ |
| G4 | Leisten-Swipe brauchte großen Weg | BarSurface: Distanz ODER Fling (VelocityTracker) | ✅ |
| G5 | Schnelle Flicks ohne Wirkung | Velocity überall ausgewertet | ✅ |
| G6 | Diagonale mehrdeutig | frühe Achsen-Sperre nach 18 px Slop | ✅ |
| G7 | `swipeThreshold` wirkte verzögert | alle Detektoren nach `swipeThreshold` gekeyt | ✅ |

*Historik-Hinweis:* Der frühere zentrale Helper `swipeGestures`/`SwipeDetector.kt`
(awaitEachGesture) hatte einmal das Leisten-Swipen blockiert → BarSurface nutzt bewusst
wieder `detectDragGestures`+Velocity. `SwipeDetector.kt` ist ungenutzt.

---

## 4. Fallstricke & Regel für neue Gesten

- **Zwei-Finger vs. Ein-Finger:** in Zoom-Flächen IMMER die Fingeranzahl prüfen (Video-Mittelfeld macht das via `event.changes.count{pressed}`).
- **Konsumieren:** ein Detektor, der blättert/wechselt, muss `change.consume()` — sonst reicht die Geste an darunterliegende Flächen durch.
- **Ränder freilassen:** Content-Gesten nie ganz am Bildschirmrand starten (System-Gesten); Text-Strips sind bewusst nur halbe Höhe/schmal.
- **Editier-Schutz:** in Editiermodi Blätter-/Wechsel-Gesten deaktivieren (Text macht das über `editing`).
- **Neue Geste?** Zuerst HIER (Detektor) + im passenden Ziel-Plan (MEDIENWECHSEL/EBENEN) eintragen, Konflikt gegen Tabelle 1 prüfen.
- Bekannte Überlagerung: rechter Text-/Global-Randstreifen ↔ Floating-Playlist-Icons (CenterEnd) — per Nutzer-Entscheid akzeptiert.
- **System-Zurück-Block (R14):** `Modifier.systemGestureExclusion()` reserviert NUR die Streifen-Fläche vom System-Zurück. Android begrenzt die Ausschluss-Fläche auf ~200 dp je Rand — daher „Zonen-Kompromiss" (vom Nutzer bestätigt). Außerhalb der Streifen bleibt System-Zurück aktiv.
- **Zwei-Finger-Spreiz (R14):** im kombinierten Handler wird bei ≥2 Fingern die vertikale Spreizung (`maxY−minY`) gegen den Startwert gemessen; >60 px löst die Textliste aus. Einzelfinger-Zweige bleiben unberührt, damit der vertikale „Textmodus"-Wisch weiter funktioniert.

---

## 5. Teststrategie (auf dem Gerät)

Pro Bauteil: langsamer Wisch vs. schneller Flick · kurzer vs. langer Weg · diagonal · an Bildschirmrändern · Pinch stört Blättern nicht · Buttons/Seekbar bleiben tippbar · `swipeThreshold` wirkt sofort · im Editiermodus lösen Blätter-Gesten NICHTS aus.
