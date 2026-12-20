import 'dart:async';
import 'dart:isolate';
import 'dart:io';

import 'package:flame/game.dart';
import 'package:file_picker/file_picker.dart';
import 'package:flutter/services.dart';
import 'package:permission_handler/permission_handler.dart';
// Flutter 3.16 使用 Material 库；保留该兼容 API 以支持项目目标版本。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import 'core/background_service.dart';
import 'core/path_manager.dart';
import 'core/server_isolate.dart';
import 'game/ybmir2_game.dart';
import 'ui/map_debug_page.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  // 传奇客户端以横屏为基础：全局锁定，避免页面切换时旋转抖动。
  await SystemChrome.setPreferredOrientations(const <DeviceOrientation>[
    DeviceOrientation.landscapeLeft,
    DeviceOrientation.landscapeRight,
  ]);
  runApp(const YbMir2App());
}

/// 应用入口：保留 Phase 0.1 控制台，并增加 Phase 0.2 Flame 游戏页。
class YbMir2App extends StatelessWidget {
  const YbMir2App({super.key});

  static const Color gold = Color(0xFFD4AF37);

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'ybmir2',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        brightness: Brightness.dark,
        scaffoldBackgroundColor: const Color(0xFF1A0B0B),
        colorScheme: const ColorScheme.dark(
          primary: gold,
          secondary: gold,
          surface: Color(0xFF2B1512),
        ),
        appBarTheme: const AppBarTheme(
          backgroundColor: Color(0xFF2B1111),
          foregroundColor: gold,
          centerTitle: true,
          elevation: 2,
        ),
        elevatedButtonTheme: ElevatedButtonThemeData(
          style: ElevatedButton.styleFrom(
            backgroundColor: const Color(0xFF5B2718),
            foregroundColor: gold,
            disabledBackgroundColor: const Color(0xFF33201B),
            disabledForegroundColor: const Color(0xFF8D7950),
            padding: const EdgeInsets.symmetric(vertical: 15, horizontal: 20),
            textStyle: const TextStyle(
              fontSize: 16,
              fontWeight: FontWeight.bold,
              letterSpacing: 1.1,
            ),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(8),
              side: const BorderSide(color: gold),
            ),
          ),
        ),
      ),
      home: const ServerConsolePage(),
    );
  }
}

/// Phase 0.1 控制台。
///
/// 对应原版传奇机制：服务端启动状态与世界循环日志面板。
/// 此页保留原有 Isolate.spawn 演示；进入游戏前会停止控制台演示实例，
/// 避免与 GamePage 同时启动两份 NPC 世界模拟。
class ServerConsolePage extends StatefulWidget {
  const ServerConsolePage({super.key});

  @override
  State<ServerConsolePage> createState() => _ServerConsolePageState();
}

class _ServerConsolePageState extends State<ServerConsolePage> {
  ReceivePort? _receivePort;
  StreamSubscription<dynamic>? _messageSubscription;
  Isolate? _serverIsolate;

  final List<String> _logs = <String>[];
  final ScrollController _scrollController = ScrollController();

  bool _isStarting = false;
  bool _isRunning = false;

  final TextEditingController _clientPathController = TextEditingController();
  final TextEditingController _serverPathController = TextEditingController();
  bool _pathsLoaded = false;
  bool _storagePermissionGranted = false;
  String? _pathMessage;

  static const Color _gold = Color(0xFFD4AF37);
  static const Color _panel = Color(0xFF241210);

  @override
  void initState() {
    super.initState();
    unawaited(_loadSavedPaths());
    unawaited(_refreshStoragePermission());
  }

  Future<void> _loadSavedPaths() async {
    final paths = await PathManager.loadPaths();
    if (!mounted) return;
    setState(() {
      _clientPathController.text = paths.clientAssets;
      _serverPathController.text = paths.serverConfig;
      _pathsLoaded = true;
    });
  }

  Future<void> _refreshStoragePermission() async {
    if (!Platform.isAndroid) return;
    final status = await Permission.manageExternalStorage.status;
    if (!mounted) return;
    setState(() => _storagePermissionGranted = status.isGranted);
  }

