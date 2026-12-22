import 'dart:io';
import 'wil_frame.dart';
class WilParser {
  static Future<List<WilFrame>> parseWil(String path) async {
    final file = File(path);
    if (!await file.exists()) return const [];
    await file.openRead(0, 4).drain();
    // Binary format decoding is deliberately deferred until the target WIL/WIX variant is verified.
    return const [];
  }
}
