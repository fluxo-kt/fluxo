# Changelog

## Unreleased

### Breaking changes (consumer-facing)

- **The license is now [MITNC 1.1](LICENSE) (MIT + No Capture), was Apache-2.0.** Everyone may use, change and
  sell the library except the AI labs that section 2(a) excludes.
- **JDK 17+ required at runtime** (was Java 8). Class-file major version 61.
  Bytecode targets Java 17; consumers on older JREs cannot load the artefacts.
- **Kotlin floor: 2.3 for JVM/Android, 2.4 for JS/Wasm/Native** (was 1.8). Built with
  Kotlin 2.4.21. JVM/Android artefacts use language/API 2.3 and declare stdlib 2.3.21,
  so Kotlin 2.3 consumers keep their stdlib. Klib-based targets (JS, Wasm, Native) carry
  the compiler's klib ABI, which an older Kotlin compiler cannot read.
- **Android `minSdk = 21`** (was 9). Devices below API 21 are no longer
  supported.
- **Debug checks are off by default in JVM production.** Plain JVM used to enable `debugChecks`
  everywhere, and a failed check closes the store. They are now on only with assertions enabled
  (`-ea`), as in Gradle and Maven tests. Set `debugChecks = true` to keep them on elsewhere.
- **Coroutines context-key migration.** `coroutineContext[CoroutineDispatcher]`
  is deprecated by `kotlinx.coroutines 1.11+`; use
  `coroutineContext[ContinuationInterceptor]` instead. Same JVM key under the
  hood; the deprecation is to align with the multiplatform contract.

### Fixed

- **`Fifo` waits for a suspended intent before starting the next one**, as documented. It
  used to start the next intent as soon as the current one suspended, so intents
  interleaved, and cancelling one erased the updates made meanwhile. An intent that never
  finishes now blocks the later ones: use `Parallel`, `Direct` or `Lifo` where that hurts.
- **Debug checks catch lost updates in parallel strategies** (`Direct`, the default,
  included): `value = …` throws when another intent changed the state after this one read
  it. Use `updateState { }`, which reads and writes atomically.
- **Debug checks no longer render lambda intents through kotlin-reflect.** With
  `debugChecks` on and kotlin-reflect on the classpath, every
  lambda intent's coroutine name called the lambda's `toString()`, which renders its
  signature through full reflection: 0.5–2 s on first use. Coroutine names and guardian
  errors now show the lambda's class name, which also points at its source; so do lambdas
  captured by an intent and listed in its debug label.
- **Debug checks no longer hide a bootstrapper's own error.** When a bootstrapper failed, or the store was closed while it
  was still running, before it had used the store, the reported error was "Bootstrapper behavior was not safe".
- **Restarting a side job cancels its lazy predecessor.** A side job created with `CoroutineStart.LAZY` and not started yet
  was forgotten as soon as any other side job was launched, so it could still run later beside its replacement.
- **`FluxoResult.map` and `mapCatching` keep the loading, cached and not loaded states**, as documented. They used to turn
  each of them into a success.
- **Android apps minified with R8 build.** R8 failed with `Missing class javax.annotation.concurrent.ThreadSafe`:
  `@ThreadSafe` and `@NotThreadSafe` in `kt.fluxo.core.annotation` are now ordinary annotations, no longer aliases
  of classes the library does not ship.
- **The JS artefacts no longer ask for `kotlin-dom-api-compat`**, a browser library Fluxo does not use.
- **`fluxo-core` exposes kotlinx-coroutines (1.11.0) as an API dependency.** Its public
  types (`Store` is a `StateFlow` and `CoroutineScope`) come from coroutines, which consumers
  previously had to declare themselves or fail with `Unresolved reference 'kotlinx'`.

### Added

- **wasmWasi target.** `fluxo-common`, `fluxo-core` and `fluxo-data` publish
  `-wasm-wasi` artefacts for WASI runtimes, which need no JS environment (tests
  run on Node's WASI).
- **API docs in release javadoc jars.** Release artefacts publish Dokka-generated HTML
  docs (with source links to the release tag) instead of an empty javadoc jar.
- **Signed build provenance.** `gh attestation verify <file> -R fluxo-kt/fluxo` proves that a release artefact was built by
  this repository's release workflow.
- **Any commit via JitPack**: `com.github.fluxo-kt.fluxo:<module>:<commit>` from
  `https://jitpack.io`, every target included (see `README.md`).
