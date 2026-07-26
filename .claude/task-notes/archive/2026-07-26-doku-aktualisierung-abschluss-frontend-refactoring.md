# Task: Doku-Aktualisierung + Abschluss Frontend-Refactoring

**Started:** 2026-07-26
**Last update:** 2026-07-26 12:56

## Scope
Doku beschreibt Ist-Zustand; genau ein API-Client im Frontend (Feature-Services gegen echte Backend-Routen); Drag&Drop-Verhalten unveraendert

## Progress

- 2026-07-26 12:56 — Browser-Verifikation gruen: Board-/Backlog-Drag inkl. Kategoriewechsel und null-Detach, Kategorie-Reorder, Suche (beide Endpunkt-Zweige), Board-Update - alle ueber Feature-Services, keine Konsolenfehler

## Decisions

- **TaskSearch nutzt searchService als API-Fassade; features/search query-parser/use-search/search.types geloescht** (2026-07-26): query-parser liefert Board-NAMEN, Suchendpunkt braucht UUID - stures Umstellen haette die Suche zerstoert und die Autocomplete verschlechtert. Echte Duplikation lag bei Endpunktwahl + Tag/Status-Filterung, nicht beim Parsing.

## Open

## Next session
