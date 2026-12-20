import 'package:vector_math/vector_math_64.dart';

/// Two-sample, time-based interpolation for a remote Actor.
/// All timestamps and delays use wall-clock DateTime; game tick supplies dt
/// separately and calls sampleInto once per fixed logic step.
class PositionInterpolator {
  PositionInterpolator({
    this.maxSnapshotGap = const Duration(milliseconds: 900),
    this.maxSnapshotAge = const Duration(milliseconds: 1200),
  });

  final Duration maxSnapshotGap;
  final Duration maxSnapshotAge;
  final Vector2 _previous = Vector2.zero();
  final Vector2 _latest = Vector2.zero();
  final Vector2 _scratch = Vector2.zero();
  DateTime? _previousTime;
  DateTime? _latestTime;
  int acceptedSnapshots = 0;
  int rejectedOutOfOrder = 0;
  int fallbackSamples = 0;
  bool _gapFallback = false;

  bool get hasSnapshot => _latestTime != null;

  void addSnapshot(Vector2 position, DateTime receiveTime) {
    final latestTime = _latestTime;
    if (latestTime != null && !receiveTime.isAfter(latestTime)) {
      rejectedOutOfOrder++;
      return;
    }
    if (latestTime == null ||
        receiveTime.difference(latestTime) > maxSnapshotGap) {
      _gapFallback = latestTime != null;
      _previous.setFrom(position);
      _latest.setFrom(position);
      _previousTime = receiveTime;
      _latestTime = receiveTime;
    } else {
      _previous.setFrom(_latest);
      _previousTime = latestTime;
      _latest.setFrom(position);
      _latestTime = receiveTime;
    }
    acceptedSnapshots++;
  }

  /// Writes the interpolated coordinate into [output], avoiding a Vector2
  /// allocation per tick. Returns true when a direct-position fallback was used.
  bool sampleInto({
    required DateTime renderTime,
    required Vector2 output,
  }) {
    final latestTime = _latestTime;
    if (latestTime == null) return false;

    final age = renderTime.difference(latestTime);
    if (age > maxSnapshotAge) {
      output.setFrom(_latest);
      fallbackSamples++;
      return true;
    }

    final previousTime = _previousTime;
    if (previousTime == null || previousTime == latestTime) {
      output.setFrom(_latest);
      if (_gapFallback) {
        fallbackSamples++;
        return true;
      }
      return false;
    }

    final spanMicros = latestTime.difference(previousTime).inMicroseconds;
    if (spanMicros <= 0 || spanMicros > maxSnapshotGap.inMicroseconds) {
      output.setFrom(_latest);
      fallbackSamples++;
      return true;
    }

    final elapsedMicros = renderTime.difference(previousTime).inMicroseconds;
    if (elapsedMicros <= 0) {
      output.setFrom(_previous);
      return false;
    }
    if (elapsedMicros >= spanMicros) {
      output.setFrom(_latest);
      return false;
    }

    final t = elapsedMicros / spanMicros;
    _scratch
      ..setFrom(_latest)
      ..sub(_previous)
      ..scale(t);
    output
      ..setFrom(_previous)
      ..add(_scratch);
    return false;
  }

  void reset() {
    _previousTime = null;
    _latestTime = null;
    _previous.setZero();
    _latest.setZero();
    _scratch.setZero();
    acceptedSnapshots = 0;
    rejectedOutOfOrder = 0;
    fallbackSamples = 0;
    _gapFallback = false;
  }
}
