# Sillbeam: korrigierte kompakte Oberfläche

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

Stand: 30.10.2026. Dieser Stand ersetzt die erste UI-Überarbeitung. Branch `prototyp`, Plugin-Version 0.1.0 und Core-Mindestversion 0.3.0 bleiben unverändert.

## Ursache der bisherigen Flächenverschwendung

Soft-Wrapping kann die festen Terminal-Zeilenumbrüche des Core-Dokuments nicht aufheben. Deshalb blieb der Text trotz breitem Editor in einer schmalen Spalte. Gleichzeitig reservierte der früh aktive 70/30-Splitter viel Fläche für den Dokumentcontainer und zu wenig für Fundstellen samt ständig sichtbarer Detailhälfte. Die Beschriftung jeder Zeile wiederholte außerdem Pfad und vollständige Meldung. Die visuelle Dateigruppierung sortierte interleavte Findings um; gleichwertige Duplikate ließen sich beim Wiederherstellen der Auswahl nicht unterscheiden.

## Gemeinsame Oberfläche

Der Header besteht aus einer Zeile: Zustand und Symbol, direkte JSON-Kennzahlen, Zeit, Run Check, Abbruch nur bei laufender Arbeit, Aktionsmenü. Die Kennzahlen werden anhand des tatsächlich verfügbaren Platzes verkürzt oder ins Menü/den Tooltip verlagert; keine eigene Diagnoseanzahl. Native Controls haben kleinere Innenabstände.

Darunter stehen native umschaltbare Schaltflächen **Diagnoses | Locations (n)** beziehungsweise **Diagnosen | Fundstellen (n)**. Sie unterstützen Tab/Space und Links/Rechts/Home/End. Diagnosen sind die Standardansicht. Die Fundstellenansicht verwendet bei Auswahl denselben Hauptbereich; kein zusätzlicher Core-Prozess. Ohne Findings wird keine leere Fundstellenansicht angeboten.

Bei geringer Höhe zeigen Fundstellen ausschließlich die Liste oder nach Auswahl von „Finding details“ die Erklärung im selben Bereich. „Back to locations“ führt zur Liste zurück. Auswahl und Scrollposition der bestehenden Komponenten bleiben beim Wechsel erhalten. Die vorherige permanente winzige Detailhälfte entfällt. Datei-Basisnamen stehen im Vordergrund, volle Pfade sind im Tooltip und in technischen Details verfügbar. Zeilen enthalten Zeilennummer und den originalen Regelcode.

Die Hauptaufteilung wird aus verfügbaren Abmessungen, nativer Zeilenhöhe, Mindestleseflächen und tatsächlichen Header-/Footer-Größen berechnet. Bei den geprüften Standardfonts bleiben 180, 240 und 300 px Höhe kompakt. 1600×450 und 1920×600 bieten genügend Fläche für Dokument und Fundstellen nebeneinander. Größere UI-Schriften/HiDPI erhöhen die nötigen Mindestgrößen. Der Default-Split beträgt nun 58/42 statt 70/30. Nutzerproportionen bleiben erhalten. Der Seitenbereich kann geschlossen und im Menü wieder aktiviert werden; Schließen öffnet nicht versehentlich die Fundstellen-Hauptansicht. Der Footer misst bei schmalen/lokalisierten Controls alle umgebrochenen Zeilen. Komponenten werden nur bei einem tatsächlichen Wechsel der Anordnung umgehängt.

## Core-Dokument: visuelles Umfließen

Das native read-only Editor-Dokument enthält weiterhin **jedes Originalzeichen**. Suche und Fundstellen verwenden weiterhin die Original-Offsets.

In den exakten vorhandenen Core-Prosaabschnitten `WHAT IS WRONG`, `! IMPORTANT CONTEXT` und `POSSIBLE NEXT STEPS` werden ausschließlich reine Whitespace-Bereiche zwischen fortgesetzten Textzeilen durch native Faltungen visuell als Leerzeichen dargestellt. Dadurch kann der vorhandene Absatz die verfügbare Breite nutzen. Überschriften, Leerzeilen, neue Aufzählungspunkte, technische Abschnitte und unbekannte Formatierungen werden nicht zu fachlichen Daten rekonstruiert. Code-Grenzen werden konservativ erhalten. Kein Wort wird ersetzt oder zu einer neuen Diagnose zusammengefasst.

Die Standardansicht verwendet die IDE-Textschrift, hervorgehobene Originalüberschriften und den nativen vertikalen Scrollbereich. Beim ersten Anzeigen wird zur ersten vorhandenen Erklärung/Important-Context-Überschrift gescrollt; frühere Inhalte bleiben oberhalb erreichbar. Unbekannte Ausgaben beginnen unverändert oben. Explizite Suche/Abschnittsnavigation gewinnt gegen noch ausstehendes automatisches Positionieren.

„Original Core Output“ öffnet sämtliche Faltungen und zeigt das ursprüngliche Dokument mit Terminal-Zeilenumbrüchen und Console-Schrift ab dem ursprünglichen Kopf. Technische Abschnitte und Original-Findings bleiben standardmäßig gefaltet, Warnungsüberschriften bleiben sichtbar. Alle Darstellungswechsel arbeiten mit dem vorhandenen Dokument, ohne Prozessstart.

