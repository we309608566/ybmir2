# ybmir2 — Android native client rebuild

A clean native Android rebuild of the Mir2 10th-anniversary client.

The logical canvas contract is fixed at 640x480. See [docs/canvas-contract.md](docs/canvas-contract.md).

Implementation is deliberately staged: coordinate transforms first, then scene passes, then original-resource UI and hit regions, then end-to-end login and BiQi map validation. No button-coordinate tuning is permitted before the transform tests pass.
