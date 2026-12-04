# Schaltplan — Dateimanager (Vollmanager)
*Vertiefung zu `SCHALTPLAN.md`. Thema: der integrierte Dateimanager auf Ebene 2 des Audio-Kontexts — Auflisten, Navigieren, Datei-Operationen, Berechtigung, Teilen, Demo-Ablage. Code als lesbarer Plan, geprüft am 18.07.2026 (R7).*

← zurück zu `SCHALTPLAN.md` (Verteiler, Abschnitt 0)

---

## 1. Bauteile & Datenfluss

```
FileManagerPanel.kt (UI, Ebene 2 Audio)
   │  liest:  FmState (currentDir, entries, selected, clipboard, query, busy,
   │          hasAllFilesAccess, lastMessageRes, roots)
   │  ruft:   MainViewModel.fm* + browseTo/browseUp
   ▼
MainViewModel (FM-Abschnitt)
   browseTo(dir) ─► FolderScanner.listEntries(dir, sort, desc, hidden, query)
                     → List<FsEntry(file, isDir, kind, size, modified)>
                     (Ordner zuerst, dann Dateien; kindOf() nach Endung)
   fm-Operationen ─► FileOperations (off-Main, rekursiv, OpResult(ok, failed))
   ▼
FileOperations.kt        FolderScanner.kt        DemoContentInstaller.kt
   copy/move/delete         listEntries/kindOf       ensureInstalled()
   rename/createFolder      listSubDirs/scan         canUsePublicDownloads()
   (uniqueTarget "(2)")                              publicDemoDir()
```

---

## 2. Zustand (FmState) & Aktionen

| Feld | Zweck | Gesetzt von |
|---|---|---|
| currentDir, entries | aktueller Ordner + Liste | browseTo |
| selected (Set<Pfad>) | Mehrfachauswahl (Long-Press) | fmToggleSelect/SelectAll/Clear |
| clipboard + clipboardMove | Kopier-/Ausschneide-Puffer | fmCopySelection / fmCutSelection |
| query | Namenssuche im Ordner | fmSetQuery → refreshEntries |
| busy | läuft eine Operation | fmPaste/Delete/Rename/NewFolder |
| hasAllFilesAccess | Berechtigung erteilt? | browseTo + refreshStorageAccess |
| lastMessageRes | Toast „Fertig/Teilweise" | Operationen → fmConsumeMessage |

Operation-Muster (fmPaste/Delete/Rename/NewFolder): `busy=true` → FileOperations
→ Ergebnis-String → `refreshEntries()`. Nach jeder Op wird neu gelistet.

---

## 3. Berechtigung „Alle Dateien" (MANAGE_EXTERNAL_STORAGE)

```
Manifest: MANAGE_EXTERNAL_STORAGE + requestLegacyExternalStorage + FileProvider
Prüfung:  Environment.isExternalStorageManager()  (in DemoContentInstaller)
Erteilen: Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION (aus dem Panel)
Banner:   zeigt sich, solange nicht erteilt → Button „Erlauben"
Neuprüfung: bei JEDEM ON_RESUME (LifecycleObserver im Panel) + LaunchedEffect
Degradation: ohne Erteilung nur app-eigener Speicher les-/schreibbar
```

## 4. Teilen (FileProvider)

```
share(): FileProvider.getUriForFile(ctx, "${applicationId}.fileprovider", file)
         → ACTION_SEND / SEND_MULTIPLE, FLAG_GRANT_READ_URI_PERMISSION
res/xml/file_paths.xml: root-path "/" (+ external/files/cache) → jede Datei teilbar
```

## 5. Demo-Ablage (siehe auch Playlist-Plan, Datei-Ebene)

```
ensureInstalled(): Ziel = canUsePublicDownloads() ? Downloads/HybridMediaPlayer
                                                   : app-privat (Fallback)
   kopiert fehlende Assets aus assets/demo (inkl. Textdateien)
refreshStorageAccess(): nach Erteilung Demo nach Downloads migrieren + roots setzen
```

---

## 6. Hotspots / Fallstricke

| Punkt | Achtung |
|---|---|
| Rekursives Löschen/Kopieren | `deleteRecursive` läuft echt rekursiv — kein Papierkorb! Setting `fmConfirmDelete` schützt per Dialog |
| Sort-Setter | setFmSortMode/Hidden refreshen den FM-Ordner (`_fmState.currentDir`), nicht den Player-Ordner |
| Auswahl pro Ordner | browseTo leert `selected` — Auswahl gilt nur im aktuellen Ordner |
| Bash-Mount | `.kt`-Änderungen erscheinen verzögert; Wahrheit = Read/Edit + Build |

## 7. Offen
- SAF-Weg (ACTION_OPEN_DOCUMENT_TREE) für Nutzer ohne „Alle Dateien".
- Fortschrittsanzeige bei großen Kopien (aktuell nur `busy`-Flag).
- Umzug bereits zugewiesener Playlist-Dateien bei Ordnerwechsel (siehe Playlist-Plan).
