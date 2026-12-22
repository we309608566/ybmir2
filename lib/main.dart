import 'package:flutter/material.dart';

import 'bootstrap.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final result = await Bootstrap.initialize();
  runApp(
    MaterialApp(
      debugShowCheckedModeBanner: false,
      title: 'YBMir2',
      theme: ThemeData.dark(),
      home: BatchAHomePage(results: result),
    ),
  );
}

class BatchAHomePage extends StatelessWidget {
  const BatchAHomePage({super.key, required this.results});

  final List<(String, bool, String)> results;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: SafeArea(
        child: LayoutBuilder(
          builder: (context, constraints) => SingleChildScrollView(
            child: ConstrainedBox(
              constraints: BoxConstraints(minHeight: constraints.maxHeight),
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    const Icon(Icons.sports_esports, size: 56),
                    const SizedBox(height: 16),
                    const Text(
                      'YBMir2 批次 A 框架自检',
                      textAlign: TextAlign.center,
                      style: TextStyle(fontSize: 22),
                    ),
                    const SizedBox(height: 16),
                    for (final item in results)
                      ListTile(
                        dense: true,
                        contentPadding: EdgeInsets.zero,
                        leading: Icon(
                          item.$2 ? Icons.check_circle : Icons.error_outline,
                        ),
                        title: Text(item.$1),
                        subtitle: Text(item.$3),
                      ),
                    const SizedBox(height: 12),
                    const Text(
                      '本批次仅验证框架初始化；真实协议与素材解码后置。',
                      textAlign: TextAlign.center,
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
