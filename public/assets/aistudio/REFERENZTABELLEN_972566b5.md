# Referenz — Entscheidungen, Einstellungen & Status
*Die EINE Nachschlage-Referenz (Entscheidungsregister + Einstellungs-Katalog + Status). Für „wie ist es verschaltet" siehe die Schaltpläne (`SCHALTPLAN.md`-Verteiler); für „was kommt als Nächstes" die `ROADMAP.md`. Stand: 18.07.2026 (R7).*

> **Nutzer-Doku im Obsidian-Vault** (`…\ObsidianLocalAiVault\anleitung mediaplaylistplayer.md`): entkoppelt — wird nur bei größeren Meilensteinen aktualisiert, KEIN Zeile-für-Zeile-Spiegel mehr (die „identisch"-Pflicht war die Ursache der Drift).

## Änderungslog (Kurzform — Details in ROADMAP)
- **R2–R4 (16.07.):** Doppeltipp-Zoom entfernt (Pinch-only); Playlist-Icon-Stack; Audio-Leiste permanent unten; „Vor Zuweisung bestätigen" leitet in Einstellungen; Sprachumschalter entfernt; Markierungsmodus (Listen); Musik-Seekbar + Lautstärke; Duplikat-Behandlung.
- **R5–R6 (17.07.):** Bilder-/Musik-Loop; Video-Fortschrittsbalken (⚠️11 ✅); Text 50 % transparent + Vollbild-Editor; Playlist-Marker in allen Listen; pro Playlist ein Ordner; **Vollmanager** (⚠️12 ✅) + „Alle Dateien"-Zugriff; Demo nach Downloads; Playlist-Mitgliedschaften persistiert (P4 ✅); globale Text-Randstreifen.
- **R7 (18.07.):** NowPlaying kein Hauptmodus mehr (nur per Track-Icon); „Richtung Audio" → Trackliste; Trackliste/Dateimanager aus jedem Modus per Hochziehen. Doku-Aufräumung (REFERENZ.md + ANLEITUNG.md gelöscht, hier zusammengeführt).

**Status-Legende:**
`✅` umgesetzt & wirkt · `🟡` gespeichert, Wirkung noch nicht (voll) verdrahtet · `⚠️` Konflikt/Unklarheit → Entscheidung nötig (Nummer verweist auf Erklärung unter der Tabelle) · `⬜` noch nicht gebaut

---

## 1. Architektur-Grundsatzentscheidungen

| # | Entscheidung | Festlegung | Status |
|---|---|---|---|
| A1 | Floating Buttons | In-App-Icons (kein System-Overlay) | ✅ |
| A2 | Speicherstrategie | File-API + App-Ordner jetzt; SAF später | ✅ (SAF ⬜) |
| A3 | UI-Toolkit | Jetpack Compose | ✅ |
| A4 | SDK | minSdk 31 / targetSdk 32 / compileSdk 35 | ✅ |
| A5 | Player | Media3/ExoPlayer | ✅ |
| A6 | Datenhaltung | Dateisystem = Wahrheit, DataStore = Index | ✅ |
| A7 | Konflikt-Wahrheit | Dateisystem gewinnt, Re-Scan gleicht ab | 🟡 (Re-Scan-Abgleich ⬜) |

---

## 2. Ebenen-Modell & 3. Gesten-Grammatik → in den Schaltplänen

Diese Tabellen wurden hierher NICHT dupliziert (waren dreifach gepflegt und driften sonst). Der aktuelle, code-nahe Stand steht in:
- **`SCHALTPLAN-EBENEN.md`** — Ebenen 0/1/2 je Kontext, Leisten-Steuerung, NowPlaying-per-Icon.
- **`SCHALTPLAN-GESTEN.md`** — welche Geste wo erkannt wird (Detektoren).
- **`SCHALTPLAN-MEDIENWECHSEL.md`** — wohin Wische schalten (Kontextwechsel, Randstreifen).

Kurz-Merksatz (R7): Leiste hoch → Trackliste → Dateimanager (jeder Modus). „Richtung Audio" wischen → Trackliste (nicht NowPlaying). NowPlaying nur per Track-Icon. Content: Mitte-Wisch blättert, Rand-Wisch (Mitte) → Text. 2 s Mitte → Editor.

---

## 4. Zuweisen / Markieren

| Zustand | Auslöser | Wirkung | Status |
|---|---|---|---|
| IDLE | Tap Track | abspielen | ✅ |
| IDLE | Tap Herz | Favorit zuweisen/entfernen (sofort) | ✅ |
| SELECT_MODE | Hold 1 s markiert, Tap toggelt, Icon-Tap weist alle zu | Zähler „X ausgewählt", überlebt Ordner-/Typwechsel, Zurück/Schließen beendet | ✅ (in Listen; Dateiexplorer ⬜) |

---

## 5. Zuweisungsaktionen (Spec §5)

| Aktion | Beim Zuweisen | Beim Entfernen | Status |
|---|---|---|---|
| Kopieren | Kopie in Ordner | Kopie bleibt | ✅ |
| m3u | Eintrag in `.m3u` | Eintrag entfernt | ✅ |
| Verknüpfung | app-interne Referenz | Referenz entfernt | ✅ |
| relativ halten | m3u-Pfade relativ | — | ✅ |
| Vor Zuweisung bestätigen | Popup mit Aktionswahl | — | 🟡 ⚠️4 |
| Duplikate | skip/überschreiben/beide | — | 🟡 ⚠️5 |

---

## 6. Playlists (Spec 5.0)

| Regel | Verhalten | Status |
|---|---|---|
| Playlist = Ordner | erstellt Ordner unter `Music/` | ✅ |
| Favoritenliste immer da | Bootstrap-Herz, unlöschbar | ✅ |
| Deaktivieren | ausblenden, Ordner bleibt | ✅ |
| Invariante „nie null" | Favoriten auto-reaktiviert | ✅ |
| Löschen (Nicht-Favorit) | nur Datensatz, Dateien bleiben | ✅ |
| Mehrere Floating-Icons | je Playlist ein Icon (Stack rechts, verschiebbar) | ✅ |

---

## 7. Einstellungen — Wirkung & Status

### 7.1 Darstellung
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Theme | dunkel | Hintergrund-/Flächenfarben | ✅ ⚠️7 |
| Akzentfarbe | orange | Primärfarbe app-weit | ✅ |
| Textgröße | 100 % | skaliert Tracklisten-Text | ✅ |
| Eckenrundung | 28 dp | Leisten/Panel-Rundung | 🟡 ⚠️8 |
| Animationen | an | Übergänge | 🟡 ⚠️8 |
| Vollbild | aus | Systemleisten ausblenden | 🟡 ⚠️8 |
| Bildschirm anlassen | aus | keepScreenOn-Flag | ✅ |

### 7.2 Player-Leisten
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Auto-Hide | 4 s | Zeit bis Ausblenden | ✅ |
| Deckkraft | 100 % | Transparenz aller Leisten | ✅ |
| Höhe | 100 % | Leistenhöhe | 🟡 ⚠️8 |
| Ziehgriff | an | Griff zeigen/verstecken | ✅ |
| Titelstreifen | an | Streifen zeigen/verstecken | ✅ |
| Streifen-Deckkraft | 65 % | Transparenz Streifen | ✅ |
| Streifen oben | an | Position rel. zur Leiste | 🟡 ⚠️8 |

### 7.3 Anzeige (Listen)
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Seitlicher Rand | 1 cm | Rand Track-/Medienlisten | ✅ |
| Künstlerzeile | an | zweite Zeile | ✅ |
| Dateiendung | aus | Endung in Listen | 🟡 ⚠️8 |
| Thumbnail-Größe | 52 dp | Vorschaugröße | 🟡 ⚠️8 |
| Thumbnail-Rundung | 10 dp | Rundung | 🟡 ⚠️8 |
| Medientyp-Buttons | aus | optionale Buttons | ✅ |
| Demo ausblenden | aus | Demo aus File-Manager | ✅ |

### 7.4 Audio-Wiedergabe
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Fortsetzen | aus | letzter Titel beim Start | 🟡 ⚠️9 |
| Standard-Shuffle | aus | Zufall-Vorgabe | 🟡 ⚠️9 |
| Standard-Wiederholung | aus | Repeat-Vorgabe | 🟡 ⚠️9 |
| Geschwindigkeit | 1,0× | sofort auf Player | ✅ |
| Auto-Scan | an | Bibliotheks-Scan | ✅ |
| Startordner | letzter | letzter/Demo | ✅ |

### 7.5 Playlists & Icons
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Icon-Größe | 52 dp | Herz-Größe sofort | ✅ |
| Icon-Beschriftung | aus | Textlabel | ✅ |
| Aura | an | Leuchten bei Wiedergabe | ✅ |
| Aura-Intensität | 45 % | Stärke | ✅ |
| Icon-Farbe | rot | Herz + Aura | ✅ |
| An Rand andocken | an | Icon-Snap | 🟡 ⚠️8 |

### 7.6 Zuweisung
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Kopieren | aus | s. Tab. 5 | ✅ |
| m3u | aus | s. Tab. 5 | ✅ |
| Verknüpfung | an | s. Tab. 5 | ✅ |
| Verschiebbar halten | an | m3u relativ | ✅ |
| Vor Zuweisung bestätigen | aus | leitet in Einstellungen statt Popup | ✅ |
| Duplikate | überspringen | skip/überschreiben/beide behalten | ✅ |

### 7.7 Gesten
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Wisch-Empfindlichkeit | 120 px | sofort | ✅ |
| Doppeltipp-Zoom | 2,5× | sofort | ✅ |
| Halten zum Markieren | **500 ms** (0,5 s) | für Markierungsmodus (Nutzer: doppelt so schnell) | ✅ |
| Halten zum Verschieben | 400 ms | Icon-Move | 🟡 ⚠️8 |
| Halten für Icon-Einstellungen | 2000 ms | Icon-Menü | 🟡 ⚠️8 |
| Randgesten schützen | an | Randschutz | 🟡 ⚠️8 |

### 7.8 Bildansicht
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Max. Zoom | 6× | sofort | ✅ |
| Hintergrund | schwarz | sofort | ✅ |
| An Enden umbrechen | aus | Loop | 🟡 ⚠️8 |

### 7.9 Diashow
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Intervall | 5 s | sofort | ✅ |
| Autostart | aus | beim Öffnen | ✅ |
| Wiederholen | an | Loop | 🟡 ⚠️8 |
| Zufall | aus | Reihenfolge | 🟡 ⚠️8 |

### 7.10 Video
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Stumm starten | aus | beim Betreten | ✅ |
| Standard-Loop | an | Loop-Vorgabe | ✅ |
| Musik bei Video pausieren | an | pausiert Musik | ✅ |
| Ende-Verhalten | Loop-Button in Leiste | Einstellung entfernt (Button reicht) | ✅ |
| Skalierung | einpassen | sofort (Resize-Mode) | ✅ |
| Fortschrittsbalken | Musik- UND Video-Leiste | ms-genaue Seekbar (Video zieht Position der aktiven Seite hoch) + Lautstärke | ✅ (⚠️11 gelöst) |

### 7.11 Dateimanager (Vollmanager ✅ ⚠️12 gelöst)
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Sortieren nach | Name | sofort (Neu-Scan) | ✅ |
| Absteigend | aus | sofort | ✅ |
| Versteckte Dateien | aus | sofort | ✅ |
| Rasteransicht | aus | Grid statt Liste | ✅ |
| Vor Löschen bestätigen | an | Dialog | ✅ |

Details (FsEntry, Operationen, Berechtigung, Teilen): `SCHALTPLAN-DATEIMANAGER.md`.

### 7.12 Sprache
| Einstellung | Verhalten | Status |
|---|---|---|
| App-Sprache | folgt System (DE/EN/ES) — kein Umschalter | ✅ |

### 7.13 Neuere Einstellungen (R5–R7) — Quelle der Wahrheit: `SCHALTPLAN-EINSTELLUNGEN.md` + `AppSettings`
| Einstellung | Default | Wirkung | Status |
|---|---|---|---|
| Beim Blättern umlaufen (mediaLoop) | an | Loop für Bild/Video/Text/Musik | ✅ |
| Audio-Thumbnail zeigen | an | NowPlaying-Vorschau | ✅ |
| Schwebender Medienwechsler | aus | Floating-Switcher einblenden | ✅ |
| Text-Hintergrund / -Deckkraft | Papier-Index 0 / **0,5** | Text-Panel + Bild/Video dahinter | ✅ |
| Bild/Video hinter Text behalten | **an** | Overlay-Hintergrund | ✅ |
| Pro Playlist: Ablage-Ordner | Music/&lt;Name&gt; | Ziel der Zuweisungen, im Manager änderbar | ✅ |

---

## 8. Editoren

| Editor | Öffnen | Werkzeuge | Status |
|---|---|---|---|
| Bild | Ebene 2 / 2 s Mitte | Drehen, Filter, Helligkeit | ✅ |
| Musik | Leiste runter / 2 s Mitte | Trimmen | ✅ |
| Video | Ebene 2 / 2 s Mitte | Trimmen | ✅ |
| Text | 2 s auf Lesefläche / Inline-Stift | Vollbild-Textbearbeitung (speichert in-place) | ✅ |
| Zuschneiden, mehr Filter, Undo | — | — | ⬜ |

Details: `SCHALTPLAN-EDITOREN.md`.

---

## 9. Berechtigungen (opt-in, Spec §9)

| Berechtigung | Schaltet frei | Fallback | Status |
|---|---|---|---|
| keine | Demo + alle UI | Basisbetrieb | ✅ |
| READ_EXTERNAL_STORAGE | Bibliotheks-Scan | manuelle Wahl | ✅ |
| MANAGE_EXTERNAL_STORAGE | Vollmanager (les/schreib gesamtes Storage) + Demo nach Downloads | app-eigener Speicher | ✅ |
| POST_NOTIFICATIONS | Hintergrund-Benachrichtigung | nur In-App | ⬜ |

---

# ⚠️ Offene Punkte — Reihenfolge der nächsten Einheiten

## Entschieden & umgesetzt (R2)
- **⚠️1 ✅** Doppeltipp-Zoom entfernt; Zoom nur per Pinch, nur in Bild-/Video-Content (nicht in Listen), jetzt auch bei Videos. Editor-Einstieg: 2 s Mitte + Leiste-runter (Musik) bleiben beide.
- **⚠️2 ✅** Audio ist permanenter Modus: Musik-Leiste bleibt unten sichtbar (auch bei Bild/Video), Track-Wechsel nur dort.
- **⚠️4 ✅** „Vor Zuweisung bestätigen" → leitet in die Einstellungen (kein Popup).
- **⚠️6 ✅** Mehrere Playlist-Icons als verschiebbarer Stack rechts; jede neue Playlist erscheint als Button.
- **⚠️10 ✅** Video-Ende: nur Loop-Button; Auto-Weiter-Einstellung entfernt.
- **⚠️13 ✅** Kein Sprachumschalter; App folgt Systemsprache.

## Noch offen — als nächste Einheiten geplant (deine bestätigte Reihenfolge)

**⚠️3 — Markierungsmodus (groß).** 1 s Halten markiert; gilt in Track-/Bild-/Video-Liste UND im Dateiexplorer (Dateien **und Ordner** — dort geht aktuell gar nichts). Mehrfachauswahl, Zähler, gemeinsam zuweisen. → **nächste große Einheit.**

**⚠️5 — Duplikat-Behandlung verdrahten.** skip / überschreiben / beide behalten beim Kopieren.

**⚠️7 — Theme + freie Farben.** Theme wählbar **plus** eigene Farben (Farbwähler) für Akzent/Theme. Helles Theme ergänzen.

**⚠️8 — Gespeicherte Einstellungen sichtbar machen.** Muss noch sauber auf Bereiche sortiert werden (auf deinen Wunsch erst abwarten): Eckenrundung, Animationen, Vollbild, Leistenhöhe, Streifen-Position, Dateiendung, Thumbnail-Größe/-Rundung, Icon-Andocken, Icon-Halte-Dauern, Randschutz, Bild-Loop, Diashow-Loop/-Zufall, Rasteransicht.

**⚠️9 — Zuletzt gesehenes merken.** Kein Auto-Play beim Start (ist bereits so). Zusätzlich: zuletzt gespielten Track / gesehenes Bild / Video **je Bereich** merken und beim Start wiederherstellen.

**⚠️11 — Fortschrittsbalken je Leiste. ✅ ERLEDIGT (R5).** Auch die Video-Leiste hat jetzt eine ms-genaue Seekbar (Position der aktiven Video-Seite hochgezogen).

**⚠️12 — File-Manager wie „CX" (groß). ✅ ERLEDIGT (R6).** Vollmanager: Datei+Ordner-Liste mit Details, Kopieren/Verschieben/Löschen/Umbenennen/Ordner anlegen, Teilen, Lösch-Bestätigung, „Alle Dateien"-Zugriff. Demo liegt sichtbar in Downloads/HybridMediaPlayer. Details: `SCHALTPLAN-DATEIMANAGER.md`.

---

**Weiterhin offen (Details/Reihenfolge in `ROADMAP.md`):** ⚠️7 (Theme + freie Farben, helles Theme), ⚠️8 (gespeicherte Einstellungen sichtbar/sortiert), ⚠️9 (zuletzt Gesehenes je Bereich merken), Aktionsaktion pro Playlist (2B#14). ⚠️3 Markieren im Dateimanager: der Manager hat Mehrfachauswahl für Dateioperationen, das *Playlist-Zuweisen markierter Dateien* dort ist noch offen.

**Nächster großer Block:** Einheit B — einheitliches Wisch-Flächen-Modell (Text-Overlay über Bild/Video, Rand→Mitte schließt). Bau-Spez: `SCHALTPLAN-MEDIENWECHSEL.md` Abschnitt 5.
