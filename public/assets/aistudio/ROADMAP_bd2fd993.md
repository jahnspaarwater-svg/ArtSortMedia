# ROADMAP — Hybrid Multimedia-Player
*Lebende Plan- und Aufgabenliste. Stand: 16.07.2026.*

Diese Datei ist die zentrale Wahrheit darüber, **was fertig ist** und **was noch aussteht** (operative To-do-Liste). Das Entscheidungsregister + der Einstellungs-Katalog stehen in `REFERENZTABELLEN.md`; die Verschaltung in den Schaltplänen (`SCHALTPLAN.md`-Verteiler).

---

## ✅ FERTIG (getestet auf Emulator, im Build grün)

**Fundament & Werkzeugkette**
- Gradle 8.9 / AGP 8.7.3 / Kotlin 2.0.21 / Java 17 / compileSdk 35 · Git-Baseline · Skript-Workflow (`update-und-test.bat` etc.)

**Wiedergabe & Navigation**
- Audio-Wiedergabe (Media3/ExoPlayer), Trackliste, Queue; **Musik prev/next mit Loop-Umlauf** (mediaLoop)
- **Video-Leiste mit Fortschrittsbalken** (Position/Dauer des aktiven Videos, Seek)
- **Text:** 50 % transparenter Hintergrund per Default (Bild/Video bleibt dahinter); **Vollbild-Editor** per 2 s-Halten (zusätzlich zum Inline-Stift)
- **Playlist-Marker in allen Listen:** je zugeordneter Playlist ein farbiges Icon nebeneinander (Track/Bild/Video/Text)
- **Pro Playlist ein Ablage-Ordner** frei wählbar (Pfad im Playlist-Manager)
- Vier Medienkontexte Audio/Bild/Video/Text, Wechsel per Wischrichtung
- **Schwebender Medienwechsler** (ziehbar, immer im Vordergrund über den Playlists, standardmäßig aus — Einstellung) ersetzt die feste Wechselleiste
- **Bilder-Loop:** Blättern läuft am Ende/Anfang um (detektor-getrieben, wie Video)
- **Globale Text-Randstreifen:** in jedem Modus am linken/rechten Rand (Mitte) hoch/runter wischen → Textmodus; Ecken bleiben frei
- **Räumliche Video-Geste:** Blättern zwischen Videos nur im mittleren Wischfeld; Ränder bleiben frei
- **Textmodus:** Blättern zwischen Textdateien per Hoch/Runter-Wisch am äußeren Rand; einstellbarer Hintergrund/Transparenz, optional Bild/Video dahinter
- Ebenen-Modell: Leiste ziehen → Trackliste → File-Manager (Audio) bzw. Medienliste → Editor (Bild/Video)
- Bild-Viewer (blättern, Pinch-Zoom, Doppeltipp-Zoom), Video-Viewer (TikTok-artig, Loop/Weiter, Stumm), Diashow
- Player-Leisten kontextabhängig positioniert, Auto-Hide, Titelstreifen, Halte-Fortschrittsring (0,5 s → 2 s)

**Dateien & Playlists**
- Demo-Inhalte beim ersten Start; bei „Alle Dateien"-Zugriff automatisch nach **Downloads/HybridMediaPlayer** (inkl. Textdateien), sonst app-privat als Fallback; letzter Ordner wird gemerkt
- **Vollwertiger Dateimanager** (Ebene 2, Audio): Dateien+Ordner als Liste/Raster mit Icon/Thumbnail und Details; Mehrfachauswahl (Long-Press); Kopieren/Ausschneiden/Einfügen, Löschen (mit Bestätigung), Umbenennen, Neuer Ordner, Teilen (FileProvider); Suche; Sortiermenü (Name/Datum/Größe/Typ, auf-/absteigend, versteckte); „Alle Dateien"-Zugriff (MANAGE_EXTERNAL_STORAGE) mit Banner + Systemdialog
- Favoriten-Herz: One-Click-Zuweisung, Aura, Marker in Listen
- Zuweisungsaktionen: Kopieren / m3u / app-interne Verknüpfung (kombinierbar, mind. eine aktiv)
- **Playlist-Backend:** mehrere Playlists anlegen/umbenennen/färben/aktivieren/löschen, je Playlist ein Ordner, Bootstrap-Invariante „nie null Playlists"

