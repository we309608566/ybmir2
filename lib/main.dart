import 'dart:async';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:permission_handler/permission_handler.dart';

import 'app/client_bootstrap_config.dart';
import 'common/game_const.dart';
import 'common/models.dart';
import 'core/bus/game_message.dart';
import 'core/bus/message_bus.dart';
import 'core/authority/data_source/server_data_source.dart';
import 'core/authority/tick/authority_tick_loop.dart';
import 'core/render/render_manager.dart';
import 'core/resource/resource_directory_scanner.dart';
import 'core/resource/resource_manager.dart';
import 'presentation/presentation_engine.dart';
import 'presentation/original_login_page.dart';
import 'platform/native_bridge.dart';

const bool enableOriginalLoginUI = bool.fromEnvironment(
  'ENABLE_ORIGINAL_LOGIN_UI',
  defaultValue: true,
);

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await SystemChrome.setPreferredOrientations(const [
    DeviceOrientation.landscapeLeft,
    DeviceOrientation.landscapeRight,
  ]);
  runApp(const Mir2App());
}

class Mir2App extends StatelessWidget {
  const Mir2App({super.key});
  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'ybmir2',
    debugShowCheckedModeBanner: false,
    theme: ThemeData.dark(useMaterial3: true),
    home: const BootstrapPage(),
  );
}

class BootstrapPage extends StatefulWidget {
  const BootstrapPage({super.key});
  @override
  State<BootstrapPage> createState() => _BootstrapPageState();
}

class _BootstrapPageState extends State<BootstrapPage> {
  String status = '正在检查存储权限';
  bool ready = false;
  bool checking = false;
  ResourceDirectoryReport? resourceReport;
  ClientBootstrapConfig? bootstrapConfig;
  final ResourceManager resourceManager = ResourceManager();

  Future<void> check() async {
    if (checking) return;
    checking = true;
    try {
      var permission = await Permission.manageExternalStorage.status;
      if (!permission.isGranted) {
        permission = await Permission.manageExternalStorage.request();
      }
      if (!permission.isGranted) {
        if (mounted) setState(() { status = '必须授予“所有文件访问权限”才能进入游戏'; ready = false; });
        return;
      }
      final config = await ClientBootstrapConfig.load(GameConst.rootPath);
      final report = await ResourceDirectoryScanner(
        rootPath: GameConst.rootPath,
      ).scan();
      if (!report.isReady) {
        if (mounted) setState(() {
          bootstrapConfig = config;
          resourceReport = report;
          status = report.rootExists
              ? '缺少必需目录：\\n${report.missingDirectories.join('\\n')}\\n请检查 /mir2 目录结构。'
              : '未找到资源根目录：${GameConst.rootPath}';
          ready = false;
        });
        return;
      }
      await resourceManager.preloadLoginResources();
      if (mounted) setState(() {
        bootstrapConfig = config;
        resourceReport = report;
        final types = report.extensionCounts.entries
            .map((entry) => '${entry.key}=${entry.value}')
            .join(' · ');
        status = '本地资源读取完成：${report.totalFiles} 个文件\\n'
            '配置版本：${config.app.clientVersion} · Intro=${config.app.enableIntro} · FPS=${config.app.introFps}\\n'
            '区服配置：${config.servers.servers.length} 个有效入口\\n'
            '${config.warnings.join('\\n')}\\n'
            '登录逻辑资源库已就绪：${resourceManager.loginLibraries.length} 个\\n'
            '${resourceManager.diagnostics.join('\\n')}\\n$types';
        ready = true;
      });
      if (mounted) {
        final page = enableOriginalLoginUI
            ? OriginalLoginPage(resourceManager: resourceManager, bootstrapConfig: config)
            : const LoginPage();
        await Navigator.of(context).pushReplacement(
          MaterialPageRoute<void>(builder: (_) => page),
        );
      }
    } on Object catch (error) {
      if (mounted) setState(() {
        status = '初始化失败，已阻止进入登录：$error\\n${resourceManager.diagnostics.join('\\n')}';
        ready = false;
      });
    } finally {
      checking = false;
    }
  }

