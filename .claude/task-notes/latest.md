# Task: Merge remote+local, fix vulns, repair CI

**Started:** 2026-08-04
**Last update:** 2026-08-04 11:53

## Scope
main synced with origin, 0 npm vulns, CI green again

## Progress

## Decisions

- **Merge instead of rebase for the 21/3 divergence** (2026-08-04): Keeps commit hashes and the dependabot PR merge intact; merge-tree proved it conflict-free

- **Fix the CLS flake by delaying the measurement, not by raising the threshold** (2026-08-04): Repro showed the drag contributes a constant 0.0459; the excess came from page-load shifts leaking into the measurement window

## Open

- [ ] CI uploads no test reports: 'No files found' for backend/build/reports/tests/ and frontend/coverage/

- [ ] Layout-shift threshold duplicated: backlog-dnd.spec.ts:170 and board-dnd.spec.ts:84 hardcode 0.1 instead of using MAX_LAYOUT_SHIFT/expectNoLayoutShift

## Next session
