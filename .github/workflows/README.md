# CI/CD Pipeline

This directory contains GitHub Actions workflows for continuous integration and deployment.

## Workflows

### ci-cd.yml

Main CI/CD pipeline that runs on every push and pull request.

#### Triggers

- **Push**: `main`, `develop` branches
- **Pull Request**: to `main`, `develop` branches

#### Jobs

##### 1. build-and-test

Runs on every push and PR:

- ✅ Checkout code
- ✅ Set up Java 21 (Temurin) and Node.js 24
- ✅ Start a PostgreSQL 16 service for the end-to-end run
- ✅ Install frontend dependencies (`npm ci`)
- ✅ Check frontend types (`npm run type-check`)
- ✅ Run frontend linting (`npm run lint`)
- ✅ Run frontend unit tests (`npm test -- --run`)
- ✅ Build frontend (`npm run build`)
- ✅ Run backend tests (`./gradlew test`)
- ✅ Build complete application (`./gradlew clean build -x test`)
- ✅ Run end-to-end tests (`npm run test:e2e`), which start the backend themselves
- ✅ Upload test reports as artifacts, plus the Playwright report and traces on failure
- ✅ Upload JAR artifact

**Artifacts** (retained 30 days):

- `test-reports`: Backend test reports and frontend coverage
- `playwright-report`: End-to-end report and failure traces (only on failure)
- `issue-tracker-snapshot`: Built JAR file

##### 2. deploy-snapshot

Runs only on push to `main` or `develop` after successful build-and-test:

- ✅ Rebuild application
- ✅ Log in to GitHub Container Registry (ghcr.io)
- ✅ Build Docker image
- ✅ Push Docker image with tags:
  - `snapshot` (default branch only)
  - `<branch-name>` (all pushed branches)
  - `<branch>-<commit-sha>` (all commits)
- ✅ Create build summary

> **Note:** Snapshot builds deliberately do **not** publish a `latest` tag. `latest`
> is reserved for published releases — see `release.yml` and `RELEASE.md`.

### release.yml

Runs when a GitHub Release is **published** (not on tag push alone).

- ✅ Extract version from the tag (`v1.2.3` → `1.2.3`)
- ✅ Build with that version: `./gradlew :backend:build -Pversion=<version> -x test`
- ✅ Rename the JAR to `issue-tracker-<version>.jar` and attach it to the Release
- ✅ Build and push Docker images tagged `<version>`, `<major>.<minor>`, `<major>` and `latest`
- ✅ Create a release summary

The full release procedure is documented in **RELEASE.md** in the repository root.

## Docker Image

Images are pushed to the GitHub Container Registry:

```
# from snapshot builds (ci-cd.yml)
ghcr.io/freefair/issue-tracker:snapshot
ghcr.io/freefair/issue-tracker:main
ghcr.io/freefair/issue-tracker:main-<sha>

# from published releases (release.yml)
ghcr.io/freefair/issue-tracker:1.2.3
ghcr.io/freefair/issue-tracker:1.2
ghcr.io/freefair/issue-tracker:1
ghcr.io/freefair/issue-tracker:latest
```

### Pulling the Image

```bash
# Latest released version
docker pull ghcr.io/freefair/issue-tracker:latest

# Current development snapshot
docker pull ghcr.io/freefair/issue-tracker:snapshot

# Run the container (requires a PostgreSQL database, see README.md)
docker run -p 8080:8080 ghcr.io/freefair/issue-tracker:latest
```

### Image Details

- **Base Image**: `eclipse-temurin:21-jre-alpine`
- **Size**: Optimized with Alpine Linux
- **User**: Non-root user (`appuser`)
- **Health Check**: Automatic health checks on `/actuator/health`
- **JVM Options**: Container-aware, G1GC, 75% max RAM

## Environment Variables

Both workflows share the following environment variables:

- `REGISTRY`: GitHub Container Registry (`ghcr.io`)
- `IMAGE_NAME`: Repository name (`${{ github.repository }}`)
- `JAVA_VERSION`: Java version (`21`)
- `NODE_VERSION`: Node.js version (`24`)

## Permissions

`ci-cd.yml` requires:

```yaml
permissions:
  contents: read
  packages: write
```

`release.yml` additionally needs `contents: write` to attach the JAR to the Release.

## Security

- ✅ Docker image runs as non-root user
- ✅ Uses official Eclipse Temurin base image
- ✅ Minimal Alpine Linux base
- ✅ No secrets exposed in logs
- ✅ GITHUB_TOKEN used for registry authentication

## Testing Locally

To test the workflow locally before pushing:

### 1. Build and Test

```bash
# Frontend
cd frontend
npm ci
npm run lint
npm test -- --run
npm run build

# Backend
cd ..
./gradlew test
./gradlew clean build
```

### 2. Build Docker Image

```bash
./gradlew clean build -x test
docker build -t issue-tracker:local .
```

### 3. Run Container

```bash
docker run -p 8080:8080 issue-tracker:local
```

### 4. Test Health

```bash
curl http://localhost:8080/actuator/health
```

## Troubleshooting

### Build Fails on Frontend Tests

- Check `npm test` locally
- Review test reports in artifacts
- Ensure Node.js version matches (24; `package.json` enforces `>=24`)

### Build Fails on End-to-End Tests

- Download the `playwright-report` artifact and open the trace of the failed test:
  `npx playwright show-trace trace.zip` replays the run frame by frame
- Reproduce locally with a database: `docker run -d -e POSTGRES_PASSWORD=postgres
-e POSTGRES_USER=postgres -e POSTGRES_DB=issuetracker -p 5432:5432 postgres:16-alpine`,
  then `npm run test:e2e`
- Drag failures are usually about _where_ the pointer grabs the card, not about
  the drag itself — see the comments in `e2e/helpers/drag.ts`

### Build Fails on Backend Tests

- Check `./gradlew test` locally
- Review test reports in `backend/build/reports/tests/`
- Ensure Java version matches (21)

### Docker Push Fails

- Verify `packages: write` permission is set
- Check GitHub Container Registry settings
- Ensure repository allows package publishing

### Release JAR Upload Fails

- The rename step expects Gradle to produce `backend-<version>.jar`; a mismatched
  `-Pversion` and tag name breaks it
- `fail_on_unmatched_files: true` makes this fail loudly rather than silently

### Image Pull Fails

- Verify you're authenticated: `echo $GITHUB_TOKEN | docker login ghcr.io -u USERNAME --password-stdin`
- Check image exists: `docker pull ghcr.io/freefair/issue-tracker:snapshot`
- Verify image visibility (public/private)

## Future Enhancements

- [x] Add end-to-end tests to CI (Playwright, `frontend/e2e/`)
- [x] Add accessibility tests (axe-core, part of the end-to-end suite)
- [x] Add `npm run type-check` as a CI step
- [ ] Run the end-to-end suite against Firefox and WebKit as well
- [ ] Add code coverage reporting
- [ ] Add performance testing
- [ ] Add security scanning (Trivy, Snyk)
- [ ] Add automatic changelog generation
- [ ] Add staging deployment
- [ ] Add production deployment with approval
