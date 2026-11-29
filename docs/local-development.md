# Local development on Windows

The repository contains a React 19 / Vite 8 frontend in `frontend/`, a Spring Boot
4.1 API in `tracker/tracker/`, and a FastAPI service in `ai-service/`. The Java
project targets Java 17; this machine builds it with JDK 24 and Maven wrapper
3.9.16. PostgreSQL 16.14 is installed as the running `postgresql-x64-16` service.
Node 24.18.0, npm 11.16.0, and Python 3.12.5 were used for this setup.

## Start the application

Open three PowerShell terminals at `D:\live-municipal-works-tracker` and run one
command per terminal:

```powershell
.\scripts\start-local.ps1 ai
.\scripts\start-local.ps1 backend
.\scripts\start-local.ps1 frontend
```

Wait for the AI service's `Application startup complete` and the backend's
`Started TrackerApplication` messages, then open <http://localhost:5173>.
Use `localhost` consistently in the browser for the configured CORS and cookies.
Stop each foreground service with Ctrl+C. PostgreSQL remains a Windows service.

The launcher reads the ignored repository-root `.env` without evaluating its
contents. Use literal `NAME=value` entries (no quotes, shell expressions, or
multiline values); existing process environment variables take precedence.
Spring Boot does not automatically read this `.env` when started another way.
The recovered settings are `DB_USERNAME`, `DB_PASSWORD`, and `JWT_SECRET`.
No existing IntelliJ settings or credentials were changed. `.env.example` contains
placeholders only; never overwrite a working `.env` with it.

The launcher defaults the backend to schema **validation**, rather than the
repository's `ddl-auto=update`, and binds it to loopback. The defaults connect to
`jdbc:postgresql://localhost:5432/municipal_db`, serve the API on port 8080, and call
the AI service on `http://127.0.0.1:8000`. Optional configuration is documented in
`.env.example`. Upload paths are relative to the backend working directory unless
`UPLOAD_ROOT` is set. Authentication uses HttpOnly cookies plus CSRF; no frontend
JWT secret is required.

## Dependencies and checks

```powershell
cd D:\live-municipal-works-tracker\frontend
npm.cmd ci
npm.cmd test
npm.cmd run lint
npm.cmd run build
npx.cmd playwright install chromium
npx.cmd playwright test e2e/complaint-ui-fix.spec.js

cd D:\live-municipal-works-tracker\tracker\tracker
.\mvnw.cmd -B package

cd D:\live-municipal-works-tracker\ai-service
# Create only when no working environment exists; do not replace an existing one.
py -3.12 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe -m pip check
.\.venv\Scripts\python.exe -m pytest -q
```

For this CPU-only setup, the official PyTorch mirror was substantially faster
than PyPI. To install the matching CPU build before resolving the other packages:

