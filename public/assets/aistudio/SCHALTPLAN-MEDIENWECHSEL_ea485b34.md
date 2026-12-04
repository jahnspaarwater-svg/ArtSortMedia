# Schaltplan — Medienwechsel (Kontextwechsel Audio · Bild · Video · Text)
*Vertiefung zu `SCHALTPLAN.md`. Thema: ALLE Wege, auf denen die App zwischen den vier Medienkontexten wechselt. Abgegrenzt von `SCHALTPLAN-GESTEN.md`: dort steht, WIE Eingaben erkannt werden (Detektoren); hier steht, WOHIN sie schalten. **Dieser Plan ist der aktuelle Code in lesbarer Form — Zeile für Zeile gegen den Code geprüft am 17.07.2026 (R6, inkl. Blockaden-Fixes B1–B3).***

← zurück zu `SCHALTPLAN.md` (Verteiler, Abschnitt 0)

---

## 1. Zentraler Schalter

Alle Wege führen durch **einen** Punkt:

```
VM.switchContext(kind):                             [MainViewModel]
   wenn kind==VIDEO && pauseMusicInVideo → playerController.pause()
   uiState = copy(mediaContext = kind, level = 0)   ← Wechsel schließt Panels

Guards in MainScreen:
   goImages / goVideos / goTexts  → nur wenn Zielliste nicht leer
   goAudio                        → immer möglich
```

---

## 2. Ist-Zustand: alle Eingänge (verifiziert gegen Code)

> **R8-Regel (Konflikt-Fix):** **KEIN Inhalts-Wisch öffnet die Trackliste.** Die Trackliste kommt AUSSCHLIESSLICH über den Hochzieh-Wisch der unteren Leiste (`openAudioList`). Damit kollidiert nichts mehr mit den Rand→Text-Streifen.
> Deshalb wurde `goAudio` aus allen Inhalts-Wischen entfernt: Bild-Vertikal → Videos, Video-Horizontal → Bilder, Text-Ausgang → Bilder. NowPlaying erreicht man weiter über die Trackliste (Track-Icon) bzw. den Umschalter.
>
> **Verbindliche Rand-vs.-Mitte-Regel:** Bildschirm-RAND (schmaler Streifen, senkrecht) = Text. MITTE = Medien blättern/wechseln. UNTERE LEISTE = Audio. Diese drei Zonen überschneiden sich nicht.

### 2a. Aus AUDIO heraus (NowPlaying.kt)
```
Detektor: awaitEachGesture, Achsen-Sperre nach 18 px, Distanz ODER Fling ≥ 900,
          2. Finger bricht ab, Start in unterster 20 %-Zone zeigt NUR Leisten.

  horizontal nach LINKS  (dx<0) → goImages   (Bilder)
  horizontal nach RECHTS (dx>0) → goTexts, Fallback goImages wenn keine Texte  [B2-Fix]
  vertikal   (beide Richtungen) → goVideos   (Videos)
```

### 2b. Aus BILD heraus (ImageViewer.kt)
```
  Wisch ↑ (Fläche, quer zur Blätter-Achse) → goVideos
  Wisch ↓                                  → goAudio
  Wisch ← / →                              → Bilder blättern MIT UMLAUF (mediaLoop) —
                                             Pager-Eigenscroll ist AUS, Blättern läuft
                                             über eigenen Detektor (wie beim Video);
                                             nur so kann letztes→erstes Bild wrappen
  (bei Zoom konsumiert transformable alles → weder Blättern noch Wechsel)
```

### 2c. Aus VIDEO heraus (VideoViewer.kt, nur MITTELFELD 55 %×60 %)
```
  1-Finger ← → goImages        1-Finger → → goAudio
  (vertikal = Video blättern; 2 Finger = Zoom, wird durchgereicht)
```

### 2d. Aus TEXT heraus (TextViewer.kt)
```
  horizontal ← auf Lesefläche → goImages      [B1-Fix: garantierter Ausgang]
  horizontal → auf Lesefläche → goAudio       [B1-Fix]
  Rand-Wisch ↑↓ am Listenende NUR wenn !loop  → goImages / goAudio  (Alt-Pfad)
  Im EDITIER-Modus: ALLE Wechsel-/Blätter-Gesten AUS (B3-Fix — schützt Ungespeichertes)
```

### 2e. Kontextfreie Eingänge (überall)
```
  FloatingModeSwitcher (4 Icons)  → direkter Sprung, siehe Abschnitt 3
  ContextSwitcher-Buttons         → Setting showContextButtons (Default AUS);
                                    seit B2-Fix mit ALLEN 4 Modi inkl. Text
```

