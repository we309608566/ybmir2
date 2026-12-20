import 'package:flutter/material.dart';
import 'screens/dir_select_screen.dart';
import 'screens/splash_screen.dart';
class YbMir2App extends StatelessWidget {
  const YbMir2App({super.key});
  static const String directoryRoute = '/directory';
  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'ybmir2', debugShowCheckedModeBanner: false,
    theme: ThemeData(colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF76552E)), useMaterial3: true),
    initialRoute: '/',
    routes: {'/': (_) => const SplashScreen(), directoryRoute: (_) => const DirSelectScreen()},
  );
}
