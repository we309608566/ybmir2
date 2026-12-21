import 'dart:async';
import 'dart:io';
import 'package:flutter/material.dart';
import 'package:permission_handler/permission_handler.dart';

void main() => runApp(const Mir2App());

class Mir2App extends StatelessWidget {
  const Mir2App({super.key});
  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'ybmir2', debugShowCheckedModeBanner: false,
    theme: ThemeData.dark(useMaterial3: true).copyWith(
      colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xff9c7846), brightness: Brightness.dark),
    ),
    home: const BootstrapPage(),
  );
}

class BootstrapPage extends StatefulWidget {
  const BootstrapPage({super.key});
  @override
  State<BootstrapPage> createState() => _BootstrapPageState();
}
class _BootstrapPageState extends State<BootstrapPage> {
  String status = '等待存储权限';
  bool ready = false;
  Future<void> check() async {
    var permission = await Permission.manageExternalStorage.status;
    if (!permission.isGranted) permission = await Permission.manageExternalStorage.request();
    if (!permission.isGranted) {
      setState(() { status = '必须授予“所有文件访问权限”后才能进入游戏'; ready = false; });
      return;
    }
    const root = '/storage/emulated/0/mir2';
    const required = ['data', 'map', 'wav', 'server'];
    final missing = <String>[];
    for (final name in required) {
      if (!await Directory('$root/$name').exists()) missing.add(name);
    }
    if (missing.isNotEmpty) {
      setState(() { status = '缺少资源目录：${missing.join(', ')}\n请检查 /mir2 下的目录结构'; ready = false; });
      return;
    }
    setState(() { status = '权限与 /mir2/data、map、wav、server 目录检查通过'; ready = true; });
  }
  @override
  void initState() { super.initState(); unawaited(check()); }
  @override
  Widget build(BuildContext context) => Scaffold(
    body: Center(child: ConstrainedBox(constraints: const BoxConstraints(maxWidth: 420), child: Padding(
      padding: const EdgeInsets.all(24), child: Column(mainAxisSize: MainAxisSize.min, children: [
        const Icon(Icons.shield_moon_outlined, size: 64), const SizedBox(height: 20),
        const Text('ybmir2 初始化', style: TextStyle(fontSize: 24, fontWeight: FontWeight.bold)),
        const SizedBox(height: 12), Text(status, textAlign: TextAlign.center),
        const SizedBox(height: 20), FilledButton(onPressed: check, child: const Text('检查权限')),
        if (ready) const Text('当前阶段：本地模拟数据；资源解析与原版服务端接入尚未启用。'),
        if (ready) FilledButton(onPressed: () => Navigator.of(context).push(MaterialPageRoute(builder: (_) => const LoginPage())), child: const Text('进入测试登录')),
      ]),
    ))),
  );
}

