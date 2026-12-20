import 'dart:async';
import 'dart:isolate';

// Flutter 3.50 marks the compatibility Material library as deprecated;
// keep it for the current cross-version widget API until the UI migration.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import 'core/server_isolate.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const YbMir2App());
}

/// 应用入口：传奇暗色主题与控制台页面。
class YbMir2App extends StatelessWidget {
  const YbMir2App({super.key});

  static const Color gold = Color(0xFFD4AF37);

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'ybmir2 控制台',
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
              letterSpacing: 1.2,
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

/// 主 Isolate 控制台。
///
/// ReceivePort 是主线程接收后台消息的入口。将它的 SendPort
/// 传给 Isolate.spawn 后，后台即可向主线程发送日志。
class ServerConsolePage extends StatefulWidget {
  const ServerConsolePage({super.key});

  @override
  State<ServerConsolePage> createState() => _ServerConsolePageState();
}

class _ServerConsolePageState extends State<ServerConsolePage> {
  ReceivePort? _receivePort;
  ReceivePort? _errorPort;
  ReceivePort? _exitPort;

  StreamSubscription<dynamic>? _messageSubscription;
  StreamSubscription<dynamic>? _errorSubscription;
  StreamSubscription<dynamic>? _exitSubscription;

  Isolate? _serverIsolate;
  final List<String> _logs = <String>[];
  final ScrollController _scrollController = ScrollController();

  bool _isStarting = false;
  bool _isRunning = false;

  static const Color _gold = Color(0xFFD4AF37);
  static const Color _panel = Color(0xFF241210);

  void _appendLog(String message) {
    if (!mounted) return;

    setState(() {
      _logs.add(message);
      // 限制日志数量，避免长时间运行导致内存持续增长。
      if (_logs.length > 500) {
        _logs.removeRange(0, _logs.length - 500);
      }
    });

    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!_scrollController.hasClients) return;
      _scrollController.animateTo(
        _scrollController.position.maxScrollExtent,
        duration: const Duration(milliseconds: 180),
        curve: Curves.easeOut,
      );
    });
  }

  Future<void> _startServer() async {
    // spawn 等待期间禁止重复点击，避免启动多个后台实例。
    if (_isStarting || _isRunning) return;

    setState(() => _isStarting = true);
    _appendLog('[Console] 正在启动 M2 服务端 Isolate...');

    final receivePort = ReceivePort();
    final errorPort = ReceivePort();
    final exitPort = ReceivePort();

    _receivePort = receivePort;
    _errorPort = errorPort;
    _exitPort = exitPort;

    // 先建立监听，再启动后台，避免错过后台启动时发送的第一条日志。
    _messageSubscription = receivePort.listen((dynamic message) {
      _appendLog(message.toString());
    });
    _errorSubscription = errorPort.listen((dynamic error) {
      _appendLog('[M2-Server][ERROR] $error');
    });
    _exitSubscription = exitPort.listen((dynamic _) {
      if (!mounted) return;
      if (_isRunning) {
        _appendLog('[M2-Server] 后台 Isolate 已退出');
        setState(() {
          _isRunning = false;
          _serverIsolate = null;
        });
      }
    });

    try {
      // ReceivePort / SendPort 握手：
      // 主线程创建 ReceivePort，并把 receivePort.sendPort 传入 spawn。
      // 后台通过该 SendPort.send(日志)；主线程的 listen 收到消息后，
      // 才在 UI Isolate 内调用 setState。两个 Isolate 不共享 UI 状态。
      final isolate = await Isolate.spawn<SendPort>(
        serverEntry,
        receivePort.sendPort,
        debugName: 'ybmir2-M2-Server',
        onError: errorPort.sendPort,
        onExit: exitPort.sendPort,
      );

      if (!mounted) {
        // 页面若在 spawn 等待期间销毁，回收刚创建的后台 Isolate。
        isolate.kill(priority: Isolate.immediate);
        await _closePorts();
        return;
      }

      _serverIsolate = isolate;
      setState(() {
        _isStarting = false;
        _isRunning = true;
      });
      _appendLog('[Console] M2 服务端运行中');
    } catch (error) {
      await _closePorts();
      if (!mounted) return;
      setState(() {
        _isStarting = false;
        _isRunning = false;
      });
      _appendLog('[ERROR] 服务端启动失败: $error');
    }
  }

  Future<void> _closePorts() async {
    await _messageSubscription?.cancel();
    await _errorSubscription?.cancel();
    await _exitSubscription?.cancel();

    _messageSubscription = null;
    _errorSubscription = null;
    _exitSubscription = null;

    _receivePort?.close();
    _errorPort?.close();
    _exitPort?.close();

    _receivePort = null;
    _errorPort = null;
    _exitPort = null;
  }

  Future<void> _stopServer() async {
    if (_serverIsolate == null && !_isStarting) return;

    _serverIsolate?.kill(priority: Isolate.immediate);
    _serverIsolate = null;
    await _closePorts();

    if (!mounted) return;
    setState(() {
      _isStarting = false;
      _isRunning = false;
    });
    _appendLog('[M2-Server] 服务端已停止');
  }

  @override
  void dispose() {
    _serverIsolate?.kill(priority: Isolate.immediate);
    _messageSubscription?.cancel();
    _errorSubscription?.cancel();
    _exitSubscription?.cancel();
    _receivePort?.close();
    _errorPort?.close();
    _exitPort?.close();
    _scrollController.dispose();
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
                            'M2 服务端状态',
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
                      const Icon(
                        Icons.circle,
                        color: Colors.greenAccent,
                        size: 12,
                      ),
                  ],
                ),
              ),
              const SizedBox(height: 14),
              ElevatedButton.icon(
                onPressed: _isStarting
                    ? null
                    : (_isRunning ? _stopServer : _startServer),
                icon: Icon(_isRunning ? Icons.stop : Icons.play_arrow),
                label: Text(
                  _isStarting
                      ? '正在启动'
                      : _isRunning
                          ? '停止服务端'
                          : '启动服务端',
                ),
              ),
              const SizedBox(height: 18),
              const Text(
                '服务端运行日志',
                style: TextStyle(
                  color: _gold,
                  fontWeight: FontWeight.bold,
                  letterSpacing: 1,
                ),
              ),
              const SizedBox(height: 8),
              Expanded(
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
                          itemBuilder: (context, index) {
                            return Padding(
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
                            );
                          },
                        ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