  @override
  void initState() {
    super.initState();
    unawaited(NativeBridge.initialize(onEvent: (event) {
      if (mounted) setState(() => status = event);
    }).then((_) => NativeBridge.ping()).then((result) {
      if (mounted && result != null) setState(() => status = 'Android 通道已连接：${result['platform']}');
    }));
    unawaited(check());
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    body: Center(child: ConstrainedBox(
      constraints: const BoxConstraints(maxWidth: 440),
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          const Icon(Icons.shield_moon_outlined, size: 64),
          const SizedBox(height: 20),
          const Text('ybmir2 初始化', style: TextStyle(fontSize: 24, fontWeight: FontWeight.bold)),
          const SizedBox(height: 12),
          Text(status, textAlign: TextAlign.center),
          const SizedBox(height: 20),
          FilledButton(onPressed: checking ? null : check, child: const Text('重新检查权限与目录')),
          if (resourceReport != null) Padding(
            padding: const EdgeInsets.only(top: 10),
            child: Text(
              '资源文件数：${resourceReport!.totalFiles}\\n'
              '${resourceReport!.extensionCounts.entries.map((entry) => '${entry.key}: ${entry.value}').join('\\n')}',
              textAlign: TextAlign.center,
              style: const TextStyle(fontSize: 11),
            ),
          ),
          if (ready) const Text('初始化完成，正在进入登录界面…'),
        ]),
      ),
    )),
  );
}

class LoginPage extends StatefulWidget {
  const LoginPage({super.key});
  @override
  State<LoginPage> createState() => _LoginPageState();
}

class _LoginPageState extends State<LoginPage> {
  final account = TextEditingController(text: 'test');
  final password = TextEditingController(text: '123456');
  late final MessageBus requestBus;
  late final MessageBus syncBus;
  late final AuthorityTickLoop authority;
  late final PresentationEngine presentation;
  String log = '消息总线初始化';
  String status = '请输入 test / 123456';
  List<RoleInfo> roles = const [];
  bool loggedIn = false;
  bool entered = false;
  bool busy = false;

  @override
  void initState() {
    super.initState();
    requestBus = MessageBus(onLog: _appendLog);
    syncBus = MessageBus(onLog: _appendLog);
    authority = AuthorityTickLoop(
      requestBus: requestBus,
      syncBus: syncBus,
      source: MockServerDataSource(),
    )..start();
    presentation = PresentationEngine(syncBus: syncBus, onState: _onSync);
  }

  void _appendLog(String line) {
    if (!mounted) return;
    setState(() => log = '$line\n$log');
    unawaited(NativeBridge.writeLog(line));
  }

  void _onSync(GameMessage message) {
    if (!mounted) return;
    switch (message.id) {
      case MsgId.syncLoginResult:
        final success = message.payload['success'] == true;
        setState(() => status = message.payload['message'] as String? ?? (success ? '登录成功' : '登录失败'));
        break;
      case MsgId.syncRoleList:
        final raw = message.payload['roles'];
        if (raw is List) {
          final parsed = raw.whereType<Map>().map((item) => RoleInfo(
            name: item['name'] as String? ?? '',
            job: item['job'] as int? ?? 0,
            level: item['level'] as int? ?? 1,
            hp: item['hp'] as int? ?? 0,
            mp: item['mp'] as int? ?? 0,
          )).toList(growable: false);
          setState(() { roles = parsed; loggedIn = true; });
        }
        break;
      case MsgId.syncSceneReady:
        setState(() { entered = true; status = '场景就绪（网格测试画面）'; });
        break;
      case MsgId.syncChatTip:
      case MsgId.syncEntityAction:
        setState(() => status = message.payload['text'] as String? ?? message.payload.toString());
        break;
      default:
        setState(() => status = '${message.id.name}: ${message.payload}');
        break;
    }
  }

  Future<void> _send(MsgId id, Map<String, Object?> payload) async {
    requestBus.enqueue(GameMessage(id: id, payload: payload));
    // The authority owns its timer; this short wait only allows the UI test
    // harness to collect the corresponding sync packet after the next tick.
    await Future<void>.delayed(const Duration(milliseconds: 45));
    syncBus.flush();
  }