class LocalBus {
  final _events = StreamController<GameMessage>.broadcast(sync: true);
  Stream<GameMessage> get stream => _events.stream;
  void send(GameMessage message) => _events.add(message);
  void dispose() => _events.close();
}
class GameMessage {
  const GameMessage(this.type, this.payload);
  final String type;
  final Map<String, Object?> payload;
}
class MockAuthority {
  const MockAuthority();
  Future<GameMessage> handle(GameMessage request) async {
    await Future<void>.delayed(const Duration(milliseconds: 40));
    switch (request.type) {
      case 'LOGIN':
        return GameMessage('LOGIN_RESULT', {'ok': (request.payload['account'] as String? ?? '').isNotEmpty && (request.payload['password'] as String? ?? '').isNotEmpty});
      case 'ROLE_LIST':
        return const GameMessage('ROLE_LIST_RESULT', {'roles': ['测试角色']});
      case 'SELECT_ROLE':
        return GameMessage('ENTER_RESULT', {'ok': true, 'role': request.payload['role']});
      case 'MOVE':
      case 'ATTACK':
      case 'MOVE_MODE':
        return GameMessage('ACTION_ACK', {'type': request.type, 'accepted': true});
      default:
        return const GameMessage('ERROR', {'reason': 'unknown message'});
    }
  }
}
class LoginPage extends StatefulWidget {
  const LoginPage({super.key});
  @override
  State<LoginPage> createState() => _LoginPageState();
}
class _LoginPageState extends State<LoginPage> {
  final account = TextEditingController();
  final password = TextEditingController();
  final bus = LocalBus();
  final authority = const MockAuthority();
  String log = '双端消息总线已初始化';
  List<String> roles = [];
  bool loggedIn = false;
  bool entered = false;
  Future<GameMessage> request(String type, Map<String, Object?> payload) async {
    final message = GameMessage(type, payload);
    bus.send(message);
    final result = await authority.handle(message);
    bus.send(result);
    if (mounted) setState(() => log = '${message.type} → ${result.type}: ${result.payload}');
    return result;
  }
  Future<void> login() async {
    final result = await request('LOGIN', {'account': account.text, 'password': password.text});
    if (result.payload['ok'] == true) {
      final list = await request('ROLE_LIST', {});
      setState(() { loggedIn = true; roles = List<String>.from(list.payload['roles'] as List); });
    }
  }
  @override
  void dispose() { account.dispose(); password.dispose(); bus.dispose(); super.dispose(); }
  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Mir2 · 本地双端联调')),
    body: Padding(padding: const EdgeInsets.all(18), child: Column(children: [
      if (!loggedIn) ...[
        TextField(controller: account, decoration: const InputDecoration(labelText: '账号')),
        TextField(controller: password, obscureText: true, decoration: const InputDecoration(labelText: '密码')),
        const SizedBox(height: 12), FilledButton(onPressed: login, child: const Text('登录（Mock）')),
      ] else if (!entered) ...[
        const Text('角色列表'), for (final role in roles) ListTile(title: Text(role), trailing: const Icon(Icons.chevron_right), onTap: () async {
          final r = await request('SELECT_ROLE', {'role': role});
          if (r.payload['ok'] == true && mounted) setState(() => entered = true);
        }),
      ] else
        Expanded(child: GameViewport(onRequest: request)),
      const SizedBox(height: 10),
      Container(width: double.infinity, padding: const EdgeInsets.all(10), color: Colors.black54,
        child: Text('调试消息：$log', maxLines: 3, overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 11))),
    ])),
  );
}
class GameViewport extends StatefulWidget {
  const GameViewport({super.key, required this.onRequest});
  final Future<GameMessage> Function(String, Map<String, Object?>) onRequest;
  @override
  State<GameViewport> createState() => _GameViewportState();
}
class _GameViewportState extends State<GameViewport> {
  Offset stick = Offset.zero;
  String lastAction = '等待输入';
  bool running = false;
  void move(Offset p) {
    final delta = p - const Offset(58, 58);
    final normalized = delta.distance > 42 ? delta / delta.distance * 42 : delta;
    setState(() { stick = normalized; lastAction = 'MOVE 请求：${normalized.dx.toStringAsFixed(1)}, ${normalized.dy.toStringAsFixed(1)}'; });
    widget.onRequest('MOVE', {'x': normalized.dx, 'y': normalized.dy, 'running': running});
  }
  @override
  Widget build(BuildContext context) => Column(children: [
    Expanded(child: Stack(children: [
      Positioned.fill(child: CustomPaint(painter: _LayerPainter())),
      const Positioned(left: 12, top: 12, child: Text('场景画布 · 地图 / 实体 / 特效 / 原始UI层占位', style: TextStyle(fontSize: 11))),
      Positioned(left: 12, bottom: 12, child: GestureDetector(
        onPanUpdate: (d) => move(d.localPosition),
        onPanEnd: (_) => setState(() { stick = Offset.zero; lastAction = '摇杆复位'; }),
        child: SizedBox(width: 116, height: 116, child: CustomPaint(painter: _StickPainter(stick))),
      )),
      Positioned(right: 18, bottom: 24, child: Column(children: [
        FilledButton(onPressed: () async { final r = await widget.onRequest('ATTACK', {}); if (mounted) setState(() => lastAction = '攻击 ACK：${r.payload}'); }, child: const Text('攻击')),
        OutlinedButton(onPressed: () async { running = !running; final r = await widget.onRequest('MOVE_MODE', {'running': running}); if (mounted) setState(() => lastAction = '移动模式：${running ? '跑步' : '行走'} · ${r.type}'); }, child: const Text('行走 / 跑步')),
      ])),
      Positioned(left: 12, bottom: 138, child: Text(lastAction, style: const TextStyle(fontSize: 11))),
    ])),
  ]);
}
class _LayerPainter extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    canvas.drawRect(Offset.zero & size, Paint()..color = const Color(0xff27332a));
    final grid = Paint()..color = const Color(0xff465344)..strokeWidth = 1;
    for (double x = 0; x < size.width; x += 48) { canvas.drawLine(Offset(x, 0), Offset(x, size.height), grid); }
    for (double y = 0; y < size.height; y += 32) { canvas.drawLine(Offset(0, y), Offset(size.width, y), grid); }
    canvas.drawCircle(Offset(size.width / 2, size.height / 2), 10, Paint()..color = const Color(0xffc3a36b));
  }
  @override
  bool shouldRepaint(covariant CustomPainter oldDelegate) => false;
}
class _StickPainter extends CustomPainter {
  const _StickPainter(this.offset);
  final Offset offset;
  @override
  void paint(Canvas canvas, Size size) {
    canvas.drawCircle(const Offset(58, 58), 54, Paint()..color = Colors.black45);
    canvas.drawCircle(const Offset(58, 58), 42, Paint()..color = Colors.white24..style = PaintingStyle.stroke..strokeWidth = 2);
    canvas.drawCircle(const Offset(58, 58) + offset, 18, Paint()..color = const Color(0xffc4a36a));
  }
  @override
  bool shouldRepaint(covariant _StickPainter oldDelegate) => oldDelegate.offset != offset;
}
