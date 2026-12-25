import 'dart:io';

/// Checks the required external resource folders without mutating user assets.
class ResourceDirectoryValidator {
  static const requiredDirectories = <String>['data', 'map', 'wav', 'server'];

  static Future<List<String>> missingDirectories(Directory root) async {
    final missing = <String>[];
    for (final name in requiredDirectories) {
      final directory = Directory(
        '${root.path}${Platform.pathSeparator}$name',
      );
      if (!await directory.exists()) {
        missing.add(name);
      }
    }
    return List.unmodifiable(missing);
  }
}
