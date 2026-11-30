# Vertikale Sidebar

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

Die tatsächliche VS-Code-Oberfläche mit Sillbeam 0.1.0 wurde am 29.11.2026 geöffnet und als Referenz verwendet: Status/Metriken und Aktionen vor den Core-Diagnosen, Fundstellen als eigener darunterliegender Bereich. Die PhpStorm-Umsetzung verwendet weiterhin native JetBrains-/Swing-Komponenten und die bestehenden Core-Präsentationsmodelle.

Visuelles Finetuning am 30.11.2026: Die anfängliche 72/28-Aufteilung ist durch eine Messung des umbrochenen Diagnoseinhalts ersetzt. Reported Locations folgt direkt darunter und erhält die übrige Höhe. Bei vielen Diagnosen bleiben mindestens sechs Textzeilen (120 logische Pixel Mindesthöhe) für die Liste zuzüglich ihrer Bedienelemente reserviert. Eine ausdrücklich eingestellte Splitterquote bleibt bei Größenänderungen, neuen Inhalten und Ein-/Ausklappen erhalten. Einheitliche seitliche Abstände von zwölf logischen Pixeln richten Karten, Dateisymbole und Fundstellenüberschriften aus. Diagnoseüberschriften und untergeordnete Abschnittstitel sind typografisch abgestuft. Core-Inhalte, Aktionen und Prozessverwaltung bleiben unverändert.

Nachprüfung dieses Finetunings: 134 Tests ohne Fehler oder Skips und Plugin-Build erfolgreich (`build/logs/sidebar-spacing-final.log`). Layoutbilder umfassen 250/300/400/600 Pixel, aufgeklappten Kontext, 20 Diagnosen und manuelle Splitterwahl. Im geöffneten PhpStorm-Projekt wurden schmale/breite Sidebar und Kontextaufklappen überprüft; eine per Maus gewählte Quote von 0,37997258 blieb beim Wechsel von 400 auf 600 Pixel erhalten. Screenshots und Messungen: `build/sidebar-spacing-audit/`. Der vorhandene Einstellungs-Suchindex wurde unverändert wiederverwendet.

Die tatsächliche Tool-Window-Position entscheidet über die Anordnung. Links/rechts bleiben Diagnosen und Reported Locations vertikal, auch bei 600 Pixeln Breite. Ein vertikaler nativer Splitter erlaubt die Flächenverteilung. Die Fundstellen sind unabhängig einklappbar; Überschrift und Core-Anzahl bleiben sichtbar. Auch ein leerer oder gerade invalidierter Snapshot behält diesen Bereich mit explizitem Leerzustand. Die bestehende horizontale Darstellung bei manueller Positionierung oben/unten bleibt erhalten.

Die Sidebar zeigt vollständige umbrechende Metriken. Anwendungsauswahl, Reload und Mehr-Menü bilden eine Zeile; Check und Graph sind direkt erreichbar. Graph verwendet ausschließlich die vorhandenen Generate/Open-Aktionen. Dateilinks und Fundstellenüberschriften nutzen native Dateitypsymbole. Dateiname, vollständiger Pfad im Tooltip, echte Finding-Identität und Navigation bleiben erhalten. Core-Lösungstexte werden unverändert umbrochen; lange absolute Pfade können weiterhin viele Zeilen beanspruchen.

## Praktische Prüfung

Geöffnetes Symfony-Projekt auf PhpStorm PS-263.7307.352 mit dem vorhandenen Core dev-v0.4.x; ein echter undeclared_dependency-Verstoß zwischen zwei Modulen. Bedienung mit Java Robot auf einem separaten X11-Display (1600×1000). Keine Steuerung der persönlichen IDE-Sitzung. Die Sidebar wurde per Maus verkleinert/vergrößert. Ein temporärer, ausschließlich lesender Java-Agent bestätigte zusätzlich die tatsächliche Breite des ProblemsPanel; er ist kein Bestandteil des Plugins.

Evidenz unter `build/vertical-sidebar-audit/`:

- `03-vscode-reference.png`: laufende VS-Code-Referenz mit Architektur, Locations, Doctor und Graph.
- `final-250.png`, `final-300.png`, `final-400.png`, `final-600.png`: endgültiges Plugin bei den vier angeforderten Breiten. Zugehörige `final-geometry-*.txt` protokollieren die tatsächlich gemessenen Panelgrößen.
- `12-direct-graph.png`: Klick auf Graph öffnete den von Core erzeugten Graphen im separaten Editor.
- `13-collapsed-locations.png`, `14-reopened-locations.png`: unabhängiges Ein-/Ausklappen, Diagnose bleibt erhalten.
- `17-manual-bottom.png`: per nativem Tool-Window-Menü nach unten verschoben; horizontale Darstellung und Fundstellen wieder nebeneinander.
- `final-file-link.png`, `final-collapsed.png`: Dateilink und einklappbare Fundstellen im endgültigen Paket nochmals praktisch geprüft.

## Regression und Paket

130 Tests erfolgreich, keine Fehler oder Skips. Der neue Regressionstest schlug vor der Umsetzung bei 250 Pixeln fehl, weil Reported Locations nicht mehr mit dem Panel verbunden waren. Er prüft jetzt alle vier Breiten, vertikale Anordnung, sichtbare Aktionen, Ein-/Ausklappen, Doctor, Snapshot-Invalidierung und Wechsel zur horizontalen Darstellung und zurück. Die bestehenden Layout-, Theme-, HiDPI-, Sprach-, Editor- und Lifecycle-Tests liefen ebenfalls durch.

Test/Build-Protokoll: `build/logs/vertical-sidebar-package.log`. Installationsdatei: `build/distributions/sillbeam-phpstorm-0.1.0.zip`. Der unveränderte Einstellungs-Suchindex wurde beim Build wiederverwendet (`-x buildSearchableOptions`).

Plugin Verifier 1.411 meldet für das endgültige Paket **Compatible** auf PS-262.10968.76 und PS-263.7307.352. Es bleiben 8/10 deprecated, jeweils 6 experimental und 2 internal API-Verwendungen. Protokoll: `build/logs/vertical-sidebar-package-verifier.log`.

Praktische Prüfung mit dunklem Theme und englischen Plugin-Labels auf Linux. Weitere Betriebssysteme und physische HiDPI-Monitore wurden in diesem gezielten Lauf nicht interaktiv geprüft. Die Meldung zur unbekannten Updatequelle einer lokal installierten ZIP bleibt eine unabhängige IDE-Meldung. Keine Änderung an Core, API, Diagnoselogik oder Prozessverwaltung; kein Commit oder Push.