  /// MANAGE_EXTERNAL_STORAGE 是特殊应用访问权限，需要跳转系统授权页面。
  Future<void> _requestStoragePermission() async {
    if (!Platform.isAndroid) {
      setState(() => _pathMessage = '当前平台无需 Android 全文件访问权限。');
      return;
    }
    var status = await Permission.manageExternalStorage.status;
    if (!status.isGranted) {
      status = await Permission.manageExternalStorage.request();
    }
    if (!mounted) return;
    setState(() {
      _storagePermissionGranted = status.isGranted;
      _pathMessage = status.isGranted
          ? '全文件访问权限已授权。'
          : '尚未授权，请在系统设置中允许 ybmir2 管理所有文件。';
    });
  }

  Future<void> _pickDirectory({required bool clientAssets}) async {
    try {
      final selected = await FilePicker.platform.getDirectoryPath(
        dialogTitle: clientAssets ? '选择传奇客户端素材目录' : '选择服务端配置目录',
      );
      if (selected == null || !mounted) return;
      setState(() {
        if (clientAssets) {
          _clientPathController.text = selected;
        } else {
          _serverPathController.text = selected;
        }
        _pathMessage = '目录已选择，点击“保存路径”后生效。';
      });
    } catch (error) {
      if (!mounted) return;
      setState(() => _pathMessage = '目录选择失败：$error');
    }
  }

  Future<void> _savePaths() async {
    final client = _clientPathController.text.trim();
    final server = _serverPathController.text.trim();
    if (client.isEmpty || server.isEmpty) {
      setState(() => _pathMessage = '两个目录都不能为空。');
      return;
    }
    await PathManager.savePaths(clientAssets: client, serverConfig: server);
    final resolvedServer = await PathManager.resolveServerConfigPath(server);
    if (!mounted) return;
    setState(() {
      _pathMessage = resolvedServer != server
          ? '路径已保存；检测到 MirServer，兼容解析为：$resolvedServer'
          : '路径已保存，下次启动自动读取。';
    });
  }

