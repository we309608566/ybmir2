import '../manager/game_logger.dart';
import 'performance_stat_collector.dart';

/// Optional, rate-limited diagnostic output. Disabled by default.
class StatLogDumper {
  StatLogDumper({this.intervalSeconds = 5});

  final double intervalSeconds;
  double _elapsed = 0;
  bool enabled = false;

  void tick(double dt, PerformanceSnapshot snapshot) {
    if (!enabled || !dt.isFinite || dt <= 0) return;
    _elapsed += dt;
    if (_elapsed < intervalSeconds) return;
    _elapsed %= intervalSeconds;
    GameLogger.instance.info(
      'PERF tick=${snapshot.logicTickMs.toStringAsFixed(2)}ms '
      'render=${snapshot.renderMs.toStringAsFixed(2)}ms '
      'actors=${snapshot.actorCount} lowFreq=${snapshot.lowFrequencyActorCount} '
      'entities=${snapshot.renderEntityCount} batches=${snapshot.batchCount} '
      'lru=${snapshot.tempLruCount} resident=${snapshot.residentFrameCount} '
      'refs=${snapshot.totalFrameReferences}',
    );
  }
}
