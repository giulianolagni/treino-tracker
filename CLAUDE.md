# Treino Tracker

Offline-first strength training app, with a Brazilian Portuguese UI, for Android (`:mobile`) and Wear OS
(`:wear`). Shared code lives in `:shared`. Both apps depend on `:shared` and never on each other.

## Commands

On Windows (PowerShell), replace `./gradlew` with `.\gradlew.bat`.

```bash
bash scripts/check.sh                  # repo checks + unit tests
./gradlew :mobile:testDebugUnitTest    # a single module
./gradlew lintDebug :mobile:assembleDebug :wear:assembleDebug
```

CI also runs lint and the debug and release builds. Use JDK 17, as CI does. On Windows, if `clean` fails
with `Unable to delete directory`, run `.\gradlew.bat --stop` first: the daemon keeps the JARs locked.

## Definition of done

- `bash scripts/check.sh` passes. Changes to resources, manifests or Gradle files also pass lint and the
  debug builds, which the script does not run.
- New or fixed behavior has a test.
- Anything that only a real device can prove (watch sync, upgrading over v1.0.0) is reported as not
  verified.

## Wearable Data Layer

Google Play Services only delivers data between apps with the same `applicationId`
(`com.giuliano.treinotracker`) and the same signature. If either differs, everything compiles and sync
fails silently.

- The `namespace` values differ on purpose; the `applicationId` values cannot. Do not use
  `applicationIdSuffix`.
- Both release builds are signed from the same `keystore.properties` or the `KEYSTORE_*` and `KEY_*`
  variables. Without a keystore, release falls back to the debug key: fine for CI, but not for
  distribution, because it cannot update an installed app.
- Build both debug APKs on the same machine, since each machine has its own `debug.keystore`.
- The `:wear` `versionCode` uses the `1_000_000+` range because the Play Store requires unique codes
  within a package. Increment both on every release.
- Paths and capabilities live in `WearProtocolConstants.kt`. Phone and watch update at different times,
  so an incompatible message change increments `PROTOCOL_VERSION`.

## Database (Room)

v1.0.0 is already installed with schema 1, and the phone holds the only copy of the workout history
(`allowBackup="false"`). An entity change without a migration passes the tests, which create the database
from scratch, and crashes the app on upgrade. Therefore:

- Do not change `mobile/schemas/**/1.json`: it describes the database on users' devices.
- When changing an entity, increment `version` in `TreinoDatabase`, write the `Migration`, test it from
  the previous schema with data, and commit the newly generated JSON.
- Do not use `fallbackToDestructiveMigration`: it erases the history instead of migrating it.

## Conventions

- In `:wear`, use Wear Compose Material, not `androidx.compose.material3`: phone components are not
  designed for small round screens.
- User-facing text is natural Brazilian Portuguese and lives in `res/values/strings.xml`. The app has no
  other language.
- Use a pure black background to save battery on AMOLED screens.
- Local data is the source of truth, and workouts work without a network. The only exception is the
  optional backup upload over HTTP.
- Versions live in `gradle/libs.versions.toml` and form a compatible set: update them together. AGP 8.7.x
  does not work with Gradle 9.

## Git & Commits

- Write commit messages, PR titles and descriptions, and documentation in English, using Conventional
  Commits (`feat:`, `fix:`, `chore:`, `ci:`, `docs:`, `refactor:`, `test:`).
- This applies going forward: never rewrite existing history to translate old commits.
- Never add `Co-Authored-By` trailers or AI tool footers.

## Autonomous Delivery

- Complete tasks end-to-end on a feature branch: run local checks, commit, push, open a PR
  (`gh pr create`), wait for CI (`gh pr checks --watch`), merge once it is green
  (`gh pr merge --merge --delete-branch`), then sync local `main`
  (`git switch main && git pull origin main`).
- Do not hand the user a list of `!` shell commands for routine git, PR, merge or release steps that
  `.claude/settings.json` allows. Stop and ask only when CI still fails after fix attempts, a destructive
  operation is genuinely needed, or an explicit safety rule blocks the action.
