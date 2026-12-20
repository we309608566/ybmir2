import 'package:flutter/material.dart';
import 'manager/global_game_config.dart';
import 'screens/splash_screen.dart';

class YbMir2App extends StatelessWidget {
  const YbMir2App({super.key});
  @override
  Widget build(BuildContext context) {
    GlobalGameConfig.instance;
    return MaterialApp(
      title: 'ybmir2',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        brightness: Brightness.dark,
        colorScheme: ColorScheme.fromSeed(
          seedColor: const Color(0xFF8D6E43),
          brightness: Brightness.dark,
        ),
        scaffoldBackgroundColor: const Color(0xFF171512),
        useMaterial3: true,
      ),
      home: const SplashScreen(),
    );
  }
}
