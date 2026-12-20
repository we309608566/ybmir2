import 'dart:io';

/// Mir2 资源虚拟文件系统。默认根目录为手机共享存储中的 mir2。
class Mir2Vfs {
  Mir2Vfs._(this.root);

  static const String defaultRoot = '/storage/emulated/0/mir2';
  final Directory root;

  static Future<Mir2Vfs> initialize({
    String rootPath = defaultRoot,
  }) async {
    final directory = Directory(rootPath);
    if (!await directory.exists()) {
      throw FileSystemException('未找到传奇资源目录', rootPath);
    }
    return Mir2Vfs._(directory);
  }

  String get rootPath => root.path;

  Future<File> resolveFile(String relativePath) async {
    final normalized = relativePath.replaceAll('\\', '/');
    final direct = File('${root.path}/$normalized');
    if (await direct.exists()) return direct;

    // Android 共享存储通常大小写敏感；这里按目录逐层忽略大小写匹配。
    var current = root;
    final parts = normalized.split('/').where((part) => part.isNotEmpty).toList(growable: false);
    for (var partIndex = 0; partIndex < parts.length; partIndex++) {
      final part = parts[partIndex];
      if (!await current.exists()) {
        throw FileSystemException('资源路径不存在', relativePath);
      }
      FileSystemEntity? match;
      await for (final entity in current.list(followLinks: false)) {
        final name = entity.path.split(Platform.pathSeparator).last;
        if (name.toLowerCase() == part.toLowerCase()) {
          match = entity;
          break;
        }
      }
      if (match == null) {
        throw FileSystemException('找不到资源文件', relativePath);
      }
      if (partIndex == parts.length - 1) {
        if (match is File) return match;
        throw FileSystemException('资源不是文件', relativePath);
      }
      if (match is! Directory) {
        throw FileSystemException('资源目录结构错误', relativePath);
      }
      current = match;
    }
    throw FileSystemException('资源路径无效', relativePath);
  }

  Future<File> map(String name) => resolveFile('Map/$name');
  Future<File> data(String name) => resolveFile('Data/$name');

  Future<({File wil, File wix})> wilPair(String name) async {
    final base = name.toLowerCase().endsWith('.wil')
        ? name.substring(0, name.length - 4)
        : name;
    final wil = await data('$base.wil');
    final wix = await data('$base.wix');
    return (wil: wil, wix: wix);
  }

  Future<bool> hasRequiredClientResources() async {
    try {
      await map('0.map');
      await wilPair('Tiles');
      await wilPair('Hum');
      await wilPair('Prguse');
      return true;
    } on FileSystemException {
      return false;
    }
  }
}