  Widget _buildDirectoryRow({
    required String label,
    required TextEditingController controller,
    required VoidCallback onPick,
  }) {
    return Row(
      children: [
        SizedBox(
          width: 112,
          child: Text(label, style: const TextStyle(color: _gold, fontSize: 12)),
        ),
        Expanded(
          child: TextField(
            controller: controller,
            style: const TextStyle(color: Colors.white, fontSize: 12),
            decoration: InputDecoration(
              isDense: true,
              filled: true,
              fillColor: const Color(0xFF100909),
              hintText: '输入绝对路径',
              hintStyle: const TextStyle(color: Colors.white38),
              contentPadding: const EdgeInsets.symmetric(horizontal: 9, vertical: 9),
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(6),
                borderSide: const BorderSide(color: Color(0xFF5A3D24)),
              ),
              enabledBorder: OutlineInputBorder(
                borderRadius: BorderRadius.circular(6),
                borderSide: const BorderSide(color: Color(0xFF5A3D24)),
              ),
            ),
          ),
        ),
        const SizedBox(width: 5),
        IconButton(
          tooltip: '选择文件夹',
          onPressed: onPick,
          icon: const Icon(Icons.folder_open, color: _gold),
          visualDensity: VisualDensity.compact,
        ),
      ],
    );
  }

  Widget _buildPathSettings() {
    return Container(
      padding: const EdgeInsets.all(9),
      decoration: BoxDecoration(
        color: _panel,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: const Color(0xFF79552A)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const Text('游戏环境 / VFS 目录配置',
              style: TextStyle(color: _gold, fontWeight: FontWeight.bold)),
          const SizedBox(height: 5),
          _buildDirectoryRow(
            label: '客户端素材目录',
            controller: _clientPathController,
            onPick: () => _pickDirectory(clientAssets: true),
          ),
          _buildDirectoryRow(
            label: '服务端配置目录',
            controller: _serverPathController,
            onPick: () => _pickDirectory(clientAssets: false),
          ),
          Wrap(
            spacing: 8,
            runSpacing: 2,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              ElevatedButton(
                onPressed: _pathsLoaded ? _savePaths : null,
                style: ElevatedButton.styleFrom(
                  padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
                  textStyle: const TextStyle(fontSize: 12),
                ),
                child: const Text('保存路径'),
              ),
              OutlinedButton.icon(
                onPressed: _requestStoragePermission,
                icon: Icon(_storagePermissionGranted ? Icons.verified : Icons.lock_open, size: 15),
                label: Text(_storagePermissionGranted ? '存储权限已授权' : '授权管理所有文件'),
                style: OutlinedButton.styleFrom(
                  foregroundColor: _gold,
                  side: const BorderSide(color: _gold),
                  padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 7),
                ),
              ),
            ],
          ),
          if (_pathMessage != null)
            Text(_pathMessage!, style: const TextStyle(color: Colors.white70, fontSize: 11)),
        ],
      ),
    );
  }

  void _appendLog(String message) {
    if (!mounted) return;
    setState(() {
      _logs.add(message);
      if (_logs.length > 300) {
        _logs.removeRange(0, _logs.length - 300);
      }
    });
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!_scrollController.hasClients) return;
      _scrollController.animateTo(
        _scrollController.position.maxScrollExtent,
        duration: const Duration(milliseconds: 160),
        curve: Curves.easeOut,
      );
    });
  }

  void _handleConsoleMessage(dynamic message) {
    if (message is Map) {
      if (message['type'] == 'HEARTBEAT') {
        _appendLog(
          '[M2-Server] 心跳: ${message['count']} | 在线: ${message['online']}',
        );
      } else if (message['type'] == 'LOG') {
        _appendLog(message['message'].toString());
      }
      return;
    }
    _appendLog(message.toString());
  }

  Future<void> _startServer() async {
    if (_isStarting || _isRunning) return;

    setState(() => _isStarting = true);
    final port = ReceivePort();
    _receivePort = port;
    _messageSubscription = port.listen(_handleConsoleMessage);

    try {
      final isolate = await Isolate.spawn<SendPort>(
        serverEntry,
        port.sendPort,
        debugName: 'ybmir2-console-server',
      );
      if (!mounted) {
        isolate.kill(priority: Isolate.immediate);
        return;
      }
      _serverIsolate = isolate;
      setState(() {
        _isStarting = false;
        _isRunning = true;
      });
      _appendLog('[Console] Phase 0.1 世界循环已启动');
    } catch (error) {
      await _closeConsoleRuntime();
      if (!mounted) return;
      setState(() {
        _isStarting = false;
        _isRunning = false;
      });
      _appendLog('[ERROR] 启动失败：$error');
    }
  }

  Future<void> _closeConsoleRuntime() async {
    _serverIsolate?.kill(priority: Isolate.immediate);
    _serverIsolate = null;
    await _messageSubscription?.cancel();
    _messageSubscription = null;
    _receivePort?.close();
    _receivePort = null;
  }

  Future<void> _stopServer() async {
    await _closeConsoleRuntime();
    if (!mounted) return;
    setState(() {
      _isStarting = false;
      _isRunning = false;
    });
    _appendLog('[Console] 世界循环已停止');
  }

  Future<void> _openGame() async {
    if (_isRunning || _isStarting) {
      await _stopServer();
    }
    if (!mounted) return;
    await Navigator.of(context).push(
      MaterialPageRoute<void>(builder: (_) => const GamePage()),
    );
  }

  @override
  void dispose() {
    _serverIsolate?.kill(priority: Isolate.immediate);
    _messageSubscription?.cancel();
    _receivePort?.close();
    _scrollController.dispose();
    _clientPathController.dispose();
    _serverPathController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text(
          'ybmir2 控制台',
          style: TextStyle(
            color: _gold,
            fontWeight: FontWeight.bold,
            letterSpacing: 2,
          ),
        ),
      ),
      body: SafeArea(
        child: SingleChildScrollView(
          child: Padding(
            padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Container(
                padding: const EdgeInsets.all(16),
                decoration: BoxDecoration(
                  color: _panel,
                  borderRadius: BorderRadius.circular(8),
                  border: Border.all(color: const Color(0xFF79552A)),
                ),
                child: Row(
                  children: [
                    Icon(
                      _isRunning ? Icons.shield : Icons.shield_outlined,
                      color: _isRunning ? Colors.greenAccent : _gold,
                      size: 28,
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'M2 世界循环状态',
                            style: TextStyle(
                              color: _gold,
                              fontWeight: FontWeight.bold,
                            ),
                          ),
                          const SizedBox(height: 4),
                          Text(
                            _isStarting
                                ? '正在启动...'
                                : _isRunning
                                    ? '运行中'
                                    : '已停止',
                            style: const TextStyle(color: Colors.white70),
                          ),
                        ],
                      ),
                    ),
                    if (_isRunning)
                      const Icon(Icons.circle,
                          color: Colors.greenAccent, size: 12),
                  ],
                ),
              ),
              const SizedBox(height: 12),
              ElevatedButton.icon(
                onPressed: _isStarting
                    ? null
                    : (_isRunning ? _stopServer : _startServer),
                icon: Icon(_isRunning ? Icons.stop : Icons.play_arrow),
                label: Text(
                  _isStarting
                      ? '正在启动'
                      : _isRunning
                          ? '停止世界循环'
                          : '启动世界循环',
                ),
              ),
              const SizedBox(height: 10),
              ElevatedButton.icon(
                onPressed: _openGame,
                icon: const Icon(Icons.sports_esports),
                label: const Text('进入 Phase 0.2 游戏画面'),
              ),
              const SizedBox(height: 10),
              ElevatedButton.icon(
                onPressed: () => Navigator.of(context).push(
                  MaterialPageRoute<void>(builder: (_) => const MapDebugPage()),
                ),
                icon: const Icon(Icons.map_outlined),
                label: const Text('Phase 2.1 地图结构诊断'),
              ),
              const SizedBox(height: 10),
              _buildPathSettings(),
              const SizedBox(height: 10),
              const Text(
                '服务端运行日志',
                style: TextStyle(
                  color: _gold,
                  fontWeight: FontWeight.bold,
                  letterSpacing: 1,
                ),
              ),
              const SizedBox(height: 8),
              SizedBox(
                height: 125,
                child: Container(
                  decoration: BoxDecoration(
                    color: const Color(0xFF100909),
                    borderRadius: BorderRadius.circular(8),
                    border: Border.all(color: const Color(0xFF5A3D24)),
                  ),
                  child: _logs.isEmpty
                      ? const Center(
                          child: Text(
                            '等待服务端启动...',
                            style: TextStyle(color: Colors.white38),
                          ),
                        )
                      : ListView.builder(
                          controller: _scrollController,
                          padding: const EdgeInsets.all(12),
                          itemCount: _logs.length,
                          itemBuilder: (context, index) => Padding(
                            padding: const EdgeInsets.only(bottom: 7),
                            child: Text(
                              _logs[index],
                              style: const TextStyle(
                                color: _gold,
                                fontSize: 12,
                                height: 1.4,
                                fontFamily: 'monospace',
                              ),
                            ),
                          ),
                        ),
                ),
              ),
            ],
          ),
          ),
        ),
      ),
    );
  }
}

