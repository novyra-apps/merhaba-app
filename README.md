# MERHABA

Random video chat for adults. Monorepo.

- `apps/android`: Android app (current 0.2.0 pilot code, being migrated phase by phase)
- `apps/server`: new TypeScript backend (foundation only: config, migrations runner, health endpoint)
- `apps/admin`: admin dashboard (foundation only)
- `db/migrations`: SQL schema, applied in order
- `infra`: local development files

Status: phase 02 (foundation). Nothing here is deployed. The running pilot server is still the old `marhaba-server`.

## Run the checks
    cd apps/server && npm ci && npm test      # schema and safety-rule tests run on an in-process Postgres (PGlite)
    cd apps/admin  && npm ci && npm test && npm run build
    cd apps/android && gradle :app:testDebugUnitTest   # needs JDK 17 and the Android SDK
The Gradle wrapper jar is not included. Use a local Gradle 8.4 or the CI action.
Signing keys are never stored in the repo (see apps/android/SIGNING.md).
