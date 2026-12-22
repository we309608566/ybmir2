class IniParser {
  static Map<String, Map<String, String>> parse(String source) {
    final result = <String, Map<String, String>>{'': <String, String>{}};
    var section = '';
    for (final raw in source.split(RegExp(r'\r?\n'))) {
      final line = raw.trim();
      if (line.isEmpty || line.startsWith(';') || line.startsWith('#')) {
        continue;
      }
      if (line.startsWith('[') && line.endsWith(']')) {
        section = line.substring(1, line.length - 1).trim();
        result.putIfAbsent(section, () => <String, String>{});
        continue;
      }
      final index = line.indexOf('=');
      if (index > 0) {
        result.putIfAbsent(section, () => <String, String>{})
            [line.substring(0, index).trim()] = line.substring(index + 1).trim();
      }
    }
    return result;
  }
}
