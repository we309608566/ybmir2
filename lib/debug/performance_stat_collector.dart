import '../render/scene_renderer.dart';
import '../resource/resource_manager.dart';
import '../world/space_hash_grid.dart';

/// Immutable snapshot suitable for rendering without exposing mutable game state.
class PerformanceSnapshot {
  const PerformanceSnapshot({
    required this.logicTickMs,
    required this.renderMs,
    required this.actorCount,
    required this.lowFrequencyActorCount,
    required this.renderEntityCount,
    required this.batchCount,
    required this.tempLruCount,
    required this.residentFrameCount,
    required this.totalFrameReferences,
    required this.gcHint,
  });

  final double logicTickMs;
  final double renderMs;
  final int actorCount;
  final int lowFrequencyActorCount;
  final int renderEntityCount;
  final int batchCount;
  final int tempLruCount;
  final int residentFrameCount;
  final int totalFrameReferences;
  final String gcHint;
}

/// Sampling is explicitly opt-in; callers must not invoke [sample] when disabled.
class PerformanceStatCollector {
  PerformanceStatCollector({
    required SpaceHashGrid? Function() spaceGrid,
    required SceneRenderer? Function() sceneRenderer,
    ResourceManager? resources,
    double smoothing = 0.18,
  })  : _spaceGrid = spaceGrid,
        _sceneRenderer = sceneRenderer,
        _resources = resources ?? ResourceManager.instance,
        _smoothing = smoothing.clamp(0.01, 1.0).toDouble();

  final SpaceHashGrid? Function() _spaceGrid;
  final SceneRenderer? Function() _sceneRenderer;
  final ResourceManager _resources;
  final double _smoothing;
  double _logicTickMs = 0;
  double _renderMs = 0;
  PerformanceSnapshot _snapshot = const PerformanceSnapshot(
    logicTickMs: 0, renderMs: 0, actorCount: 0,
    lowFrequencyActorCount: 0, renderEntityCount: 0, batchCount: 0,
    tempLruCount: 0, residentFrameCount: 0, totalFrameReferences: 0,
    gcHint: 'GC 指标不可用（Flutter 无公开稳定接口）',
  );

  PerformanceSnapshot get snapshot => _snapshot;

  void sample({required double logicTickMs, required double renderMs}) {
    _logicTickMs = _ema(_logicTickMs, logicTickMs);
    _renderMs = _ema(_renderMs, renderMs);
    final grid = _spaceGrid();
    final renderer = _sceneRenderer();
    final resources = _resources;
    var references = 0;
    for (final frame in resources.residentPool.values) {
      references += frame.refCount;
    }
    for (final frame in resources.tempLRU.values) {
      references += frame.refCount;
    }
    _snapshot = PerformanceSnapshot(
      logicTickMs: _logicTickMs,
      renderMs: _renderMs,
      actorCount: grid?.actorCount ?? 0,
      lowFrequencyActorCount: grid?.lowFrequencyActorCount ?? 0,
      renderEntityCount: renderer?.lastVisibleEntityCount ?? 0,
      batchCount: renderer?.lastBatchCount ?? 0,
      tempLruCount: resources.currentCount,
      residentFrameCount: resources.residentCount,
      totalFrameReferences: references,
      gcHint: 'GC 事件不可直接读取',
    );
  }

  double _ema(double oldValue, double nextValue) =>
      oldValue == 0 ? nextValue : oldValue + (nextValue - oldValue) * _smoothing;
}