### 2f. Globale Text-Randstreifen (JEDER Modus außer Text — aus Einheit B vorgezogen)
```
  TextEdgeStrip (MainScreen.kt): 28 dp breit, HALBE Bildschirmhöhe, mittig
  am linken UND rechten Rand (CenterStart/CenterEnd) — „Mitte des Randes".

  ↑ oder ↓ ziehen (> Schwelle)  → goTexts  (Textmodus öffnen)

  Aktiv wenn: Ebene 0 · Kontext != TEXT · Texte vorhanden · kein Zoom ·
              keine Settings / kein Musik-Editor.
  Konsumiert NUR vertikale Drags → horizontales Bild-Blättern, das am Rand
  startet, läuft ungestört durch. Ecken bleiben frei (System-Gesten, Leisten).
  Im TEXT-Modus selbst blättern die Streifen Texte (TextViewer, Abschnitt 2d).
  Überlappung rechts mit Playlist-Icons: Icons liegen DARÜBER (bewusst, Nutzer-Entscheid).
```

---

## 3. FloatingModeSwitcher (Verschaltung)

```
FloatingModeSwitcher (FloatingModeSwitcher.kt)
   Sichtbarkeit: settings.showMediaSwitcherBar (Default AUS)
                 && !zoomed && ui.level < 2 && kein Settings/MusicEditor
   Position:     CenterStart + Drag-Offset (rememberSaveable)
                 ⚠ NICHT über App-Neustarts persistiert (anders als Playlist-Icons) — offen
   Ebene:        im Box-Stack NACH FloatingPlaylistBar gerendert → liegt DARÜBER
   Icons:        Audio/Bild/Video/Text; enabled nur bei vorhandenen Medien;
                 Tap → VM.switchContext(kind)
```

---

## 4. Blockaden-Protokoll (Prüfung 17.07.)

| # | Blockade | Ursache | Status |
|---|---|---|---|
| **B1** | **Text war eine Sackgasse:** kein Wisch-Ausgang, wenn mediaLoop an (Default!) — der vertikale Ausgang feuert nur am Listenende ohne Loop | Loop schluckt den einzigen Ausgang | ✅ behoben: horizontaler Wisch auf Lesefläche = garantierter Ausgang (←Bilder / →Audio) |
| **B2** | **Text hatte fast keinen Eingang:** kein Wisch führte hin; ContextSwitcher-Buttons kannten Text nicht; einziger Weg war der standardmäßig VERSTECKTE FloatingModeSwitcher | Text-Modus später nachgerüstet, Eingänge vergessen | ✅ behoben: Audio-Wisch nach rechts → Text (Fallback Bilder); ContextSwitcher hat 4. Button |
| **B3** | **Blättern während des Editierens:** Rand-Strips blieben aktiv → Textwechsel warf ungespeicherte Änderungen weg | Strips nicht an editing gekoppelt | ✅ behoben: im Editier-Modus sind Rand-Strips UND Horizontal-Ausgang deaktiviert |

**Kein Ausgang existiert aus:** Zoom (gewollt: erst rauszoomen), Ebene 2 / Editoren (gewollt: erst schließen — Switcher dort bewusst ausgeblendet).

---

## 5. Ziel-Modell Einheit B („einheitliche Fläche", Nutzer-Entscheid 17.07.)

Ersetzt das „ein Kontext aktiv"-Modell durch Bildschirmregionen; Audio läuft immer als Hintergrund:

| Region + Geste | Wirkung |
|---|---|
| MITTE ← / → | zwischen **Bildern** blättern (mit Loop) |
| MITTE ↑ / ↓ | zwischen **Videos** blättern (mit Loop) |
| RAND ↑ / ↓ | **Text-Overlay** einblenden + zwischen Texten blättern |
| RAND → MITTE | Text-Overlay schließen |
| Untere Leiste ← / → | zwischen **Musiktiteln** (existiert schon) |
| Leiste hochziehen | Trackliste → Dateimanager — **aus jedem Modus** |

Konsequenzen: die Wisch-Eingänge aus Abschnitt 2 entfallen größtenteils (Wisch = Blättern statt Kontextwechsel); FloatingModeSwitcher bleibt als Direkt-Sprung. Detektor-Fragen → `SCHALTPLAN-GESTEN.md`. **Bei Baubeginn: Abschnitt 2 ERSETZEN, nicht ergänzen.**

**Bereits aus B vorgezogen (17.07.):** Bilder-Loop (2b) und die globalen Text-Randstreifen (2f) — zwei Bausteine des Zielmodells sind damit schon live.

---

## 6. Offene Punkte

1. **Einheit B bauen** (Task #13) — Abschnitt 5 ist die Bau-Spezifikation.
2. FloatingModeSwitcher-Position persistieren (analog Playlist-Icons, DataStore).
3. Nach B: prüfen, ob B1/B2-Übergangslösungen (horizontale Text-Ausgänge, Audio-rechts→Text) im neuen Modell aufgehen oder entfernt werden.
