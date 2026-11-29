# Technisches Gesamtaudit zur Freigabe von PhpStorm v0.1.0

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

**Entscheidung: NO-GO für die beantragte Freigabe.** Der tatsächliche Core-Release v0.4.0 konnte nicht beschafft und geprüft werden. Auch die vollständige Bedienung des installierten Plugins in einem geöffneten PhpStorm-Projekt ist nicht nachgewiesen. Die folgenden Ergebnisse sind für die geprüften Stände verwertbar.

## Vergleichsstände

PhpStorm-Branch `prototyp`, Basis `703fb6f` plus lokale Auditkorrekturen, Plugin-Version weiterhin 0.1.0. Referenz ist das lokale VSIX v0.1.0 mit SHA-256 `ef4100b61815bd0ad59f9b26ce90f1c95f9651918565af3859364b547a9b2021`. Das enthaltene JavaScript stimmt bytegenau mit dem lokalen Build im Referenzcheckout auf `c090577` überein. Ein GitHub-Tag v0.1.0 ließ sich nicht auflösen. Zielplattform: Linux, PhpStorm 2026.2.3, PS-262.10968.76, JBR 25.

| Referenzfunktion | Ergebnis in PhpStorm und Prüfart |
|---|---|
| Run Check, Reload, Anwendung auswählen, Einstellungen | Native Tool-Window-Aktionen, persistierte aktive Anwendung und lokaler PHP-Interpreter. Plattformtests mit mehreren Anwendungen, Content Roots, Vendor-Wechsel und fehlender Installation. Einstellungen direkt über die Configurable-Klasse geöffnet. |
| Cancel, Dateiüberwachung, Automatik | Tests für Prozessabbruch, Projektvertrauen, Änderung während Analyse, Quellverzeichnis-Löschung und ausstehenden Autosave beim Anwendungswechsel. Hash-Prüfung vor und nach der Analyse. Die vier Einstellungen automatic, onSave, liveMode und saveAfterPause sind separat vorhanden. automatic schaltet die automatischen Auslöser, onSave die Prüfung nach dem Speichern und liveMode die Prüfung nach einer Tipp-Pause. Nur saveAfterPause erlaubt dabei das automatische Speichern. Das konfigurierbare Standardzeitlimit beträgt nun wie in VS Code 60 Sekunden. |
| Capabilities, Live v1, Legacy und Diagnoseansicht | Fünf gebündelte JSON-Schemas bytegleich zur Referenz. Echte Core-Ausgaben für Architekturstatus, Locale, Diagnosezuordnung und Schritte geprüft. Fixtures decken partielle Exporte, Exit 3, ungültige Antworten, fehlende Resolutions und doppelte Findings ab. Legacy lädt den CLI-Text. Live rendert aus dem Snapshot. |
| Fundstellen, Open Location, Editor und Hover | Native Zeilennavigation und Highlighting-Daemon mit Snapshot- und Textabgleich. Der Hover zeigt eindeutige Core-Modul-IDs und nutzt bei Mehrdeutigkeit den vollständigen Descriptor. Kontrollierte Core-Texte werden im HTML-Tooltip maskiert. VFS-Pfade werden vor dem Textvergleich kanonisch aufgelöst, soweit vom VFS unterstützt. |
| Doctor | Echte JSON-Ausgaben und Schema, wiederholte Check-IDs, Hinweise und Core-Status geprüft. Ladezustand, Wiederholung und separater Abbruch in Plattformtests. |
| Graph generieren, fokussieren, öffnen | Reale SVG-Ausgabe, Exit-Behandlung, vollständige Descriptor-Argumente, Editor-Provider, Zoom, Scrollen und Bereinigung geprüft. Der korrigierte native Canvas behält bei 75 % und bei flachen Graphen seine Proportionen. |
| Modulinspektion und ausführliche Inspektion | Beide CLI-Varianten mit realen Descriptoren ausgeführt. Tests prüfen unveränderten Ausgabetext, Snapshot-Bindung und das Schließen veralteter Tabs. |
| Statusleiste | Native Widget-Registrierung, Klick zum Starten und Vorrang der unvollständigen Analyse vor dem letzten Pfad-Verifikationsstand geprüft. |
| Sprache und Layout | Native Komponenten und Renderingtests für Hell/Dunkel, 520–1920 px Breite, kompakte 180/240 px und 150 % UI-Skalierung. DE/EN-Labels und separat gewählte Core-Sprache geprüft. Visuelle Stichproben umfassten die kompakte dunkle Ansicht mit Doctor, die helle skalierte Diagnose und langen deutschen Text. Doctor ist per Pfeiltasten/Home/End erreichbar. |