/// Phase 0.2 游戏页面：拥有后台 Isolate、ReceivePort 与 Flame Game 实例。
///
/// 核心桥接规则：后台只发送基础类型 Map；心跳写入 ValueNotifier；
/// NPC 坐标由主 Isolate 收到后调用 game.updateNpcPosition()。
class GamePage extends StatefulWidget {
  const GamePage({super.key});

  @override
  State<GamePage> createState() => _GamePageState();
}

class _GamePageState extends State<GamePage> with WidgetsBindingObserver {
  final YbMir2Game _game = YbMir2Game();
  final ValueNotifier<int> _heartbeat = ValueNotifier<int>(0);
  final YbMir2BackgroundService _backgroundService =
      YbMir2BackgroundService.instance;

  ReceivePort? _receivePort;
  StreamSubscription<dynamic>? _messageSubscription;
  Isolate? _serverIsolate;

  String? _runtimeError;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);

    // GamePage 初始化时先建立主线程接收端，再启动后台世界 Isolate。
    final receivePort = ReceivePort();
    _receivePort = receivePort;
    _messageSubscription = receivePort.listen(_handleServerMessage);

    unawaited(_startRuntime());
  }

  Future<void> _startRuntime() async {
    try {
      final isolate = await Isolate.spawn<SendPort>(
        serverEntry,
        _receivePort!.sendPort,
        debugName: 'ybmir2-game-world-server',
      );

      if (!mounted) {
        isolate.kill(priority: Isolate.immediate);
        return;
      }
      _serverIsolate = isolate;

      // 启动 Android 前台服务；它负责提升进程优先级并持有 CPU 唤醒锁。
      try {
        await _backgroundService.start();
      } catch (error) {
        if (mounted) {
          setState(() {
            _runtimeError = '前台服务启动失败：$error';
          });
        }
      }
    } catch (error) {
      if (mounted) {
        setState(() {
          _runtimeError = '世界 Isolate 启动失败：$error';
        });
      }
    }
  }

  /// 主线程消息分发：不把后台对象传给 Flame，只解析基础类型。
  void _handleServerMessage(dynamic message) {
    if (message is! Map) return;

    switch (message['type']) {
      case 'HEARTBEAT':
        final count = message['count'];
        if (count is num) {
          _heartbeat.value = count.toInt();
        }
        break;
      case 'NPC_POS':
        final x = message['x'];
        final y = message['y'];
        if (x is num && y is num) {
          // Flame Game 运行在主 Isolate，坐标更新在这里完成。
          _game.updateNpcPosition(x.toDouble(), y.toDouble());
        }
        break;
      case 'LOG':
        debugPrint(message['message'].toString());
        break;
    }
  }

  /// 点击屏幕任意位置，将屏幕局部坐标交给 Flame Game 设置玩家目标点。
  void _handleMapTap(TapDownDetails details) {
    _game.movePlayerTo(
      Vector2(details.localPosition.dx, details.localPosition.dy),
    );
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    // 屏幕锁仅在前台游戏时启用；切后台时关闭屏幕常亮。
    // 前台服务的 allowWakeLock 仍负责后台 CPU 部分唤醒锁。
    if (state == AppLifecycleState.resumed) {
      unawaited(_backgroundService.setScreenAwake(true));
    } else if (state == AppLifecycleState.inactive ||
        state == AppLifecycleState.paused ||
        state == AppLifecycleState.detached) {
      unawaited(_backgroundService.setScreenAwake(false));
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);

    _serverIsolate?.kill(priority: Isolate.immediate);
    _serverIsolate = null;

    _messageSubscription?.cancel();
    _messageSubscription = null;
    _receivePort?.close();
    _receivePort = null;

    _heartbeat.dispose();

    // 离开游戏页面即代表用户主动结束本阶段后台游戏服务。
    unawaited(_backgroundService.stop());
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF1A0B0B),
      body: Stack(
        fit: StackFit.expand,
        children: [
          // GestureDetector 在游戏画布范围内接收任意位置点击。
          GestureDetector(
            behavior: HitTestBehavior.opaque,
            onTapDown: _handleMapTap,
            child: GameWidget<YbMir2Game>(game: _game),
          ),

          Positioned(
            left: 10,
            top: 10,
            child: SafeArea(
              child: DecoratedBox(
                decoration: BoxDecoration(
                  color: const Color(0xCC241210),
                  borderRadius: BorderRadius.circular(7),
                  border: Border.all(color: const Color(0xFF79552A)),
                ),
                child: TextButton.icon(
                  onPressed: () => Navigator.of(context).pop(),
                  icon: const Icon(Icons.arrow_back, size: 16),
                  label: const Text('返回控制台'),
                  style: TextButton.styleFrom(
                    foregroundColor: const Color(0xFFD4AF37),
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 7,
                    ),
                  ),
                ),
              ),
            ),
          ),

          Positioned(
            right: 10,
            top: 10,
            child: SafeArea(
              child: ValueListenableBuilder<int>(
                valueListenable: _heartbeat,
                builder: (context, count, _) {
                  return Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 11,
                      vertical: 8,
                    ),
                    decoration: BoxDecoration(
                      color: const Color(0xCC100909),
                      borderRadius: BorderRadius.circular(7),
                      border: Border.all(color: const Color(0xFF79552A)),
                    ),
                    child: Text(
                      '[M2-Server] 心跳: $count | 在线: 0',
                      style: const TextStyle(
                        color: Color(0xFFD4AF37),
                        fontSize: 12,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  );
                },
              ),
            ),
          ),

          if (_runtimeError != null)
            Positioned(
              left: 12,
              right: 12,
              bottom: 18,
              child: SafeArea(
                child: Container(
                  padding: const EdgeInsets.all(10),
                  decoration: BoxDecoration(
                    color: const Color(0xDD5B1717),
                    borderRadius: BorderRadius.circular(6),
                  ),
                  child: Text(
                    _runtimeError!,
                    style: const TextStyle(color: Colors.white),
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}
