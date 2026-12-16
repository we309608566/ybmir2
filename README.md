# ybmir2 — Android native client rebuild

A clean native Android rebuild of the Mir2 10th-anniversary client.

The logical canvas contract is fixed at 640x480. See [docs/canvas-contract.md](docs/canvas-contract.md).

External original assets are expected under `/storage/emulated/0/mir2/{data,map,wav}` and remain outside the APK. See [docs/resource-loading.md](docs/resource-loading.md) for the discovery contract and decoder acceptance requirements.

Implementation is deliberately staged: coordinate transforms first, then scene passes, then verified original-resource decoding and UI hit regions, then end-to-end login and BiQi map validation. No button-coordinate tuning is permitted before the transform tests pass.