## Integration, Sicherheit und Prüfgrenzen

- Getrennte Symfony-Kopien mit PHP 8.5.4. Geprüft wurden Core v0.3.0 (`5a6694c`) und der echte Entwicklungsstand `dev-v0.4.x` (`522511f`). Packagist listete v0.3.0 als höchste Version. Für v0.4.0 war kein GitHub-Tag abrufbar.
- 45 CLI-Aufrufe über gültige Architektur, fehlende Modulabhängigkeit und PHP-Syntaxfehler. Zusätzlich 24 Adapterprüfungen und sechs Prozesspipelines mit zusammen neun Architektur-/API-Aufrufen und sechs PHP-Versionsabfragen. Legacy verwendete einen Architekturaufruf, Live ausschließlich Capabilities und Export. Doctor meldete für die minimale Fixture sechs Prüfungen und Exit 2. Ein zusätzlicher realer Exit-3-Fall wurde anschließend erfolgreich geprüft, siehe Endergebnisse. Einzelprotokolle liegen in `build/reports/core-api-real-audit/`.
- Sicherheitsprüfung über Codevergleich und defensive Regressionen: Trust-Gate vor Prozessstart, Argumentlisten ohne Shell, generationsgebundene Veröffentlichung, Ausgabegrenze 16 MiB, Pfad- und Symlinkprüfung sowie Aufräumen temporärer Dateien. Die native SVG-Darstellung erfordert explizite Maße und begrenzt Raster auf 16 Megapixel. Große oder relative SVG-Formate können deshalb von der VS-Code-Darstellung abweichen.
- Folgeprüfungen des Fingerprints lesen identische Bytes und behalten keinen zweiten vollständigen PHP-Textbestand. Die Ausgangsaufnahme hält die PHP-Texte weiter für den Editor. Es liegt kein belastbarer Großprojekt- oder Dauerlastnachweis vor.
- Das gepackte Plugin wurde aus einem separaten Profil auf einem virtuellen X-Display geladen. Das IDE-Log enthält `Loaded custom plugins: Sillbeam (0.1.0)`. Sichtbar nachgewiesen ist der Startbildschirm. Installationsdialog, Popup-Fokus, Bedienung eines kompletten Projekts und physischer Monitorwechsel bleiben offen. Der Plattformtest erzeugt und prüft den nativen Graph-Editor separat, da der Test-EditorManager nur Texteditoren öffnet. Windows und macOS wurden nicht ausgeführt.

## Paket und Upgrade

Der erste Verifier-Lauf lehnte die alte Plugin-ID und den Anzeigenamen wegen des reservierten Wortes „PhpStorm“ ab. Der Deskriptor verwendet jetzt die ID `dev.websign.sillbeam`, den Namen `Sillbeam` und die zur Factory passende Widget-ID. Die neue ID bedeutet für lokale Prototypinstallationen eine separate Installation. Die bisherige Installation sollte vor dem Test des neuen ZIP deaktiviert werden, da beide dieselben IDE-Aktionen und dasselbe Tool Window registrieren.

## Abgeschlossene Prüfungen

