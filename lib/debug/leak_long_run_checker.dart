import 'dart:async';

import '../manager/game_logger.dart';
import '../resource/resource_manager.dart';
import '../world/space_hash_grid.dart';

typedef IsolateHealthProbe = bool Function();

class LeakCheckReport {
  const LeakCheckReport({
    required this.ok,
    required this.checkedAt,
    required this.actorCount,
    required this.residentFrames,
    required this.temporaryFrames,
    required this.totalReferences,
    required this.networkQueueLength,
    required this.warnings,
  });

  final bool ok;
  final DateTime checkedAt;
  final int actorCount;
  final int residentFrames;
  final int temporaryFrames;
  final int totalReferences;
  final int networkQueueLength;
  final List<String> warnings;
}

/// Low-frequency health checks. It reports observable invariants only; it does
/// not pretend to measure Dart VM heap/GC or to prove absence of leaks.
class LeakLongRunChecker {
  LeakLongRunChecker({
    required this.spaceGrid,
    ResourceManager? resources,
    this.networkQueueLength = _zero,
    this.isolateProbes = const <String, IsolateHealthProbe>{},
    this.interval = const Duration(seconds: 30),
    this.onReport,
  }) : _resources = resources ?? ResourceManager.instance {
    if (interval <= Duration.zero) throw ArgumentError.value(interval, 'interval');
  }

  static int _zero() => 0;
  final SpaceHashGrid spaceGrid;
  final ResourceManager _resources;
  final int Function() networkQueueLength;
  final Map<String, IsolateHealthProbe> isolateProbes;
  final Duration interval;
  final void Function(LeakCheckReport report)? onReport;
  Timer? _timer;
  LeakCheckReport? lastReport;

  bool get isRunning => _timer?.isActive ?? false;

  void start() {
    if (isRunning) return;
    _timer = Timer.periodic(interval, (_) => checkNow());
    checkNow();
  }

  LeakCheckReport checkNow() {
    final warnings = <String>[];
    var references = 0;
    for (final frame in _resources.residentPool.values) {
      if (frame.refCount < 0) warnings.add('Resident WilFrame 引用计数为负：#${frame.index}');
      references += frame.refCount;
    }
    for (final frame in _resources.tempLRU.values) {
      if (frame.refCount < 0) warnings.add('LRU WilFrame 引用计数为负：#${frame.index}');
      references += frame.refCount;
    }

    final integrity = spaceGrid.debugIntegrityErrors();
    warnings.addAll(integrity);
    for (final entry in isolateProbes.entries) {
      try {
        if (!entry.value()) warnings.add('Isolate 不健康或心跳超时：${entry.key}');
      } catch (error) {
        warnings.add('Isolate 状态探测异常：${entry.key}: $error');
      }
    }

    final queueLength = networkQueueLength();
    if (queueLength < 0) {
      warnings.add('网络队列长度异常：$queueLength');
    } else if (queueLength >= 1536) {
      warnings.add('网络队列堆积：$queueLength');
    }

    final report = LeakCheckReport(
      ok: warnings.isEmpty,
      checkedAt: DateTime.now(),
      actorCount: spaceGrid.actorCount,
      residentFrames: _resources.residentCount,
      temporaryFrames: _resources.currentCount,
      totalReferences: references,
      networkQueueLength: queueLength,
      warnings: List<String>.unmodifiable(warnings),
    );
    lastReport = report;
    if (warnings.isEmpty) {
      GameLogger.instance.info('LONG_RUN_CHECK ok actors=${report.actorCount} '
          'resident=${report.residentFrames} lru=${report.temporaryFrames} refs=$references queue=$queueLength');
    } else {
      for (final warning in warnings) {
        GameLogger.instance.warn('LONG_RUN_CHECK $warning');
      }
    }
    onReport?.call(report);
    return report;
  }

  void stop() {
    _timer?.cancel();
    _timer = null;
  }

  void dispose() => stop();
}
