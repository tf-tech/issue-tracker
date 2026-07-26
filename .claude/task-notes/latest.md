# Task: E2E-Suite mit Playwright, Aufraeumen, kleine Fixes

**Started:** 2026-07-26
**Last update:** 2026-07-26 14:00

## Scope
Alle Features inkl. dnd (Maus+Tastatur) durch E2E abgedeckt, Layout-Spruenge messbar ausgeschlossen, task-filters in Views eingezogen, Lint/Config-Altlasten weg

## Progress

- 2026-07-26 13:39 — dnd-Ursache: @dnd-kit PointerSensor blockt Drags auf echten <button>-Elementen (unsichtbarer Hover-Action-Button ueberlappt Kartenmitte) und verlangt ohne Handle 200ms Delay. Drag-Helfer bedient beides - 21/21 stabil

- 2026-07-26 13:58 — BEFUND (App, nicht Test): Im Board-View faengt der unsichtbare Hover-Action-Button 'To Backlog' auch Klicks auf dem Kartentitel ab -> Task wandert in den Backlog statt Modal zu oeffnen. Im Backlog-View korrekt. Belegt per E2E-Diagnose.

- 2026-07-26 14:00 — BEFUND (App): Archiv-Restore existiert nicht im UI. ArchiveView rendert TaskCardView ohne actionButton, TaskModal zeigt Status nur als Text - kein Statuswechsel moeglich. FEATURES.md und README versprechen 'Restore tasks to active columns'.

## Decisions

## Open

## Next session
## Decisions

## Open

## Next session