- **125 Tests bestanden**, null Fehler, null übersprungene Tests. Neue Regressionen prüfen Graph-Proportionen, Status-Präzedenz, Hover-Identitäten, Doctor-Tastaturnavigation, Hash-only-Aufnahmen, gelöschte Quellunterbäume und widerrufene Autosaves. Ein bestehender Discovery-Test wartet nun auf die wiederhergestellte aktive Anwendung, bevor er sie dereferenziert.
- `test buildPlugin verifyPluginProjectConfiguration` erfolgreich. Endprotokoll in `build/logs/audit-release-check.log`. Der Gradle-Konfigurationsprüfer empfiehlt, die obere IDE-Buildgrenze zu entfernen. Diese bleibt auf der geprüften Linie 262.* begrenzt.
- Offizieller JetBrains Plugin Verifier 1.411 gegen das endgültige ZIP und PS-262.10968.76 meldet **Compatible**. Acht veraltete, sechs experimentelle und zwei interne API-Verwendungen bleiben sichtbar. Die internen Verwendungen betreffen SVGLoader, weitere Meldungen auch vom Kotlin-Compiler erzeugte Standardmethoden. Der vorherige Widget-Konfigurationsdefekt ist behoben. Endprotokoll in `build/logs/audit-verifier-final.log`, Detailberichte in `build/reports/audit-verifier-final/`.
- ZIP und enthaltene JARs auf Integrität geprüft. Deskriptor-ID, Version, fünf Schemas, deutsche/englische Ressourcen, Editor-Provider und StatusWidget sind enthalten. ZIP-SHA-256 lautet `1e51cd9b387f868c133ba68ba155562ba8b1c7b682e6f57406f4f158f07ea00f`.
- Zusätzlich zur Matrix wurde ein realer partieller Live-Export erzeugt. Ein Moduldescriptor außerhalb des Exportverzeichnisses ergab Exit 3, eine gültige vollständige Architektur und `export.path_unavailable`. Der kompilierte Kotlin-Adapter akzeptierte diese Kombination. Antwort in `build/reports/core-api-real-audit/real-partial.json`.
- 20 Solution-first-Layoutbilder erzeugt und visuelle Stichproben betrachtet. Rendering bei 150 % bildet UI-Skalierung ab. Ein physischer Wechsel zwischen Monitoren ist damit nicht belegt.
- Kleine reale Fixture, 30 Fingerprint-Aufnahmen je Modus nach Warmup mit 64-MiB-JVM. Rund 4,6 ms pro Aufnahme. Hash-only behielt null PHP-Zeichen statt 640 und reduzierte Allokationen von ungefähr 199 auf 191 KiB pro Aufnahme. Der Digest war identisch. Die Zahlen sind kein Großprojektbenchmark. Rohdaten in `build/reports/core-api-real-audit/fingerprint.txt`.
- `git diff --check` bestanden. Änderungen sind lokal und uncommitted. Es erfolgten keine Versionsänderung, kein Tag und keine Veröffentlichung.

## Behobene Befunde und verbleibende Freigabebedingungen

Behoben sind die Deskriptorablehnung, fehlende Widget-ID, verzerrte Graph-Proportionen, falsche Status-Präzedenz, uneindeutige Hover-Kürzungen und die fehlende Doctor-Tastaturnavigation. Hinzu kommen kanonische VFS-Pfade im Editor, der direkte Settings-Einstieg, deutsche Action-Texte, das an die Referenz angeglichene Standardzeitlimit und geringere Speicherallokationen bei Folgeprüfungen.

Das NO-GO betrifft die Freigabebelege und die vollständige Gleichwertigkeit. Der stabile Core-Release 0.4.0 bleibt ungeprüft, die vollständige interaktive IDE-Abnahme fehlt. Das Entfernen dieser Abweichungen würde weitere Produktentscheidungen oder verfügbare Release-Artefakte erfordern. Für den geprüften Linux-/262-Stand sind Build, Binärkompatibilität und die dokumentierten automatisierten Kernabläufe erfolgreich nachgewiesen.

## Nachprüfung der Automatik-Einstellungen

Separate persistierte Einstellungen und native DE/EN-Checkboxen entsprechen den Referenzdefaults automatic=true, onSave=true, liveMode=false und saveAfterPause=false. Bestehende gespeicherte Einstellungen behalten ihre vorhandenen Werte. Fehlende neue Felder erhalten die Referenzdefaults. Insbesondere aktiviert ein bisher gesetztes saveAfterPause allein keinen Live-Modus. Die Generationen, Anwendungsbindung, Trust-Prüfung und Snapshot-Invalidierung bleiben wirksam.

