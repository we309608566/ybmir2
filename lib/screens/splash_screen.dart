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
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _requestPermission());
  }

  Future<void> _requestPermission() async {
    if (_busy) return;
    setState(() => _busy = true);

    final granted =
        await PermissionManager.instance.requestStoragePermission();
    if (!mounted) return;

    if (granted) {
      Navigator.of(context).pushReplacementNamed(YbMir2App.directoryRoute);
      return;
    }

    final message = PermissionManager.instance.statusText.value;
    setState(() {
      _busy = false;
      _message = message;
    });

    await showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (dialogContext) => AlertDialog(
        title: const Text('需要文件访问权限'),
        content: Text(message),
        actions: [
          TextButton(
            onPressed: () {
              Navigator.of(dialogContext).pop();
              openAppSettings();
            },
            child: const Text('打开系统设置'),
          ),
          TextButton(
            onPressed: () => Navigator.of(dialogContext).pop(),
            child: const Text('稍后重试'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Text(
                'ybmir2',
                style: TextStyle(fontSize: 30, fontWeight: FontWeight.bold),
              ),
              const SizedBox(height: 18),
              if (_busy) const CircularProgressIndicator(),
              const SizedBox(height: 16),
              Text(_message, textAlign: TextAlign.center),
              if (!_busy) ...[
                const SizedBox(height: 16),
                FilledButton(
                  onPressed: _requestPermission,
                  child: const Text('重新请求权限'),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