**Editoren**
- Bild-Editor (Drehen, Filter, Helligkeit → speichert Kopie)
- Musik- & Video-Trimmen (Media3 Transformer → neue Datei)
- Editor öffnet per Leisten-Swipe-down bzw. 2 s Druck auf Bildschirmmitte

**Einstellungen (~24, alle mit echter Wirkung, durchsuchbar, Kategorien, Deep-Link-Anker)**
- Player-Leisten, Anzeige, Playlists & Icons, Zuweisung, Gesten, Diashow, Video
- Mehrsprachige Texte DE/EN/ES (folgt Systemsprache)

---

## 🔨 ALS NÄCHSTES (Entscheidungen 18.07. — vom Nutzer bestätigt)

*Erledigt/verworfen: mehrere Floating-Icons ✅, Markierungsmodus in Listen ✅, In-App-Sprachumschalter verworfen. Vorab-Empfehlungen des Nutzers pauschal akzeptiert.*

**0. ZUERST — Zuordnung reparieren & ausbauen** (Kern-Funktion, vom Nutzer als fehlerhaft gemeldet). Voll geplant in `SCHALTPLAN-PLAYLISTBUTTONS.md` Abschnitt 7. Reihenfolge: (a) m3u-Name = `<Playlistname>.m3u`, (b) Erfolg/Fehler als Einblendung, (c) **Ablage-Art pro Playlist** im Playlist-Manager + Erst-Popup, (d) Markieren→Icon zuverlässig (Variante C), (e) Entfernen mit Popup „Kopie löschen?" bzw. Downloads-Auffang wenn Ordner fehlt.

**1. Einheit B — einheitliches Wisch-Flächen-Modell** (größter Block). Bestätigtes Verhalten:
- Text als **durchsichtige Schicht** über laufendem Bild/Video (kein Kontextwechsel).
- **Schließen der Text-Schicht:** Wisch von der Mitte zum Rand. Solange die Schicht offen ist, blättert ein Seitwärts-Wisch NICHT durch Medien — er schließt zuerst die Schicht; **nach** dem Schließen blättert der Seitwärts-Wisch wieder normal.
- **Öffnen** Text: Rand-Wisch nach oben/unten (global, bereits gebaut).
- **Zurück** (Gerät hat keine Zurück-Taste): System-Wisch vom Rand zur Mitte → die App fängt „System-Zurück" ab und geht eine Ebene/einen Modus zurück. Rand-Streifen reagieren nur auf SENKRECHTE Wische, damit der waagrechte System-Zurück-Wisch frei bleibt.
- **Einstellung „Video pausieren"** — beides einstellbar, je Fall: (a) wenn Textmodus geöffnet wird, (b) wenn die Trackliste geöffnet wird. Standard: AUS → Video läuft hinter der Schicht weiter.
- Bau-Spez: `SCHALTPLAN-MEDIENWECHSEL.md` Abschnitt 5. *(Bilder-Loop + globale Text-Randstreifen bereits vorgezogen.)*

**2. Kontextuelle Einstellungen (statt ⚠️8-Menü).** Versteckte Einstellungen bleiben aus dem Hauptmenü. Stattdessen: **3 s auf ein Bedienelement halten → öffnet dessen Einstellungsbereich.** Gilt für ALLES, was Einstellmöglichkeiten hat (Leisten, Icons, Listen, Viewer …).

**3. Farbanpassung, KEIN helles Design.** Farbwähler (freie Farbe) statt nur der 6 Vorgaben; helles Theme wird NICHT gebaut.