SVGLoader bleibt bestehen. Die öffentliche ImageLoader.loadFromStream-API wurde mit dem tatsächlichen Core-SVG geprüft und scheitert beim PNG-Header-Lesen. Die öffentlichen IconLoader-URL-APIs erfordern ein anderes Ressourcen- und Cachemodell. Ein gleichwertiger Austausch ohne zusätzliche Datei-/Cache-Lebensdauer wurde nicht nachgewiesen. Die zwei internen SVGLoader-Verwendungen bleiben als bekannte Plattformabhängigkeit bestehen. Prüfprotokolle liegen in build/logs/svg-public-api.txt und svg-public-probe.txt.

Nachprüfung abgeschlossen: 126 Tests ohne Fehler oder Skips, test buildPlugin erfolgreich. Protokoll build/logs/settings-verified.log. Plugin Verifier 1.411 meldet erneut Compatible für PS-262.10968.76 mit 8 deprecated, 6 experimental und 2 internal API usages. Bericht build/reports/settings-verifier/, Protokoll build/logs/settings-verifier.log. Aktuelles ZIP-SHA-256 d80be08fe5c7d9f8b6140cb75b1f51378c6cd5ec575eb09a0447474cbb1e323c. Die oben genannten früheren 125 Tests und ZIP-Prüfsumme dokumentieren den ursprünglichen Auditlauf. Die Automatik-Abweichung ist behoben. Das NO-GO bleibt aufgrund des fehlenden stabilen Core-0.4.0-Nachweises und der offenen interaktiven IDE-Abnahme bestehen.

## Korrektur der IDE-Kompatibilität

Die feste Obergrenze 262.* verhinderte die Installation auf PS-263.7307.352. Der Build setzt jetzt nur since-build=262. Die Kompilierung erfolgt weiter gegen das ältere 262-SDK. Damit werden keine unnötigen neueren API-Anforderungen eingeführt. Der Deskriptor im fertigen ZIP wurde auf die fehlende until-build-Angabe geprüft.

126 Tests bestanden ohne Fehler oder Skips. Paketbau und verifyPluginProjectConfiguration sind erfolgreich, die frühere Warnung zur Obergrenze entfällt. Nach dem unterbrochenen ersten Paketlauf wurde der vorhandene Einstellungs-Suchindex wiederverwendet. Protokolle liegen in build/logs/compatibility-build.log und compatibility-package.log.

Plugin Verifier 1.411 meldet für das identische fertige ZIP Compatible sowohl auf PS-262.10968.76 als auch auf PS-263.7307.352. Es verbleiben 8 bzw. 10 deprecated, jeweils 6 experimental und 2 internal API-Verwendungen. Detailberichte in build/reports/compatibility-verifier/, Protokoll build/logs/compatibility-verifier.log. Die bekannte SVGLoader-Abhängigkeit bleibt sichtbar. Weitere zukünftige Buildlinien benötigen erneut eine Binärprüfung und einen IDE-Smoke-Test. Eine offene Installationsgrenze allein belegt deren Laufzeitverhalten nicht.

## Praktische Editor- und UX-Nachprüfung

Die zuvor offene praktische Prüfung von Markierungen, Hover, Problems → File, Dateilinks und Editor-zu-Core-Lösung wurde inzwischen in einem geöffneten Symfony-Projekt auf PS-263.7307.352 durchgeführt und mit VS Code 0.1.0 verglichen. Korrekturen und beobachtete Grenzen stehen in [ux-editor-audit-2026-11-28.md](ux-editor-audit-2026-11-28.md). 128 Tests und Build erfolgreich, Plugin Verifier auf 262/263 jeweils Compatible. Der stabile Core-0.4.0-Release und die übrigen Plattform-/Monitorprüfungen bleiben durch diesen gezielten Lauf unbestätigt.
