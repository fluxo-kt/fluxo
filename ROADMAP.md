## Roadmap

### Now, in this order

* [ ] **Release 0.1.0.** Not started, and only the maintainer starts it. It needs neither Kotlin 2.5 nor a new
  fluxo-kmp-conf. Releasing before the Kotlin 2.5 move means 0.1.0 ships `macosX64`, `tvosX64` and `watchosX64`, and a later
  release removes them. It exceeds the monthly Central quota (AGENTS.md #37), as
  fluxo-io 0.2.0 does; releasing both in one month spends one grace period instead of two.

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
* [ ] **Move to Kotlin 2.5** (turns the pre-release lane green). In one change:
  * Drop `macosX64`, `tvosX64` and `watchosX64` (2.5.0 rejects an explicit call), their CHANGELOG entry under Removed, and the
    `-Pfluxo.kotlin` narrowing in the root build script.
  * On 2.5.0 only, suppress `CAN_BE_VAL` with a `KT-90674` comment on `subscriptionCount` and `resent` (`FluxoStore.kt`) and `wasResent`
    (`ChannelBasedIntentStrategy.kt`): a compiler false positive, gone on 2.5.20-Beta1. Never turn them into vals.
  * Run `apiDump` and `kotlinUpgradeYarnLock`: 2.5 orders class members differently in the `.d.ts` dumps.
  * On 2.5.20-Beta1, WASI needs a fix in fluxo-kmp-conf, which sets the target up: the component step fails for libraries (no `_start`), and
    `wasmWasiNodeTest` finds no tests. Kotlin asks to choose an environment such as `wasmtime()`; untested. Never switch off the no-tests
    failure, which would hide that the tests stopped.
  * Why it waits: fluxo-kmp-conf 0.23.1 cannot write verification metadata on 2.5 (it asks for an Intel macOS compiler that no longer
    exists). Its `dev` can.

### Later

* [ ] **Bring every CI lane under 5 minutes** (not a current priority while local builds stay fast). The Build OS jobs,
  the Kotlin pre-release lane and above all the benchmark job are far over it, so they give no feedback during
  ordinary work. First read where the time goes (each Build run publishes a Gradle build scan), then shard or cut what
  dominates. Never drop targets, tests or strict dependency verification to win time. The Dependabot baseline regeneration (`baselines.yml`) runs the full `build` graph so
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
