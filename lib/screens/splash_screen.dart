import 'package:flutter/material.dart';
import 'package:permission_handler/permission_handler.dart';
import '../app.dart';
import '../manager/permission_manager.dart';
class SplashScreen extends StatefulWidget {
  const SplashScreen({super.key});
  @override
  State<SplashScreen> createState() => _SplashScreenState();
}
class _SplashScreenState extends State<SplashScreen> {
  bool _busy = false;
  String _message = '正在检查文件访问权限';
  @override
  void initState() { super.initState(); WidgetsBinding.instance.addPostFrameCallback((_) => _request()); }
  Future<void> _request() async {
    if (_busy) return; setState(() => _busy = true);
    final ok = await PermissionManager.instance.requestStoragePermission();
    if (!mounted) return;
    if (ok) { Navigator.of(context).pushReplacementNamed(YbMir2App.directoryRoute); }
    else { setState(() { _busy = false; _message = PermissionManager.instance.statusText.value; }); }
  }
  @override
  Widget build(BuildContext context) => Scaffold(body: Center(child: Padding(
    padding: const EdgeInsets.all(24), child: Column(mainAxisSize: MainAxisSize.min, children: [
      const Text('ybmir2', style: TextStyle(fontSize: 30, fontWeight: FontWeight.bold)),
      const SizedBox(height: 18), if (_busy) const CircularProgressIndicator(),
      const SizedBox(height: 16), Text(_message, textAlign: TextAlign.center),
      if (!_busy) ...[const SizedBox(height: 16), FilledButton(onPressed: _request, child: const Text('重新请求权限')),
        TextButton(onPressed: openAppSettings, child: const Text('打开系统设置'))],
    ]),
  )));
}
