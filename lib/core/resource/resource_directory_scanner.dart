import 'dart:io';

/// Discovers files in the four original resource domains without decoding them.
class ResourceDirectoryScanner {
  ResourceDirectoryScanner({required this.rootPath});

  final String rootPath;

  Future<ResourceDirectoryReport> scan() async {
    final root = Directory(rootPath);
    if (!await root.exists()) {
      return ResourceDirectoryReport(
        rootPath: rootPath,
        rootExists: false,
        missingDirectories: const ['data', 'map', 'wav', 'server'],
        filesByDirectory: const {},
        extensionCounts: const {},
      );
    }

    final missing = <String>[];
    final filesByDirectory = <String, List<String>>{};
    final extensionCounts = <String, int>{};

    for (final name in const ['data', 'map', 'wav', 'server']) {
      final directory = Directory(rootPath.endsWith('/')
          ? rootPath + name
          : rootPath + '/' + name);
      if (!await directory.exists()) {
        missing.add(name);
        filesByDirectory[name] = const [];
        continue;
      }

      final files = <String>[];
      await for (final entity
          in directory.list(recursive: true, followLinks: false)) {
        if (entity is! File) continue;
        final prefix = directory.path.endsWith('/')
            ? directory.path
            : directory.path + '/';
        final relativePath = entity.path.startsWith(prefix)
            ? entity.path.substring(prefix.length)
            : entity.path;
        files.add(relativePath);
        final basename = relativePath.split('/').last;
        final dot = basename.lastIndexOf('.');
        if (dot > 0 && dot < basename.length - 1) {
          final extension = basename.substring(dot + 1).toLowerCase();
          final key = name + ':' + extension;
          extensionCounts[key] = (extensionCounts[key] ?? 0) + 1;
        }
      }
      files.sort();
      filesByDirectory[name] = List.unmodifiable(files);
    }

    return ResourceDirectoryReport(
      rootPath: rootPath,
      rootExists: true,
      missingDirectories: List.unmodifiable(missing),
      filesByDirectory: Map.unmodifiable(filesByDirectory),
      extensionCounts: Map.unmodifiable(extensionCounts),
    );
  }
}

class ResourceDirectoryReport {
  const ResourceDirectoryReport({
    required this.rootPath,
    required this.rootExists,
    required this.missingDirectories,
    required this.filesByDirectory,
    required this.extensionCounts,
  });

  final String rootPath;
  final bool rootExists;
  final List<String> missingDirectories;
  final Map<String, List<String>> filesByDirectory;
  final Map<String, int> extensionCounts;

  bool get isReady => rootExists && missingDirectories.isEmpty;

  int get totalFiles =>
      filesByDirectory.values.fold(0, (total, files) => total + files.length);
}
