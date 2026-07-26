# Task: Doku-Aktualisierung + Abschluss Frontend-Refactoring

**Started:** 2026-07-26
**Last update:** 2026-07-26 12:35

## Scope
Doku beschreibt Ist-Zustand; genau ein API-Client im Frontend (Feature-Services gegen echte Backend-Routen); Drag&Drop-Verhalten unveraendert

## Progress

## Decisions

- **TaskSearch nutzt searchService als API-Fassade; features/search query-parser/use-search/search.types geloescht** (2026-07-26): query-parser liefert Board-NAMEN, Suchendpunkt braucht UUID - stures Umstellen haette die Suche zerstoert und die Autocomplete verschlechtert. Echte Duplikation lag bei Endpunktwahl + Tag/Status-Filterung, nicht beim Parsing.

## Open

## Next session
