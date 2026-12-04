# Schaltplan — Editoren (Bild · Video · Musik · Text)
*Vertiefung zu `SCHALTPLAN.md`. Thema: die vier Editier-Werkzeuge, alle mit „nie das Original anfassen"-Prinzip (Kopie speichern), off-Main. Code als lesbarer Plan, geprüft am 18.07.2026 (R7).*

← zurück zu `SCHALTPLAN.md` (Verteiler, Abschnitt 0)

---

## 1. Wo die Editoren sitzen

```
BILD / VIDEO: Ebene 2 im jeweiligen Kontext = EditModePanel.kt
              geöffnet durch Top-Bar weiter zur Mitte ziehen ODER 2 s Mitte halten
TEXT:         Ebene 2 = TextEditorPanel (2 s auf Lesefläche halten) + Inline-Stift
MUSIK:        MusicEditorPanel (eigenes Overlay), Musikleiste bei Ebene 0 nach unten
              wischen ODER 2 s Mitte halten
```

Gemeinsames Prinzip: **Speichern schreibt IMMER eine neue Datei neben das Original.**

---

## 2. Bild-Editor (EditModePanel, kind != VIDEO)

```
UI: Live-Vorschau (ColorFilter.colorMatrix + graphicsLayer rotationZ) —
    Karussell: Drehen (90°-Schritte) · Filter (None/Grau/Sepia/Invert) · Helligkeit (0.4–1.6)
Speichern → VM.saveEditedImage(media, rotationDeg, filter, brightness):
    BitmapFactory.decodeFile → Matrix.postRotate → Canvas + ColorMatrixColorFilter
    → neue JPG neben dem Original → loadFolder neu → level=0
    (previewMatrix in der UI == Render-Matrix im VM: konsistent halten!)
```

## 3. Video-Editor (EditModePanel, kind == VIDEO)

```
UI: RangeSlider über die Dauer (MediaMetadataRetriever, off-Main) → Trim-Bereich
Speichern → VM.trimMedia(media, startMs, endMs):
    MediaItem.ClippingConfiguration(start,end) → EditedMediaItem
    → Media3 Transformer.start(edited, "<titel>_trimN.mp4")
    → Listener.onCompleted: isSavingEdit=false, level=0, Ordner neu laden
    → onError: nur isSavingEdit=false
```

## 4. Musik-Editor (MusicEditorPanel)

```
UI: RangeSlider über die Track-Dauer → Trim
Speichern → VM.trimMedia(...) mit ext "m4a" (gleiche Transformer-Logik wie Video)
Schließen: onClose
```

## 5. Text-Editor (TextEditorPanel, TextViewer.kt)

```
Vollbild-Editfeld, geladen via readText, gespeichert via saveText (überschreibt DIE Datei —
einzige Ausnahme vom „Kopie"-Prinzip: Text-Bearbeitung IST die Datei).
Zusätzlich Inline-Stift im Leser. Während des Editierens sind Blätter-/Wechsel-Gesten AUS (B3).
```

---

## 6. Hotspots / Fallstricke

| Punkt | Achtung |
|---|---|
| Vorschau ≠ Ergebnis | Bild: `previewMatrix` (UI) und die VM-Render-Matrix müssen dieselbe Formel haben |
| Transformer-Lebenszyklus | asynchron; UI-Zustand (`isSavingEdit`) nur im Listener zurücksetzen |
| Eindeutiger Dateiname | `_trimN` / Bild-Kopie: hochzählen bis Name frei (nie überschreiben) |
| Text speichert IN-PLACE | kein Undo — Editier-Gesten-Sperre (B3) verhindert versehentliches Verwerfen |
| Dauer-Ermittlung | MediaMetadataRetriever off-Main; 0 → Slider disabled |

## 7. Offen (Roadmap #5)
- Bild: Zuschneiden, Spiegeln, mehr Filter/Regler. Video: Vorschau beim Trimmen, Lautstärke.
- Gemeinsame Undo-Funktion.
