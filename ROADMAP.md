## Roadmap

### Now, in this order

* [ ] **Release 0.1.0.** The version, changelog date and README install steps are set; if the tag lands on another day, correct the changelog date first. The maintainer pushes `dev`, waits for green CI on that commit (it alone runs Linux and Windows), then tags
  it (`RELEASING.md`). It needs neither Kotlin 2.5 nor a new
  fluxo-kmp-conf. Releasing before the Kotlin 2.5 move means 0.1.0 ships `macosX64`, `tvosX64` and `watchosX64`, and a later
  release removes them. The Central quota does not stop this release. The upload is 66 publications, 372 files before signatures and
  checksums, about 1,490 with them (estimated at one signature and two checksums per file), over the monthly Central threshold of about 1,167 that fluxo-io 0.2.0 also exceeds
  (its `ROADMAP.md`), but a first month over it only starts a 30-day grace period; Sonatype refuses releases that are still over when it ends, and resets it after two
  months under (central.sonatype.org/publish/maven-central-publishing-limits, read 2026-12-25). So the risk is fluxo-io 0.2.0 in a later month: release it in the same month, or ask Sonatype
  for a higher limit first, which it offers to open-source projects.

### Blocked until the next fluxo-kmp-conf release

* [ ] **After the next fluxo-kmp-conf release whose tag contains `.github/actions/published-state`:** delete
  `actions-up-ignore` from that `uses:` line in `.github/workflows/release.yml` and run `actions-up` to pin the
  release. Until then the line stays on the verified dev commit SHA: actions-up would swap it for the newest
  release tag, which lacks the action (v0.23.1 predates it).
* [ ] **After the fluxo-kmp-conf release that contains `3f428e9` and `367a4b0` (Spotless ordered after `dependencyGuard`, `.swiftpm-locks/` skipped):** delete the `tasksWritingWhereSpotlessReads`
  lines in the root `build.gradle.kts` and the `--no-daemon` advice in `.editorconfig` and AGENTS.md gotcha #32. Its `dev`
  already re-reads an edited `.editorconfig`.
* [ ] **After moving the pin to fluxo-kmp-conf 0.24.0:** delete `licenseRef`, `licenseFiles`, the two archive rules that pack them and
  `licenseName`/`licenseUrl` from the root `build.gradle.kts`. That release packs LICENSE and NOTICE into every jar, klib and AAR and
  fills the POM license from LICENSE itself. Before the commit, publish to a scratch repository and read both from the files.
* [ ] **Make the Kotlin pre-release lane green on Kotlin 2.5.** Three separate causes, and the lane builds the newest pre-release, so which ones show depends on the version it picks. **(1) Up to 2.5.0 only:** Kotlin reports "This 'var' property is never written to" (an error under `allWarningsAsErrors`) on vars that are written: `FluxoStore.kt` `subscriptionCount` (written by `+=` through the `StateFlow<Int>.plus` operator in `Util.kt`, no `plusAssign` exists) and `resent`, and `ChannelBasedIntentStrategy.kt` `wasResent` (both written inside `try` within a lambda). This is KT-90674 (false positive for a local var in an init block or property initializer), fixed only in 2.5.20, so 2.5.0 GA keeps it: when fluxo moves to 2.5.0, suppress that diagnostic on exactly these three vars with a `KT-90674` comment and drop the suppression on 2.5.20 (the lane no longer reports it on 2.5.20-Beta1); never turn the vars into vals or restructure the code for it. The diagnostic is `CAN_BE_VAL` ("This 'var' property is never written to, it can be declared as 'val'", Kotlin 2.5.0 `FirErrorsDefaultMessages`). The move to 2.5.0 also waits for a fluxo-kmp-conf release after 0.23.1: `./updateBaselines` writes verification metadata through the published harness, and 0.23.1 fails that write on Kotlin 2.5 ("Could not find kotlin-native-prebuilt-2.5.0-macos-x86_64.tar.gz"; fixed on fluxo-kmp-conf `dev`). The same move drops `macosX64`, `tvosX64` and `watchosX64` (an explicit call fails on 2.5.0) under CHANGELOG Removed, and the `-Pfluxo.kotlin` narrowing in the root build script goes with them. **(2) WASI, seen on 2.5.20-Beta1:** `compileProductionExecutableKotlinWasmWasiComponentize` fails in all three modules ("failed to encode a component from module", the core module "has no export named `_start`", because the libraries have no `main` and the WASI command adapter expects one), and `wasmWasiNodeTest` fails in fluxo-core and fluxo-data because it discovers no tests. Kotlin also warns that no WebAssembly WASI environment is chosen and names `wasmtime()`; whether choosing one brings the tests back is untested. The WASI target is set up by fluxo-kmp-conf, so the fix belongs there; never pass the lane by turning off the no-tests failure, which would hide that the WASI tests stopped running. **(3)** The lane also fails `tsApiCheck`: Kotlin 2.5 emits class members in another order, so the `.d.ts` dumps need one `apiDump` in the same move, plus one `kotlinUpgradeYarnLock`. The fluxo-kmp-conf `dev` build was tried on Kotlin 2.5.0: the metadata write works and `fluxo-common` gets its `.d.ts` file, which it did not on 0.23.1.

