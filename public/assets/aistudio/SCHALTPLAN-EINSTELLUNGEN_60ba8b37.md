# Schaltplan — Einstellungen & Profile
*Vertiefung zu `SCHALTPLAN.md`. Thema: der komplette Settings-Kreislauf — ~70 Werte, reaktiver DataStore, Import/Export als Profil-JSON (Grundlage der geplanten Konfig-App). Code als lesbarer Plan, geprüft am 18.07.2026 (R7).*

← zurück zu `SCHALTPLAN.md` (Verteiler, Abschnitt 0)

---

## 1. Kreislauf (eine Quelle der Wahrheit)

```
SettingsPanel (UI)  ──Setter──►  MainViewModel.setXxx(v)
                                     └► SettingsRepository.setXxx(v)  [suspend]
                                          └► DataStore.edit { p[KEY] = v.coerceIn(...) }
                                                       │
   AppSettings ◄── map { AppSettings(...) } ◄─────────┘  (Flow<AppSettings>)
        │
   MainViewModel.settings: StateFlow (Eagerly)  ──►  ganze UI liest reaktiv
```

**Prinzip:** JEDE Einstellung hat (a) ein Feld in `AppSettings` mit Default,
(b) einen `K.KEY` (typisierter Preferences-Key), (c) einen Getter im `settings`-Flow
mit demselben Default, (d) einen `setXxx`-Setter mit `coerceIn`-Grenzen,
(e) eine Zeile im SettingsPanel. Fehlt eine der fünf Stellen → Wert wirkt nicht.

---

## 2. Wichtige Defaults (Auszug, Stand R7)

| Feld | Default | Bereich/Notiz |
|---|---|---|
| mediaLoop | **true** | Blättern läuft um (Bild/Video/Text/Musik) |
| textKeepBackground | **true** | Bild/Video hinter Text |
| textFieldAlpha | **0.5** | Text 50 % transparent |
| actionCopy / actionM3u / actionReference | false / **true** / false | Zuweisung schreibt m3u |
| swipeThreshold | 120 (60–240) | Wisch-Empfindlichkeit |
| showMediaSwitcherBar | false | Floating-Switcher aus |
| showContextButtons | false | Kontext-Buttons aus |
| fmSortMode / fmConfirmDelete | 0 / true | Dateimanager |

(Vollständige Liste = `AppSettings`-Datenklasse; Reihenfolge dort = Panel-Reihenfolge.)

---

## 3. Import/Export (Profil-Datei) — fehleranfälligster Teil

```
SettingsIO.exportJson():  baut JSON manuell Feld für Feld (KEINE Reflection →
                          keine kotlin-reflect-Abhängigkeit). Feldname = AppSettings-Name.
SettingsIO.importJson():  repo.applyImportedJson(JSONObject)
applyImportedJson():      EIN atomarer DataStore.edit; Helfer i()/f()/b() setzen nur
                          vorhandene Keys (fehlende bleiben, unbekannte ignoriert).
UI:                       SAF CreateDocument/OpenDocument (Buttons oben im Settings-Menü)
```

**⚠ Doppelte Pflege:** Ein neues Setting muss an DREI JSON-Stellen mitgezogen werden:
`exportJson` (put), `applyImportedJson` (i/f/b-Zeile) — beide mit exaktem Feldnamen —
sonst geht der Wert bei Export/Import verloren. Feldname ≠ Key-String (Key ist snake_case).

---

## 4. Deep-Link-Anker & Suche

```
SettingsAnchor (PLAYER_BARS, PLAYLISTS, TOP …): springt direkt in die Kategorie
   (z. B. Herz-Halten → PLAYLISTS, Bar-Halten → PLAYER_BARS).
Settings-Suche: Freitextfilter über die sichtbaren Zeilen.
Mehrsprachig: jeder sichtbare Text in values / values-de / values-es (sonst Build-Fehler).
```

---

## 5. Konfig-App (geplant, Grundlage steht)

Eine separate App kann die Profil-JSON erzeugen/bearbeiten und so ALLE unterstützten
Werte setzen — aber **keine neuen Funktionen** schaffen (JSON ändert Settings, nicht Code).
Offen: benannte Profile, unveränderliches „Default", Synonym-Suche (kuratierte Offline-Map).

## 6. Hotspots
- Race beim Setter-Refresh: `settings.value` kann kurz alt sein direkt nach `setXxx`; unkritisch, da Flow gleich nachzieht.
- Playlists/Ordnerpfade liegen NICHT im Settings-Store (eigener `playlists`-Store) → nicht im Profil-Export enthalten.
