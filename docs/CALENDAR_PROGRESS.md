# Calendar 2.0 – Progress Log

Branch: `feat/calendar-2` (based on `feat/communication-modern` `631fe86`, the last fully tested
state; `main` stays at `6151946` + Part-A docs commit because of documented merge conflicts).

## Milestone 0 – Part A / setup (done, 20.12.2026)

- Part A1/A2/A3 documented in `docs/BRANCHES.md`: branch inventory, archive tags pushed,
  merge attempt into `main` aborted due to non-trivial conflicts, baseline on `631fe86`:
  263/263 tests, lint 0 errors / 27 warnings, assembleDebug + installDebug green.
- Part A4: `docs/STATUS.md` written; `AGENTS.md` points to both docs; docs synced onto this
  branch.
- Next: inspect real IServ calendar module (read-only), capture design reference, write
  `docs/CALENDAR_ISERV_FINDINGS.md`, `docs/CALENDAR_PROTECTED.md`, `docs/CALENDAR_DESIGN_DNA.md`.

## Open problems

- `main` still lacks Printing/Mail/Kanäle/Tagesband-Profile (documented conflict).
- Real IServ calendar DOM not yet inspected.