  Future<void> login() async {
    if (busy) return;
    setState(() { busy = true; status = '正在验证 Mock 账号…'; });
    await _send(MsgId.reqLogin, {'account': account.text.trim(), 'password': password.text});
    await Future<void>.delayed(const Duration(milliseconds: 20));
    syncBus.flush();
    if (mounted) setState(() => busy = false);
  }

  Future<void> selectRole(int index) async {
    if (busy) return;
    setState(() => busy = true);
    await _send(MsgId.reqSelectRole, {'roleIndex': index});
    if (mounted) setState(() => busy = false);
  }

  @override
  void dispose() {
    presentation.dispose();
    authority.dispose();
    account.dispose();
    password.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Mir2 · 双端消息联调')),
    body: Padding(
      padding: const EdgeInsets.all(18),
      child: Column(children: [
        if (!loggedIn) ...[
          TextField(controller: account, decoration: const InputDecoration(labelText: '账号')),
          TextField(controller: password, obscureText: true, decoration: const InputDecoration(labelText: '密码')),
          const SizedBox(height: 12),
          FilledButton(onPressed: busy ? null : login, child: const Text('登录（test / 123456）')),
        ] else if (!entered) ...[
          Text(status),
          const SizedBox(height: 8),
          const Text('角色列表'),
          for (var i = 0; i < roles.length; i++)
            ListTile(
              title: Text(roles[i].name),
              subtitle: Text('职业 ${roles[i].job} · 等级 ${roles[i].level} · HP ${roles[i].hp} · MP ${roles[i].mp}'),
              trailing: const Icon(Icons.chevron_right),
              onTap: busy ? null : () => selectRole(i),
            ),
        ] else
          Expanded(child: GameViewport(onRequest: _send)),
        const SizedBox(height: 10),
        Container(
          width: double.infinity,
          padding: const EdgeInsets.all(10),
          color: Colors.black54,
          child: Text('状态：$status\n消息日志：\n$log', maxLines: 6, overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 11)),
        ),
      ]),
    ),
  );
}

class GameViewport extends StatefulWidget {
  const GameViewport({super.key, required this.onRequest});
  final Future<void> Function(MsgId, Map<String, Object?>) onRequest;
  @override
  State<GameViewport> createState() => _GameViewportState();
}

class _GameViewportState extends State<GameViewport> {
  Offset stick = Offset.zero;
  bool running = false;

  void move(Offset local) {
    final delta = local - const Offset(58, 58);
    final normalized = delta.distance > 42 ? delta / delta.distance * 42 : delta;
    setState(() => stick = normalized);
    widget.onRequest(MsgId.reqMove, {
      'x': normalized.dx, 'y': normalized.dy, 'running': running,
    });
  }

  @override
  Widget build(BuildContext context) => Stack(children: [
    Positioned.fill(child: CustomPaint(painter: _StageOnePainter())),
    const Positioned(left: 12, top: 12, child: Text('五层画布骨架 · 当前仅 Map 网格测试层', style: TextStyle(fontSize: 11))),
    Positioned(left: 12, bottom: 12, child: GestureDetector(
      onPanUpdate: (details) => move(details.localPosition),
      onPanEnd: (_) => setState(() => stick = Offset.zero),
      child: SizedBox(width: 116, height: 116, child: CustomPaint(painter: _StickPainter(stick))),
    )),
    Positioned(right: 18, bottom: 24, child: Column(children: [
      FilledButton(onPressed: () => widget.onRequest(MsgId.reqAttack, const {}), child: const Text('攻击')),
      OutlinedButton(
        onPressed: () {
          setState(() => running = !running);
          widget.onRequest(MsgId.reqMove, {'x': 0, 'y': 0, 'running': running});
        },
        child: Text(running ? '跑步' : '行走'),
      ),
    ])),
  ]);
}

class _StageOnePainter extends CustomPainter {
  final RenderManager manager = createStageOneRenderManager();
  @override
  void paint(Canvas canvas, Size size) => manager.render(canvas, const Camera(), size);
  @override
  bool shouldRepaint(covariant _StageOnePainter oldDelegate) => false;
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
