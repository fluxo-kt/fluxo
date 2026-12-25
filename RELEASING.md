# Release instructions

Fluxo's libraries (`fluxo-core`, `fluxo-common`, `fluxo-data`) publish to **Maven Central via
the [Central Portal](https://central.sonatype.com/)**. Publishing is 100% [vanniktech
maven-publish](https://github.com/vanniktech/gradle-maven-publish-plugin) — the legacy OSSRH /
`oss.sonatype.org` path is retired (shut down 2025-06-30) and must not be reintroduced.

The single source of truth for the published version is the `version` key in
`gradle/libs.versions.toml`. Between releases it carries a `-SNAPSHOT` suffix and is published nowhere: JitPack serves any
commit (`README.md`).

## Prerequisites

- **The published `fluxo-kmp-conf` harness must already support this build stack.** CI builds a
  *fresh single-repo checkout* against the **published** plugin (not the local sibling — see the
  hermeticity note in `AGENTS.md`). If a release needs a harness change, that harness version must
  be released and the catalog pin bumped to it **first**, otherwise CI/release cannot reproduce the
  build. Verify with `curl` against `maven-metadata.xml` (see Verification).
- **Maintainer-provisioned Actions secrets**, set on the `fluxo-kt` organisation; a repository
  secret with the same name would override it. Outside contributor/agent access:

  | Secret | Purpose |
  |---|---|
  | `MAVEN_CENTRAL_USERNAME` / `MAVEN_CENTRAL_PASSWORD` | Central Portal **user token** (generate at central.sonatype.com → Account). |
  | `SIGNING_KEY` | ASCII-armored PGP **private** key block (the verbatim `-----BEGIN PGP PRIVATE KEY BLOCK-----…` text, real newlines). |
  | `SIGNING_PASSWORD` | Passphrase for `SIGNING_KEY`. |
  | `CODECOV_TOKEN` | Coverage upload (build.yml), unrelated to publishing. |

  To produce a CI-safe `SIGNING_KEY` value from a local keyring, use the harness's
  `export-release-signing-key.sh` (normalizes the armored block).

## Automatic

`release.yml` hands vanniktech the Central Portal credentials through `ORG_GRADLE_PROJECT_*` environment variables (the
plugin reads them as Gradle project properties).

### Releases — on a `vX.Y.Z` tag push

1. Set a non-snapshot `version` in `gradle/libs.versions.toml` (`version = "X.Y.Z"`), and rename
   `## Unreleased` in `CHANGELOG.md` to `## X.Y.Z (YYYY-MM-DD)`. In `README.md`, name `X.Y.Z` in the install
   instructions.
2. Commit all three (`build(release): X.Y.Z`).
3. Push the branch and wait for green CI on that exact commit: only CI runs the Linux and Windows builds.
4. Push a matching tag: `git tag vX.Y.Z && git push origin vX.Y.Z`.

`.github/workflows/release.yml` (trigger `tags: v*`) then:

- verifies all four release secrets are present and that `SIGNING_KEY` is a real PGP block;
- **verifies the tag matches the resolved project version** and is not a snapshot (fail-fast — a
  `v*` tag can never publish a mismatched or unsigned-snapshot artifact);
- runs the full release build (`apiCheck androidApiCheck build assemble check`);
- runs `publishAndReleaseToMavenCentral` (PGP-signed), which also promotes the Central Portal deployment;
- attests the published files (below) and creates the GitHub release.

> **A published version is final; a failed run is not.** Rerun the failed workflow on the same tag: it skips Central when
> the version is already there and still attests the files and creates the release. If the Central Portal deployment stalls in a
> `VALIDATED` (not `PUBLISHED`) state, finish it with the manual **Publish** button in the Central Portal UI, then rerun.
> Bump to the next version only to change what Central already serves.

## Manual

Before every tag, publish the candidate to a scratch repository and build consumers from it; nothing is uploaded
(AGENTS.md, "Before tagging ANY release", lists what to build):

```bash
# NEVER the real ~/.m2: other builds on the machine would pick the candidate up.
RELEASE=true ./gradlew publishToMavenLocal -Dmaven.repo.local=<scratch directory>
```

`publishAndReleaseToMavenCentral` is the upload-and-promote task the release workflow runs; prefer
the tag-driven workflow over invoking it by hand so the tag/version guard always runs.

The four layers publication depends on are AGENTS.md gotcha #27.

## Verification

```bash
# Released version visible on Central:
curl -s https://repo1.maven.org/maven2/io/github/fluxo-kt/fluxo-core/maven-metadata.xml
```

Always read the live `maven-metadata.xml` to learn the current published version — never assume it
from git, which can lead the published artifacts.

## Build provenance

GitHub signs an attestation for every published file with the release workflow's own identity. It proves that the file was
built by `release.yml` of this repository, which the PGP signature alone does not:

```bash
gh attestation verify fluxo-core-jvm-X.Y.Z.jar -R fluxo-kt/fluxo
```

## Dependency-verification metadata (build-side supply-chain)

`gradle/verification-metadata.xml` pins SHA-256 of every artefact in the resolved graph (direct +
transitive, across every KMP target's klib + every Android variant). CI verifies strictly: it refuses
any artefact whose hash isn't pre-recorded, so repo/CDN poisoning fails the build at resolve time,
before anything is built or published. Local builds only print mismatches (`gradle.properties` sets
`org.gradle.dependency.verification=lenient`; AGENTS.md gotcha #29 explains why), so a workstation
is not protected by this file.

### When to regenerate

Whenever the resolved graph changes:

- Catalog version bumps (`gradle/libs.versions.toml`)
- Build script dependency edits
- Wrapper bumps (`gradle-wrapper.properties`)
- New plugin additions

Dependabot Gradle PRs regenerate automatically via `.github/workflows/baselines.yml`, which pushes the result
and dispatches CI.
Human contributors run the same command
on macOS before pushing, and before cutting a release tag so the published graph matches the
resolved one:

```bash
./updateBaselines --deps-only   # metadata, dependency guard, yarn locks
./updateBaselines               # also API dumps
```

The script deletes the file first (Gradle's writer only appends, so stale versions would stay),
resolves the CI-identical graph including test-only configurations, every other host's Kotlin/Native, Node and Binaryen archives
(`resolveCrossHostToolchains`) and the Dokka generator that only release builds run
(`dokkaGeneratePublicationHtml`). Run it on macOS: Linux and Windows skip the Apple test and link
tasks, so their artefacts would go unpinned. Composite-mode dogfood is auto-disabled under `--write-verification-metadata` by
`settings.gradle.kts`, so the regen always captures the published harness graph.

If you skip the regen, every strict CI job fails fast with "Dependency verification failed for…" citing
the offending coordinate; a local build prints the same report and carries on. To see CI's verdict
locally, add `--dependency-verification strict`.

### No CI bypass

CI cannot run lenient: `settings.gradle.kts` fails a `CI=true` build that is not strict (only
metadata writes and the `-Pfluxo.kotlin` pre-release lane are exempt). An artefact blocked on CI is
unblocked by regenerating the metadata, never by flipping `verify-metadata` to `false` in the
checked-in file.
