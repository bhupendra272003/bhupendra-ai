# Android runtime device profile collection

Milestone 37 adds a local Android adapter that reads the minimum device-capacity
values needed by the runtime readiness evaluator.

## Values collected

- Android API level
- First supported CPU ABI reported by Android
- Currently available RAM
- Currently available bytes in the app-private files directory

The adapter uses Android platform APIs only. It does not request network access,
read device identifiers, inspect installed applications, access contacts, or
collect location. Values are read on demand and are not persisted or uploaded.

## Integration

Create an `AndroidRuntimeDeviceProfileProvider` using the application context,
then call `collect()` to obtain a `RuntimeDeviceProfile`. Pass that profile to
`RuntimeReadinessEvaluator.evaluate(profile, modelRequirements)`.

The collector is separated from the Android APIs through
`RuntimeDeviceMetricsSource`, allowing deterministic JVM unit tests.

## Important interpretation

Available RAM and available storage are point-in-time observations, not guarantees.
They can change immediately as other applications run or files are written.
A readiness result is a preflight gate only; it does not prove that a model will
load, fit in memory during inference, meet latency targets, or remain thermally
stable. Those claims require runtime integration and physical-device benchmarks.

For the OPPO A16 target, confirm the actual Android version and ABI on the handset.
Do not infer the exact available memory from the advertised 4 GB RAM capacity.
