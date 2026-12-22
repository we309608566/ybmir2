import 'dart:typed_data';

import 'delphi_legacy_protocol.dart';

class DelphiServerListEntry {
  const DelphiServerListEntry({required this.nameBytes, required this.status});

  /// Windows-ANSI bytes are retained without lossy UTF-8 conversion.
  final Uint8List nameBytes;
  final int status;
}

class DelphiCharacterSlot {
  const DelphiCharacterSlot({
    required this.nameBytes,
    required this.job,
    required this.hair,
    required this.level,
    required this.sex,
    required this.selected,
  });

  final Uint8List nameBytes;
  final int job;
  final int hair;
  final int level;
  final int sex;
  final bool selected;

  bool get isValid => nameBytes.isNotEmpty && level > 0;
}

class DelphiGatewayEndpoint {
  const DelphiGatewayEndpoint({
    required this.host,
    required this.port,
    this.certification,
  });

  final String host;
  final int port;
  final int? certification;
}

class DelphiLoginResponseParser {
  DelphiLoginResponseParser._();

  /// SM_PASSOK_SELECTSERVER: TfrmMain.ClientGetPasswordOK uses Series,
  /// capped at six, then reads name/status pairs separated by '/'.
  static List<DelphiServerListEntry> parseServerList(
    DecodedDelphiPacket packet,
  ) {
    if (packet.message.ident !=
        DelphiMessageIds.passwordAcceptedServerList) {
      throw ArgumentError('Packet is not SM_PASSOK_SELECTSERVER.');
    }
    final count = packet.message.series.clamp(0, 6);
    final fields = _split(packet.body, 0x2f);
    if (fields.length < count * 2) {
      throw FormatException(
        'Server list body has ${fields.length} fields; expected ${count * 2}.',
      );
    }
    final entries = <DelphiServerListEntry>[];
    for (var index = 0; index < count; index++) {
      final name = fields[index * 2];
      final status = _parseAsciiInt(fields[index * 2 + 1]);
      if (name.isEmpty) continue;
      entries.add(DelphiServerListEntry(
        nameBytes: Uint8List.fromList(name),
        status: status,
      ));
    }
    return List.unmodifiable(entries);
  }

  /// SM_SELECTSERVER_OK: decoded body is runAddress/runPort/certification.
  static DelphiGatewayEndpoint parseCharacterGateway(
    DecodedDelphiPacket packet,
  ) {
    if (packet.message.ident != DelphiMessageIds.selectServerAccepted) {
      throw ArgumentError('Packet is not SM_SELECTSERVER_OK.');
    }
    final fields = _split(packet.body, 0x2f);
    if (fields.length < 3) {
      throw const FormatException('Character gateway response is incomplete.');
    }
    final host = _ascii(fields[0]);
    final port = _parseAsciiInt(fields[1]);
    final certification = _parseAsciiInt(fields[2]);
    if (host.isEmpty || port < 1 || port > 65535) {
      throw const FormatException('Character gateway endpoint is invalid.');
    }
    return DelphiGatewayEndpoint(
      host: host,
      port: port,
      certification: certification,
    );
  }

  /// SM_QUERYCHR: two fixed character slots, each name/job/hair/level/sex.
  /// A leading '*' on the name marks the selected character.
  static List<DelphiCharacterSlot> parseCharacters(
    DecodedDelphiPacket packet,
  ) {
    if (packet.message.ident != DelphiMessageIds.characterList) {
      throw ArgumentError('Packet is not SM_QUERYCHR.');
    }
    final fields = _split(packet.body, 0x2f);
    if (fields.length < 10) {
      throw FormatException(
        'Character list body has ${fields.length} fields; expected 10.',
      );
    }
    final slots = <DelphiCharacterSlot>[];
    for (var index = 0; index < 2; index++) {
      final base = index * 5;
      final rawName = fields[base];
      final selected = rawName.isNotEmpty && rawName.first == 0x2a;
      final name = selected ? rawName.sublist(1) : rawName;
      slots.add(DelphiCharacterSlot(
        nameBytes: Uint8List.fromList(name),
        job: _parseAsciiInt(fields[base + 1]),
        hair: _parseAsciiInt(fields[base + 2]),
        level: _parseAsciiInt(fields[base + 3]),
        sex: _parseAsciiInt(fields[base + 4]),
        selected: selected,
      ));
    }
    return List.unmodifiable(slots);
  }

  /// SM_STARTPLAY: decoded body is runAddress/runPort.
  static DelphiGatewayEndpoint parseRunGateway(DecodedDelphiPacket packet) {
    if (packet.message.ident != DelphiMessageIds.startPlay) {
      throw ArgumentError('Packet is not SM_STARTPLAY.');
    }
    final fields = _split(packet.body, 0x2f);
    if (fields.length < 2) {
      throw const FormatException('Run gateway response is incomplete.');
    }
    final host = _ascii(fields[0]);
    final port = _parseAsciiInt(fields[1]);
    if (host.isEmpty || port < 1 || port > 65535) {
      throw const FormatException('Run gateway endpoint is invalid.');
    }
    return DelphiGatewayEndpoint(host: host, port: port);
  }

  static List<Uint8List> _split(Uint8List bytes, int delimiter) {
    final fields = <Uint8List>[];
    var start = 0;
    for (var index = 0; index < bytes.length; index++) {
      if (bytes[index] == delimiter) {
        fields.add(Uint8List.sublistView(bytes, start, index));
        start = index + 1;
      }
    }
    fields.add(Uint8List.sublistView(bytes, start));
    return fields;
  }

  static String _ascii(Uint8List bytes) {
    for (final byte in bytes) {
      if (byte > 0x7f) {
        throw const FormatException(
          'Non-ASCII gateway endpoint; malformed response or encoding mismatch.',
        );
      }
    }
    return String.fromCharCodes(bytes);
  }

  static int _parseAsciiInt(Uint8List bytes) =>
      int.tryParse(_ascii(bytes)) ?? 0;
}
