import 'build_config.dart';
import '../manager/game_logger.dart';
import '../manager/permission_manager.dart';
import '../resource/resource_manager.dart';

enum BootStage {
  idle,
  permission,
  directoryValidation,
  resourceInitialization,
  resourcePreload,
  inputInitialization,
  worldInitialization,
  networkInitialization,
  renderInitialization,
  scriptInitialization,
  sceneEntry,
  completed,
  failed,
}

class BootResult {
  const BootResult({required this.success, required this.stage, required this.message});
  final bool success;
  final BootStage stage;
  final String message;
}

/// Runs existing subsystems in dependency order. Concrete game composition is
/// supplied by the app entry point; this class deliberately creates no parallel
/// gameplay architecture.
class GameBootOrchestrator {
  GameBootOrchestrator({
    PermissionManager? permissions,
    ResourceManager? resources,
    Future<bool> Function()? requestPermission,
    Future<bool> Function()? validateDirectory,
    Future<void> Function()? initializeResources,
    Future<void> Function()? preloadResources,
    Future<void> Function()? initializeInput,
    Future<void> Function()? initializeWorld,
    Future<void> Function()? initializeNetwork,
    Future<void> Function()? initializeRender,
    Future<void> Function()? initializeScripts,
    Future<void> Function()? enterScene,
  })  : _permissions = permissions ?? PermissionManager.instance,
        _requestPermission = requestPermission,
        _validateDirectory = validateDirectory,
        _resources = resources ?? ResourceManager.instance,
        _initializeResources = initializeResources,
        _preloadResources = preloadResources,
        _initializeInput = initializeInput,
        _initializeWorld = initializeWorld,
        _initializeNetwork = initializeNetwork,
        _initializeRender = initializeRender,
        _initializeScripts = initializeScripts,
        _enterScene = enterScene;

  final PermissionManager _permissions;
  final Future<bool> Function()? _requestPermission;
  final Future<bool> Function()? _validateDirectory;
  final ResourceManager _resources;
  final Future<void> Function()? _initializeResources;
  final Future<void> Function()? _preloadResources;
  final Future<void> Function()? _initializeInput;
  final Future<void> Function()? _initializeWorld;
  final Future<void> Function()? _initializeNetwork;
  final Future<void> Function()? _initializeRender;
  final Future<void> Function()? _initializeScripts;
  final Future<void> Function()? _enterScene;

  BootStage stage = BootStage.idle;
  bool _running = false;
  bool get isRunning => _running;

  Future<BootResult> prepareGameData() async {
    if (_running) return BootResult(success: false, stage: stage, message: '启动流程正在执行');
    _running = true;
    try {
      BuildConfig.instance.initialize();
      stage = BootStage.permission;
      final requestPermission = _requestPermission;
      final permissionGranted = requestPermission != null
          ? await requestPermission()
          : (_permissions.hasAllFileAccessPermission ||
              await _permissions.requestStoragePermission());
      if (!permissionGranted) {
        return _fail(_permissions.statusText.value);
      }

      stage = BootStage.directoryValidation;
      final validateDirectory = _validateDirectory;
      final directoryValid = validateDirectory != null
          ? await validateDirectory()
          : await _permissions.validateMir2Root();
      if (!directoryValid) {
        return _fail(_permissions.statusText.value);
      }

      stage = BootStage.resourceInitialization;
      await (_initializeResources?.call() ?? Future<void>.value());

      stage = BootStage.resourcePreload;
      final preloadResources = _preloadResources;
      if (preloadResources != null) {
        await preloadResources();
      } else {
        // Do not claim a successful warm-up if the required Hum index is invalid.
        final hum = await _resources.loadWilFile('Hum.wil');
        if (hum == null) return _fail('Hum.wil 索引加载失败；请检查文件格式和资源完整性');
        await _resources.preloadBeachResources();
      }
      return BootResult(success: true, stage: stage, message: '权限、目录和资源预热检查通过');
    } catch (error, stackTrace) {
      GameLogger.instance.error('Game data preparation failed at $stage', error, stackTrace);
      return _fail('启动失败（$stage）：$error');
    } finally {
      _running = false;
    }
  }

  /// Full ordered boot. Every runtime subsystem must be explicitly wired;
  /// partial wiring is rejected before permissions or resources are touched.
  Future<BootResult> boot() async {
    final missingHooks = <String>[
      if (_initializeResources == null) '资源管理器',
      if (_initializeInput == null) '输入系统',
      if (_initializeWorld == null) '世界系统',
      if (_initializeNetwork == null) '网络系统',
      if (_initializeRender == null) '渲染系统',
      if (_initializeScripts == null) '脚本系统',
      if (_enterScene == null) '游戏场景',
    ];
    if (missingHooks.isNotEmpty) {
      return _fail('启动编排缺少必要初始化回调：${missingHooks.join('、')}');
    }
    final prepared = await prepareGameData();
    if (!prepared.success) return prepared;
    _running = true;
    try {
      final steps = <(BootStage, Future<void> Function()?)>[
        (BootStage.inputInitialization, _initializeInput),
        (BootStage.worldInitialization, _initializeWorld),
        (BootStage.networkInitialization, _initializeNetwork),
        (BootStage.renderInitialization, _initializeRender),
        (BootStage.scriptInitialization, _initializeScripts),
        (BootStage.sceneEntry, _enterScene),
      ];
      for (final step in steps) {
        stage = step.$1;
        final action = step.$2;
        if (action != null) await action();
      }
      stage = BootStage.completed;
      GameLogger.instance.info('Game boot completed');
      return BootResult(success: true, stage: stage, message: '游戏启动完成');
    } catch (error, stackTrace) {
      GameLogger.instance.error('Game boot failed at $stage', error, stackTrace);
      return _fail('启动失败（$stage）：$error');
    } finally {
      _running = false;
    }
  }

  BootResult _fail(String message) {
    stage = BootStage.failed;
    GameLogger.instance.error(message);
    return BootResult(success: false, stage: stage, message: message);
  }
}