**4. Ablage-Art pro Playlist mit Erst-Popup (2B#14).** Erste Zuweisung zu einer Playlist ohne gesetzte Vorgabe → **Popup** „Welche Ablage-Art für diese Playlist?" (Kopie / Merkliste = m3u / Verknüpfung). Danach gilt sie automatisch; globaler Default als Fallback.

**5. Playlist = Ordner, frisch gelesen. ✅ (Grundfunktion, R7).** Datei-Operationen im Manager lesen den betroffenen Ordner neu ein (`syncContentIfCurrent` + `loadFolder` scannt immer frisch) → verschobene/kopierte Dateien erscheinen sofort in den Inhaltslisten. Kein separater „Zuweisen"-Knopf nötig — Verschieben/Kopieren in den Ordner genügt.
- **Noch zu überdenken (Nutzer):** Beim Verschieben/Kopieren in einen Playlist-Ordner zusätzlich **nachfragen**, ob der Titel auch in die **Playlist-Datei (.m3u)** eingetragen werden soll. Die .m3u muss vorerst NICHT abspielbar sein. → offen gelassen, erst bauen wenn entschieden.

**6. Kleinere (Empfehlung übernommen):** zuletzt Gesehenes **je Ordner** merken (⚠️9); Switcher-Position dauerhaft speichern; Settings-Export **inkl. Playlists + Ordnerpfade**.

---

## 📋 GEPLANT (mittelfristig)

4. **Hintergrund-Wiedergabe** — MediaSessionService + Foreground-Notification (opt-in POST_NOTIFICATIONS), Lockscreen-Steuerung, Audio-Focus; Musik läuft bei gesperrtem Bildschirm weiter.
5. **Editoren weiter ausbauen** — Bild: Zuschneiden, Spiegeln, mehr Filter/Regler; Video: Vorschau beim Trimmen, Lautstärke; gemeinsame Undo-Funktion.
6. **Thumbnails & Cover** — echte Cover-Art aus Audiodateien (MediaMetadataRetriever, off-Main); Zoom auf Bild-/Video-/Musik-Thumbnails; Thumbnails direkt in die Editoren verlinken.
7. **Schreibpfad** — ✅ Kopieren/Verschieben/Löschen/Umbenennen im Dateimanager über „Alle Dateien"-Zugriff umgesetzt. Offen: optionaler SAF-Weg (ACTION_OPEN_DOCUMENT_TREE) für Nutzer ohne diese Berechtigung; Fortschrittsanzeige bei großen Kopien.
8. **Room-Datenbank** — Playlists/Zuweisungen/Metadaten als echter Index mit Selbstheilungs-Scan (statt DataStore-JSON); robuster bei vielen Einträgen.
9. **Einstellungsprofile** — ✅ Grundlage: Import/Export aller ~70 Werte als JSON-Profildatei (Buttons oben im Einstellungsmenü). Offen: benannte Profile, unveränderliches „Default", und die separate **Konfig-App** (Profil-Editor mit Synonym-Suche), die solche Dateien erzeugt/bearbeitet. Hinweis: Eine Konfig-App kann nur vorhandene Werte setzen, keine neuen Funktionen erschaffen.
10. **Berechtigungs-Feinsteuerung** — einzelne Berechtigungen in den Einstellungen an/abschalten, Graceful Degradation sichtbar machen.

---

## 🎨 SPÄTER / KÜR (niedrige Priorität)

11. **Gapless-Wiedergabe** (nahtlos zwischen Tracks)
12. **Picture-in-Picture** für Videos / nur-Ton-Weiterlauf bei Screen-off
13. **Live-Queue** (neue Dateien im Ordner erscheinen sofort) statt Snapshot
14. **Icon-Feinheiten** — eigenes Mini-Bild statt Farbe fürs Playlist-Icon, Formauswahl
15. **Transcoding / Formatkonvertierung** (mp3 etc.) — eigener Meilenstein, schweres Thema (Lizenz, APK-Größe)
16. **Erweiterte Sortierung/Filter** im File-Manager (Name/Datum/Größe/Typ, Raster-/Listenansicht wie CX)
17. **Widgets / Schnellzugriff**, Equalizer, Schlaf-Timer

---

## ⚠️ TECHNISCHE SCHULD / AUFRÄUMEN
- Dateinamen einiger Klassen noch aus frühen Phasen (Klassen heißen bereits korrekt).
- ~~Playlist-Mitgliedschaft aktuell teils in-memory~~ ✅ Alle Playlist-Mitgliedschaften werden jetzt persistiert (AssignmentStore, SharedPreferences, je Playlist ein Set; Favoriten-Schlüssel kompatibel). Room (Punkt 8) ersetzt das später durch einen echten Index.
- Externes Git-Backup fehlt (nur lokale Historie) → GitHub privat oder USB empfohlen.
- Einmal auf echter Android-12-Hardware testen (Emulator läuft Android 14; Speicherzugriff verhält sich anders).

---

## Arbeitsweise (Erinnerung)
Pro Einheit: bauen → auf Gerät testen → `✅ Checkpoint`. Bei kaputtem Build 3 Versuche, sonst zurück zum letzten Checkpoint. Ein Feature nach dem anderen.
