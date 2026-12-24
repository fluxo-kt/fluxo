## Roadmap

### Now, in this order

* [ ] **Update every dependency to its latest stable release, in one batch.** First, because every later task builds and
  tests on the resolved graph. Covers the version catalog, the settings plugins, the GitHub Actions pins
  (`actions-up`) and the npm lock with its open Dependabot alerts. Not in the batch: Kotlin (blocked, below) and
  `kotlinCoreLibraries` (the consumer floor).
* [ ] **Run every fluxo-core test on every platform.** Many tests carry `@IgnoreJs`/`@IgnoreJvm`/`@IgnoreNative`
  for 2023 CI timeouts (the whole `IntentStrategyTest` is skipped on JS/Wasm, so intent strategies never run there);
  the notes above them cite a 2000 ms timeout that no longer exists and run logs that have expired. Re-enable each,
  reproduce any failure under load with a current stack trace, fix the cause (see `debugIntentLabel` for one such
  cause that was found), then delete the stale notes. Profile the suite too: some unit cases exceed 1 s only when run
  with their class (order or contention, not a fixed wait).
  * [ ] Write or delete the two empty tests in `ContainerExceptionHandlerTest` (`with_exception_handler_test_does_not_break`,
    `without_exception_handler_test_does_break`): their bodies are `TODO()`, so they check nothing.
  * [ ] Decide what debug checks must report when a parallel intent reads or updates the state more than once.
    `IntentStrategyGuardian.performStateAccessCheck` has an empty body, because `compareAndSet` legitimately accesses the
    state several times, and its test `intent_guardian_parallel_state_access_prevention` is ignored. The default `Direct`
    strategy is parallel, so a lost update from a read followed by a write goes unreported by default. Then implement
    the check and enable the test, or delete both.
  * [ ] **Replay intent cancellation and stale side-job completion.** The intent-strategy coverage above and the planned store event stream already distinguish bootstrap cancellation, side-job restart and undelivered effects. A scheduled coroutine test can order old-job completion before and after restart or shutdown through the real store. Assert the resulting state and delivery guarantees for the selected intent strategy. Compare hand-authored schedules using the test dispatcher with generated histories where the number of interacting operations justifies them. Keep per-target checks for behaviors the deterministic dispatcher bypasses.
    Source: [Deterministic Simulation Testing](https://martinfowler.com/articles/deterministic-simulation-testing.html). Vault: `06-topics/programming/Replay fault interleavings by controlling when effects become visible.md`.
* [ ] **Make the benchmark allocation gate trustworthy.** Bytes per op do not repeat for identical code: the reference
  commit's own `mvi_reducer` (avgt) row reads 440304 in some CI runs and 580304 in others, against a 1 % limit, so the
  gate only warns. Find what switches a row between allocation levels (suspected: JIT escape analysis differing per
  fork; rival: the workload itself varies), then compare a value that is stable per commit. Done when identical code
  passes repeated runs and a planted allocation per intent fails; then make the gate fail the job again.
* [ ] **Restore static analysis.** Detekt, Spotless and the harness lint setup are off:
  fluxo-kmp-conf enables them only with `setupVerification = true`, which the root build never sets
  (`enableSpotless = true` is inert without it). With the flag on, Spotless reformats a large share of the sources,
  detekt reports several hundred findings (mostly fluxo-core common code). fluxo-kmp-conf 0.16+ applies detekt 2.x
  (`dev.detekt`, alpha), which rejects 1.x keys in `detekt.yml` (`output-reports`, `style>UnusedPrivateMember`), so the
  config must be migrated and the catalog `detekt` 1.x pin re-checked. Plan: migrate the config, one reformat commit,
  fix real findings, baseline the rest with reasons.
* [ ] **Prepare the first release, 0.1.0.** It needs neither Kotlin 2.5 nor a new fluxo-kmp-conf. Correct the
  `CHANGELOG.md` toolchain versions, then publish to a scratch Maven repository and build a sample app for each platform
  family from it (no local project consumes fluxo-core yet). The tag itself waits for the maintainer. Releasing before
  the Kotlin 2.5 move means 0.1.0 ships `macosX64`, `tvosX64` and `watchosX64`, and a later release removes them.

### Blocked until the next fluxo-kmp-conf release

* [ ] **After the next fluxo-kmp-conf release whose tag contains `.github/actions/published-state`:** delete
  `actions-up-ignore` from that `uses:` line in `.github/workflows/release.yml` and run `actions-up` to pin the
  release. Until then the line stays on the verified dev commit SHA: actions-up would swap it for the newest
  release tag, which lacks the action (v0.23.1 predates it).
* [ ] **Make the Kotlin pre-release lane green on Kotlin 2.5.** It fails because Kotlin 2.5.0-RC2 reports "This 'var' property is never written to" (an error under `allWarningsAsErrors`) on vars that are written: `FluxoStore.kt` `subscriptionCount` (written by `+=` through the `StateFlow<Int>.plus` operator in `Util.kt`, no `plusAssign` exists) and `resent`, and `ChannelBasedIntentStrategy.kt` `wasResent` (both written inside `try` within a lambda). This is KT-90674 (false positive for a local var in an init block or property initializer), fixed only in 2.5.20, so 2.5.0 GA keeps it: when fluxo moves to 2.5.0, suppress that diagnostic on exactly these three vars with a `KT-90674` comment and drop the suppression on 2.5.20; never turn the vars into vals or restructure the code for it. The diagnostic is `CAN_BE_VAL` ("This 'var' property is never written to, it can be declared as 'val'", Kotlin 2.5.0 `FirErrorsDefaultMessages`). The move to 2.5.0 also waits for a fluxo-kmp-conf release after 0.23.1: `./updateBaselines` writes verification metadata through the published harness, and 0.23.1 fails that write on Kotlin 2.5 ("Could not find kotlin-native-prebuilt-2.5.0-macos-x86_64.tar.gz"; fixed on fluxo-kmp-conf `dev`). The same move drops `macosX64`, `tvosX64` and `watchosX64` (an explicit call fails on 2.5.0) under CHANGELOG Removed, and the `-Pfluxo.kotlin` narrowing in the root build script goes with them. The lane also fails `tsApiCheck` in all three modules, separately from `CAN_BE_VAL`: Kotlin 2.5 emits class members in another order, so the `.d.ts` dumps need one `apiDump` in the same move, while `fluxo-common` gets no `.d.ts` file at all and the check fails on the missing input (cause unknown; look in fluxo-bcv-js first).

### Later

* [ ] **Bring every CI lane under 5 minutes** (not a current priority while local builds stay fast). The Build OS jobs,
  the Kotlin pre-release lane and above all the benchmark job are far over it, so they give no feedback during
  ordinary work. First read where the time goes (each Build run publishes a Gradle build scan), then shard or cut what
  dominates. Never drop targets, tests or strict dependency verification to win time.
  Also: `build.yml` runs on both `push` (any branch) and `pull_request`, so every same-repo PR, Dependabot's included,
  builds twice on three OSes. The Dependabot baseline regeneration (`baselines.yml`) runs the full `build` graph so
  test-only artefacts get pinned; a resolve-only task over the test configurations would cut it, once proven to pin
  the same set on a cold cache.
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