## Hover und Datenintegrität

Der native Annotation-Hover zeigt zuerst Sillbeam und die Original-Core-Meldung, dann bei vorhandenen strukturierten `module`-/`target`-Feldern deren kurze Identifikatoren und den tatsächlich gelieferten Core-Hinweis. Kürzen von Namespace-Präfixen ist nur Beschriftung; vollständige Werte bleiben in Attributen/Details erhalten. Lange Tokens erhalten rein visuelle Umbruchmöglichkeiten. Regel und Schweregrad sind nachrangig. Der zusätzliche vollständige Klassen-/Kontext-Dump entfällt im Standard-Hover und bleibt in den technischen Finding-Details verfügbar. Es gibt weder eine erfundene Kurzerklärung noch einen generierten Hinweis. Farben stammen weiterhin aus IDE-/Editor-Themes.

Die originale Finding-Reihenfolge, Objektreferenzen und Duplikate bleiben erhalten. Dateizwischenüberschriften dürfen bei interleavter Core-Reihenfolge wiederkehren; ihre Anzahl bezeichnet die gesamte Datei, keine Diagnosegruppe. Die ausgewählte Originalposition eines Duplikats bleibt erhalten. Einzelklick selektiert, Enter/Doppelklick/Open navigiert weiterhin anhand geprüfter Original-Pfade und -Zeilen.

Core-Erkennung, Save-/Debounce-Modi, manuelle/automatische Analyse, Abbruch, Snapshot-Validierung, veraltete Ergebnisse, native Editor-Markierungen und Lade-/Fehlerzustände bleiben erhalten. Kein Prozess durch Suche, Auswahl, Hover, Faltung, Resize, Theme- oder Ansichtswechsel. Englisch/Deutsch verwenden die vorhandenen Bundles; Core-Texte werden nicht übersetzt.

## Prüfung und Nachweise

```sh
JAVA_HOME=/snap/phpstorm/709/jbr GRADLE_USER_HOME="$PWD/.gradle-home" \
  ./gradlew test buildPlugin -PlocalIde=/snap/phpstorm/709 --offline --console=plain
```

Die neuen Regressionen wurden vor den Korrekturen rot ausgeführt: ursprüngliche Reihenfolge/Duplikat-Auswahl, zu frühe Aufteilung bei 1600×300, Prosa-Umfluss, überladener Hover, falsche Schließen-Aktion, Überholen expliziter Navigation durch initiales Scrollen sowie abgeschnittene umgebrochene Aktionen. Der abschließende Gesamtlauf umfasst **58 erfolgreiche Tests, keine Fehler und keine übersprungenen Tests**; `buildPlugin` ist erfolgreich. Zusätzlich sind extrem lange Hover-Tokens und ein Schriftwechsel ohne Fenster-Resize abgesichert.

Die Render-Prüfung verwendet die **echte Core-0.3.0-Ausgabe mit 21 Findings zwischen Portrait und Statistics**, normalisiert nur den temporären Projektpfad als `__PROJECT__`. Rohes JSON und CLI-Text liegen unter `src/test/resources/reports/portrait-statistics.json` und `src/test/resources/cli/portrait-statistics.txt`. Die isolierte Live-Fixture erzeugt den Fall zusätzlich mit tatsächlich navigierbaren Positionen und verändert weder Core noch die gemeinsame Integrationstest-Anwendung.

Native PNGs unter `build/screenshots/polished-*-acceptance-*` zeigen exakt 1280×180, 1280×240, 1600×300, 1600×450 und 1920×600, einschließlich umgeschalteter Fundstellen und Detailansichten. Sie wurden visuell geprüft. Zusätzlich: 520/1400 px Breite, 180–800 px Höhe, helle/dunkle Editor-Schemata, native Swing-Delegates, 150-%-Skalierung, lange Pfade/Tokens, leere/unvollständige Ergebnisse, Lade-/Fehlerzustände, wiederholtes Resize und Splitter-Dragging. Statische Prüfung: `build/reports/ui-static-audit.json`; außerdem `git diff --check`.

## Verbleibende Abnahme und Core-Grenzen

Die grafischen Nachweise sind native Offscreen-Renderings im Testprozess, keine manuell bediente vollständige PhpStorm-Sandbox. Headless-Theme-Fallbacks prüfen nicht die komplette IDE-Palette oder reale Icon-Darstellung. Material-Theme ist nicht separat installiert/geprüft. Echte Monitor-HiDPI, tatsächliche Popup-Platzierung, sämtliche Plattform-Keymaps und vollständige deutsche IDE-Laufzeitdarstellung müssen noch manuell geprüft werden. Native Annotation-/HTML-, Interaktions- und Skalierungstests ersetzen diese Abnahme nicht.

Core 0.3.0 liefert keine vollständige öffentliche strukturierte Diagnosezuordnung im Architektur-JSON v1. Der Diagnoseinhalt bleibt daher ein autoritatives originales Core-Dokument. Äußere Zustandsdarstellung, Navigation und Fundstellen sind vom Inhalts-Viewer getrennt und können später eine strukturierte Darstellung aufnehmen; keine 0.4.0-API, Doctor-/Graph-Integration oder neue fachliche Engine wurde vorweggenommen.

Keine Commits, Pushes, Tags, Releases oder Branch-Wechsel.