### Later

* [ ] **Bring every CI lane under 5 minutes** (not a current priority while local builds stay fast). The Build OS jobs,
  the Kotlin pre-release lane and above all the benchmark job are far over it, so they give no feedback during
  ordinary work. First read where the time goes (each Build run publishes a Gradle build scan), then shard or cut what
  dominates. Never drop targets, tests or strict dependency verification to win time.
  Also: `build.yml` runs on both `push` (any branch) and `pull_request`, so every same-repo PR, Dependabot's included,
  builds twice on three OSes. The Dependabot baseline regeneration (`baselines.yml`) runs the full `build` graph so
  test-only artefacts get pinned; a resolve-only task over the test configurations would cut it, once proven to pin
  the same set on a cold cache.
* [ ] **Clear the last npm alerts (glob 10, minimatch 9; test tooling only, never shipped).** Mocha 11 and karma-webpack
  hold them below the patched majors; the yarn resolutions comment in `build.gradle.kts` says what a fix must respect.
* [ ] **Measure what fluxo-core adds to a consumer's Kotlin/Wasm app.** fluxo publishes klibs, so its Wasm cost appears only in the consumer's linked `.wasm`, and nobody has measured it. Build one minimal store for `wasmJs` with and without fluxo and record the difference, compressed. If it matters, what this library can change is reachability: a strategy, guardian or debug decorator that a default `FluxoSettings` refers to is linked into every app, used or not. Post-link shrinkers are no substitute today: [wasmshake](https://github.com/sudo-kw/wasmshake) cannot read Kotlin/Wasm output (no WasmGC support at `4941b31`); that part is tracked in fluxo-kmp-conf's roadmap under "Research (not scheduled)". Evidence: Vault `02-library/01-oss/dev-and-build-tooling/wasmshake.md` and `06-topics/programming/Profile-guided binary debloating.md`.
* [ ] **Store event stream** (`FluxoEvent` flow plus an interceptor hook in the store setup). Planned events, each to
  get a test once it exists: bootstrapper cancelled, side-job error (with its key and whether it was a restart),
  side effect undelivered (CONSUME and RECEIVE strategies with a conflated buffer).
* [ ] Support new Kotlin `AutoCloseable` interface
  ([since Kotlin 1.8.20](https://kotlinlang.org/docs/whatsnew-eap.html#experimental-support-for-autocloseable-interface-in-standard-library),
  [Android API level 19](https://developer.android.com/reference/java/lang/AutoCloseable))
* [ ] sideJob helpers for logic called on a specific state or side effect (see _Kotlin-Bloc_).
* [ ] [SAM: State-Action-Model](https://sam.js.org/), composable
  * [ ] functions as first-class citizens
* [ ] Store to Store connection
* [ ] FSM: Strict finite-state machine style with edges declaration
* [ ] SideJobs registry/management API
* [ ] [Partial state change with effect](https://github.com/uniflow-kt/uniflow-kt/blob/master/doc/notify_update.md)
* [ ] Debug checks
* [ ] \(Optional) Java-friendly API
* [ ] Compose integration tests, examples and docs
* [ ] ViewModel integration tests, examples and docs
* [ ] SavedState (android state preservation) integration tests, examples and docs
* [ ] [Essenty](https://github.com/arkivanov/Essenty) integration tests, examples and docs
* [ ] Compose Desktop (JetBrains) integration tests, examples and docs
* [ ] Rx* libraries integration tests, examples and docs
* [ ] LiveData integration tests, examples and docs
* [ ] [Arrow](https://arrow-kt.io/) integration tests, examples and docs
* [ ] Time-travel (MviKotlin, Ballast, Flipper integration)
* [ ] Logging module
* [ ] Unit test library
  * [ ] Espresso idling resource support
* [ ] DI support tests, examples and docs
* [ ] JS/TS usage examples and NPM publication
* [ ] [State graph tools](https://github.com/Kontur-Mobile/VisualFSM#tools-of-visualfsm)
  * [ ] Get unreachable states, build an Edge List, build states Adjacency Map.
  * [ ] App containers aggregation for graph tools
* [ ] Analytics/Crashlytics integration
* [ ] Orbit, MVI Kotlin, etc. migration examples and tests for migration helpers.
* [ ] Documentation and examples
* [ ] \(Optional) Undo/Redo
* [ ] \(Optional) Stores synchronization