```powershell
.\.venv\Scripts\python.exe -m pip install --upgrade pip
.\.venv\Scripts\python.exe -m pip install --no-deps --index-url https://download.pytorch.org/whl/cpu --timeout 60 --resume-retries 10 torch==2.8.0
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

The `2.8.0+cpu` build satisfies the existing `torch==2.8.0` requirement; no AI
requirement pins were changed. A GPU setup would need its appropriate PyTorch
build instead.

The large wheel download needed resumable transfers. The interrupted installation
was resumed from the cached wheel on October 11, 2026, using pip 26.2.1. The
completed Python 3.12 environment passed `pip check` with no broken requirements.
An exact installed-package inventory is saved locally in
`.codex-build/ai-installed-packages-20261011.txt`.

Python 3.11 cannot install the pinned NumPy 2.5.3. The Maven wrapper uses the
project-local `.mvn/repository` cache. Browser tests require their matching
Playwright Chromium installation. The `phase14-flow.spec.js` suite additionally
requires `E2E_CITIZEN_EMAIL`, `E2E_CITIZEN_PASSWORD`, `E2E_ADMIN_EMAIL`, and
`E2E_ADMIN_PASSWORD`; its administrator case expects a specific seeded project
and linked complaint, so it is not a generic test of an arbitrary local database.

## Database preparation and preservation

The existing database was backed up in PostgreSQL custom format to
`.codex-build/municipal_db-before-sync-20261010.dump`. Keep this file private;
it contains application data. Its restore was verified in the separate database
`municipal_verify_20261010`, used for integration tests.

The supplied `artifacts/codex/phase-15-safe-migration.sql` added the missing
`login_attempts` and `project_flags` tables and supporting indexes.
`scripts/local-issue-types-migration.sql` expands the two existing complaint
issue-type checks to accept all four current classes and all historical values.
Both scripts were applied together with `psql --single-transaction --set
ON_ERROR_STOP=1`. No rows were removed or rewritten. Existing counts remained:
6 users, 6 wards, 4 municipal projects, and 0 complaints.

For another database, back it up and inspect its schema before applying these
scripts. They are not a substitute for a migration system and assume the original
ward/user/project schema already exists. No Docker Compose setup or automatic
administrator bootstrap is present in this repository.

## Actual AI implementation

Inference uses the pinned CLIP ViT-B/32 encoder and the checked-in trained
512-to-4 linear head under `ai-service/models/four-class-clip/`. The four classes
are domestic trash, illegal parking, damaged signs, and potholes. Severity is a
separate zero-shot suggestion. Priority scoring and delay risk are rule-based.

Training code, dataset manifests, metrics, checkpoints, and cached base-model
files were preserved. No training, dataset preparation, or re-evaluation was run
against the research artifacts. The raw `archive/` dataset is not present on this
machine; it is not needed for inference but is needed to reproduce training.

## Git synchronization on October 10, 2026

Work remained in the existing checkout on `merge-test`. The initial working tree
was clean at `c9fec69`; local `main` was at `35976fa`. Fetch updated `origin/main`
to `2a43c33` and `origin/develop` to `f8e7353`. All nine missing commits reachable
from `origin/main` were merged in local commit `7277889`. The remote main already
includes develop. Both original local history and fetched remote history are
ancestors of the result. Local `main` was intentionally left where it was.

The only conflict was `.gitignore`, resolved by retaining both sets of rules.
`codex/backup-before-sync-20261010` preserves the starting branch tip. The existing
stash remains untouched. No clone, reset, rebase, force operation, or push occurred.

Local setup additions remain uncommitted for review. The only frontend dependency
change is the compatible `source-map-js` patch update from 1.2.1 to 1.2.2;
`npm audit` then reported zero vulnerabilities. No application or model logic was
changed during setup.

The existing Phase 14 E2E login selector was also corrected to target the email
input by type. Its former placeholder no longer exists in the implemented UI.

## Verification results

- Frontend: 8 unit tests, lint, and production build passed after the lockfile fix.
- Browser UI suite: all 6 tests passed after installing Chromium.
- Backend: full Maven package succeeded; 159 tests reported, 0 failures/errors,
  with the opt-in live AI test initially skipped. That live test then passed when
  explicitly enabled with `AI_LIVE_TEST_URL` and `AI_LIVE_TEST_IMAGE`.
- Real API integration in the restored verification database: registration,
  login, session, logout, HttpOnly cookie, CSRF, CORS, SockJS info, and the
  AI-offline 503 fallback passed.
- Real browser integration: login, session restoration after reload,
  authenticated WebSocket connection, and the citizen complaint list passed.
- The existing citizen Phase 14 browser test passed with real image preview and
  inference through Spring Boot. `Pothole.jpg` returned `POTHOLE`, `HIGH`
  confidence, approximately 95.66%, and suggested severity `HIGH`.
- The administrator Phase 14 fixture-specific test was not run: its credentials
  and exact seeded project/linked-complaint data are not supplied by this local
  database. This does not imply that workflow has been verified end-to-end.
- All 77 AI tests passed in the final isolated Python 3.12 environment on
  October 11, 2026 (11.94 seconds). The earlier Python 3.11 diagnostic run also
  passed. An initial restricted-process run stalled and was stopped; the full
  suite then passed outside the sandbox without application/test logic changes.
- The backend live-AI test passed again against that isolated environment:
  1 test, 0 failures/errors/skips. FastAPI `/health` and `/predict` returned 200.
- Backup restoration and real `municipal_db` startup/schema validation succeeded.
  The migration preserved existing row counts, and trained-model artifact hashes
  remained unchanged. The final October 11 audit is recorded below.

Logs are kept in `.codex-build/`, `tracker/tracker/build-verification.log`,
`tracker/tracker/live-ai-verification-20261011.log`, and
`ai-service/isolated-verification-20261011-detailed.log`.
The isolated verification database and its generated test accounts were retained
separately; the main database contains no test accounts or test complaints.

Remaining scope limits: raw training images are absent, the administrator fixture
test needs its documented seed data and credentials, and Java 24 emits dependency
deprecation warnings despite successful tests/build/startup. No significant
application change was needed.

## Final running state — October 11, 2026

The frontend, backend, and AI service were started using `scripts/start-local.ps1`
and left running for local use. PostgreSQL remains the existing Windows service.

| Component | Local address | Verified result |
|---|---|---|
| Frontend | http://localhost:5173 | HTTP 200 |
| Spring Boot API | http://localhost:8080/api/wards | Six existing wards |
| FastAPI | http://127.0.0.1:8000/health | `status: ok` |
| PostgreSQL | localhost:5432 / municipal_db | Schema validation passed |

No new migration was applied during the October 11 continuation. Root `.env`
was reused without modification. The source setup changes remain uncommitted;
the Git integration remains merge commit `7277889` on `merge-test`.

The final audit found **7 users, 6 wards, 4 projects, and 0 complaints**. The
additional user was created on October 10 after the earlier six-user audit and
was preserved. No generated `setup-...@example.test` verification accounts exist
in `municipal_db`; those remain confined to the verification database.

## Complaint lifecycle and demo checkpoint (November 2026)

The demo database now supports complaint updates and an explicit issue ward. Managers
can move a complaint from Submitted to Under review, then Work assigned after linking
work in the same ward, and finally Resolved with a photo. The reporter and authorized
managers can read its update history and protected evidence. Historical complaints
without an issue ward continue to use the reporter's ward. The supplied Laxmi Nagar
ward is labeled sample data and is not an authoritative ward boundary.

The SQL scripts `scripts/complaint-lifecycle-migration.sql`,
`scripts/complaint-ward-migration.sql`, `scripts/complaint-grouping-migration.sql`,
`scripts/complaint-link-audit-migration.sql`, and `scripts/project-types-migration.sql`
have been applied only to
`municipal_hod_demo_20261128`. Before starting this version against another database,
back it up, inspect its existing schema and status constraints, and apply the scripts
in a transaction only if appropriate. The original `municipal_db` was not migrated.

A checkpoint has been saved under `.codex-build/demo-checkpoints/20261130-003208-8241`.
It contains private demo data and uploads. To make another consistent checkpoint,
stop the demo backend and close other connections, then run:

```powershell
cd D:\live-municipal-works-tracker
.\scripts\demo-checkpoint.ps1 -Mode Save -UploadsPath 'C:\Users\shubh\Documents\Codex\2026-11-28\referenced-chatgpt-conversation-this-is-an-3\work\demo-uploads'
```

To restore a checkpoint without overwriting the current demo, run:

```powershell
.\scripts\demo-checkpoint.ps1 -Mode Restore -Checkpoint 'D:\live-municipal-works-tracker\.codex-build\demo-checkpoints\20261130-003208-8241'
```

The restore prints a new database name and a new upload folder. Use those values for
`SPRING_DATASOURCE_URL` and `UPLOAD_ROOT` before starting the backend, as described
above. Neither the current demo nor the original database is deleted or reset.
The checkpoint captures the demo as it stood when saved, including any labeled test
complaints, not an empty or automatically generated pristine dataset.

## Advisory decision support

New reports with the same issue type and issue ward, within 30 metres of an open
primary report created within the last 30 days, are automatically grouped. Reports
without valid coordinates or an issue ward stay separate; resolved reports are not
reopened automatically. Older existing reports are preserved without retroactive
regrouping. Every submission and its photo are retained, while management and the map
show one issue with a report count. Status and work links are shared by the group.
Managers can expand the individual reports and separate an incorrect match; its prior
history and evidence remain available, and the separated issue is excluded from future
automatic grouping. Location, type and time are only heuristics, so distinct nearby
issues may be grouped incorrectly.

For each supported issue type, the nearest sanctioned, in-progress, or delayed
project of the corresponding type within the same ward and 1 km is automatically
linked: pothole → road repair, domestic trash → waste collection, illegal parking →
parking enforcement, and damaged sign → traffic sign repair. OTHER is never matched
automatically. A new matching project can also link previously unlinked open issues.
Managers can create these four types of work from Complaint management. An officer can
manually unlink a project; the system does not automatically undo that correction.
Priority complaint volume and
ward comparison count grouped issues once; the report count separately reflects all
submissions.

In a project's map panel, **What if? Priority simulation** compares the existing
weighted score with hypothetical linked-complaint count and progress. The configured
formula and other current factors are unchanged; no database records are modified.
In particular, the highest existing complaint severity remains fixed even if the
hypothetical count is changed. This is a scenario, not a forecast.

The dashboard ward comparison shows recorded complaints, resolved counts, and the
median time from submission to the first recorded resolution update. Only resolutions
with valid timestamps are included in the median; their count is shown separately.
Ward officers see only their own ward. Reporting rates and access vary, so counts do
not measure underlying need, and small samples should not be used for conclusions.

For the demo, open Complaint management and locate **DEMO automatic grouping example:
first report**. It shows two reports and an automatically linked sample project. The
demo resolution photos and update notes are staged examples, not evidence of real repair.


## Group explanation, counts, and link history

Each grouped issue shows the number of report submissions and the number of distinct
reporter accounts. The individual reports panel explains same-ward and same-type
matching and shows the distance and submission dates; this is a rule-based match,
not proof that the reports are duplicates.

For work links, the manager-only history records automatic links and later manager
links, unlinks and corrections. Corrections retain the old and new work references,
manager identity, date, and required reason. History starts when the audit migration
is installed; earlier changes cannot be reconstructed. When a report is separated,
its new history records the separation and identifies the original issue as the place
where earlier link history remains.

The citizen location search searches saved project names and locations and the chosen
ward centre. It is not a comprehensive street or landmark geocoder. A supplied GeoJSON
ward polygon can be checked locally, but its source is not verified by this app; the
pin-on-boundary and missing/invalid-data cases require manual checking. Both demo wards
currently lack boundary polygons. Accurate official routing requires authoritative
boundary data with known provenance.


## Additional project types (November 2026)

Back up and inspect any target database before applying `scripts/project-types-migration.sql`
in a single transaction. It expands the project-type check without changing existing rows.
The migration was applied only to the local demo database; existing OTHER projects are not
reclassified. The four new mappings require a matching, non-closed project with coordinates;
when none exists, the complaint remains unlinked. Location and type rules are advisory and
can select an unrelated nearby project, so managers should verify links and use correction
history to change them when needed.
