import 'dart:convert';
import 'dart:typed_data';

/// Wire facts verified against Delphi commit
/// 98711dad31567d9a7e272956f6c5a2487000848:
/// GameOfMir/Common/Grobal2.pas and GameOfMir/MirClient/EDcode.pas.
/// The active EDcode mode is OLDMODE; NEWMODE bit-mask transforms are disabled.
class DelphiMessageIds {
  DelphiMessageIds._();

  static const int queryCharacter = 100;
  static const int newCharacter = 101;
  static const int deleteCharacter = 102;
  static const int selectCharacter = 103;
  static const int selectServer = 104;
  static const int loginNoticeOk = 1018;

  static const int login = 2001;
  static const int registerAccount = 2002;
  static const int changePassword = 2003;
  static const int updateAccount = 2004;

  static const int certificationSuccess = 500;
  static const int certificationFail = 501;
  static const int needUpdateAccount = 531;
  static const int updateAccountSuccess = 532;
  static const int updateAccountFail = 533;
  static const int sendNotice = 658;
  static const int versionFail = 1106;
  static const int accountNotFound = 502;
  static const int passwordFail = 503;
  static const int registerSuccess = 504;
  static const int registerFail = 505;
  static const int changePasswordSuccess = 506;
  static const int changePasswordFail = 507;
  static const int characterList = 520;
  static const int createCharacterSuccess = 521;
  static const int createCharacterFail = 522;
  static const int deleteCharacterSuccess = 523;
  static const int deleteCharacterFail = 524;
  static const int startPlay = 525;
  static const int startFail = 526;
  static const int characterListFail = 527;
  static const int logon = 50;
  static const int outOfConnection = 528;
  static const int passwordAcceptedServerList = 529;
  static const int selectServerAccepted = 530;
}

class DelphiDefaultMessage {
  const DelphiDefaultMessage({
    required this.recog,
    required this.ident,
    this.param = 0,
    this.tag = 0,
    this.series = 0,
  });

  final int recog;
  final int ident;
  final int param;
  final int tag;
  final int series;
}

class DecodedDelphiPacket {
  const DecodedDelphiPacket({
    required this.sequence,
    required this.message,
    required this.body,
  });

  final int sequence;
  final DelphiDefaultMessage message;
  /// Raw decoded bytes. Text decoding is deliberately separate because the
  /// Delphi client uses the Windows ANSI code page, not UTF-8.
  final Uint8List body;
}

class EncodedDelphiPacket {
  const EncodedDelphiPacket({required this.sequence, required this.payload});

  final int sequence;
  /// Encoded payload without the outer #sequence and ! delimiters.
  final String payload;
}

class DelphiLegacyProtocolCodec {
  DelphiLegacyProtocolCodec._();

  static const int defaultMessageSize = 12;
  static const int encodedDefaultMessageSize = 16;
  static const int frameStart = 0x23; // '#'
  static const int frameEnd = 0x21; // '!'
  static const int sixBitBase = 0x3c;

  /// Delphi EDcode.Encode6BitBuf in OLDMODE. It maps source bytes to
  /// 6-bit characters by packing bits MSB-first and adding 0x3C.
  static String encode6Bit(Uint8List source) {
    final output = <int>[];
    var accumulator = 0;
    var bitCount = 0;

    for (final byte in source) {
      accumulator = (accumulator << 8) | byte;
      bitCount += 8;
      while (bitCount >= 6) {
        bitCount -= 6;
        output.add(((accumulator >> bitCount) & 0x3f) + sixBitBase);
        accumulator = bitCount == 0
            ? 0
            : accumulator & ((1 << bitCount) - 1);
      }
    }

    if (bitCount > 0) {
      output.add(((accumulator << (6 - bitCount)) & 0x3f) + sixBitBase);
    }
    return String.fromCharCodes(output);
  }

  /// Delphi EDcode.Decode6BitBuf in OLDMODE. Invalid characters are rejected
  /// rather than silently turning malformed network data into a message.
  static Uint8List decode6Bit(String source) {
    final output = <int>[];
    var accumulator = 0;
    var bitCount = 0;

    for (final codeUnit in source.codeUnits) {
      final value = codeUnit - sixBitBase;
      if (value < 0 || value > 0x3f) {
        throw FormatException('Invalid Delphi 6-bit character: $codeUnit');
      }
      accumulator = (accumulator << 6) | value;
      bitCount += 6;
      while (bitCount >= 8) {
        bitCount -= 8;
        output.add((accumulator >> bitCount) & 0xff);
        accumulator = bitCount == 0
            ? 0
            : accumulator & ((1 << bitCount) - 1);
      }
    }
    return Uint8List.fromList(output);
  }

  static Uint8List encodeDefaultMessage(DelphiDefaultMessage message) {
    _checkUnsigned(message.ident, 0xffff, 'ident');
    _checkUnsigned(message.param, 0xffff, 'param');
    _checkUnsigned(message.tag, 0xffff, 'tag');
    _checkUnsigned(message.series, 0xffff, 'series');
    final data = ByteData(defaultMessageSize)
      ..setInt32(0, message.recog, Endian.little)
      ..setUint16(4, message.ident, Endian.little)
      ..setUint16(6, message.param, Endian.little)
      ..setUint16(8, message.tag, Endian.little)
      ..setUint16(10, message.series, Endian.little);
    return data.buffer.asUint8List();
  }

  static DelphiDefaultMessage decodeDefaultMessage(Uint8List bytes) {
    if (bytes.length != defaultMessageSize) {
      throw FormatException(
        'TDefaultMessage must be $defaultMessageSize bytes, got ${bytes.length}.',
      );
    }
    final data = ByteData.sublistView(bytes);
    return DelphiDefaultMessage(
      recog: data.getInt32(0, Endian.little),
      ident: data.getUint16(4, Endian.little),
      param: data.getUint16(6, Endian.little),
      tag: data.getUint16(8, Endian.little),
      series: data.getUint16(10, Endian.little),
    );
  }

  /// The source concatenates EncodeMessage(header) + EncodeString(body).
  /// The 12-byte header encodes to exactly 16 characters, so the boundary is
  /// byte-aligned and can be decoded independently.
  static String encodePayload(
    DelphiDefaultMessage message, {
    Uint8List? body,
  }) {
    return encode6Bit(encodeDefaultMessage(message)) +
        encode6Bit(body ?? Uint8List(0));
  }

  static DecodedDelphiPacket decodePayload({
    required int sequence,
    required String payload,
  }) {
    if (payload.length < encodedDefaultMessageSize) {
      throw FormatException(
        'Delphi packet header is truncated: ${payload.length} encoded chars.',
      );
    }
    final header = decode6Bit(
      payload.substring(0, encodedDefaultMessageSize),
    );
    if (header.length != defaultMessageSize) {
      throw const FormatException('Decoded TDefaultMessage size mismatch.');
    }
    return DecodedDelphiPacket(
      sequence: sequence,
      message: decodeDefaultMessage(header),
      body: decode6Bit(payload.substring(encodedDefaultMessageSize)),
    );
  }

  /// The legacy client wraps payloads as #<single digit sequence><payload>!.
  static String wrapPacket(int sequence, String payload) {
    if (sequence < 1 || sequence > 9) {
      throw RangeError.range(sequence, 1, 9, 'sequence');
    }
    return '#$sequence$payload!';
  }

  static Uint8List asciiBody(String value) {
    final bytes = <int>[];
    for (final rune in value.runes) {
      if (rune > 0x7f) {
        throw ArgumentError(
          'Non-ASCII text requires the verified Windows ANSI code-page adapter.',
        );
      }
      bytes.add(rune);
    }
    return Uint8List.fromList(bytes);
  }

  static String loginRequest(String account, String password, {int sequence = 1}) {
    final body = asciiBody('$account/$password');
    return wrapPacket(
      sequence,
      encodePayload(
        const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.login),
        body: body,
      ),
    );
  }

  /// Run-gateway authentication is a legacy encoded string packet without
  /// a TDefaultMessage header (ClMain.SendRunLogin).
  static String runLoginPayload({
    required String account,
    required String characterName,
    required int certification,
    required int clientVersion,
    required int runLoginCode,
  }) =>
      encode6Bit(asciiBody(
        '**$account/$characterName/$certification/$clientVersion/$runLoginCode',
      ));

  static Uint8List loginBodyBytes(
    Uint8List accountBytes,
    Uint8List passwordBytes,
  ) =>
      _concatBytes([
        accountBytes,
        Uint8List.fromList([0x2f]),
        passwordBytes,
      ]);

  static Uint8List changePasswordBodyBytes(
    Uint8List accountBytes,
    Uint8List oldPasswordBytes,
    Uint8List newPasswordBytes,
  ) =>
      _concatBytes([
        accountBytes,
        Uint8List.fromList([0x09]),
        oldPasswordBytes,
        Uint8List.fromList([0x09]),
        newPasswordBytes,
      ]);

  static Uint8List selectCharacterBodyBytes(
    String account,
    Uint8List characterNameBytes,
  ) {
    final prefix = asciiBody('$account/');
    return _concatBytes([prefix, characterNameBytes]);
  }

  static Uint8List newCharacterBodyBytes(
    String account,
    Uint8List characterNameBytes,
    int hair,
    int job,
    int sex,
  ) {
    final prefix = asciiBody('$account/');
    final suffix = asciiBody('/$hair/$job/$sex');
    return _concatBytes([prefix, characterNameBytes, suffix]);
  }

  static Uint8List runLoginBodyBytes({
    required String account,
    required Uint8List characterNameBytes,
    required int certification,
    required int clientVersion,
    required int runLoginCode,
  }) {
    final prefix = asciiBody('**$account/');
    final suffix = asciiBody(
      '/$certification/$clientVersion/$runLoginCode',
    );
    return _concatBytes([prefix, characterNameBytes, suffix]);
  }

  static Uint8List _concatBytes(List<Uint8List> parts) {
    final length = parts.fold<int>(0, (total, part) => total + part.length);
    final result = Uint8List(length);
    var offset = 0;
    for (final part in parts) {
      result.setRange(offset, offset + part.length, part);
      offset += part.length;
    }
    return result;
  }

  static String selectServerRequest(String serverName, {int sequence = 1}) {
    return wrapPacket(
      sequence,
      encodePayload(
        const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.selectServer),
        body: asciiBody(serverName),
      ),
    );
  }

  static String changePasswordRequest(
    String account,
    String oldPassword,
    String newPassword, {
    int sequence = 1,
  }) {
    return wrapPacket(
      sequence,
      encodePayload(
        const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.changePassword),
        body: asciiBody('$account\t$oldPassword\t$newPassword'),
      ),
    );
  }

  static String queryCharacterRequest(
    String account,
    int certification, {
    int sequence = 1,
  }) {
    return wrapPacket(
      sequence,
      encodePayload(
        const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.queryCharacter),
        body: asciiBody('$account/$certification'),
      ),
    );
  }

  static String newCharacterRequest(
    String account,
    String name,
    int hair,
    int job,
    int sex, {
    int sequence = 1,
  }) {
    return wrapPacket(
      sequence,
      encodePayload(
        const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.newCharacter),
        body: asciiBody('$account/$name/$hair/$job/$sex'),
      ),
    );
  }

  static String deleteCharacterRequest(String name, {int sequence = 1}) {
    return wrapPacket(
      sequence,
      encodePayload(
        const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.deleteCharacter),
        body: asciiBody(name),
      ),
    );
  }

  static String selectCharacterRequest(
    String account,
    String name, {
    int sequence = 1,
  }) {
    return wrapPacket(
      sequence,
      encodePayload(
        const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.selectCharacter),
        body: asciiBody('$account/$name'),
      ),
    );
  }

  /// Encode a Delphi request whose body is a fixed binary record (for
  /// example TUserEntry + TUserEntryAdd). The caller must construct the exact
  /// Delphi short-string record bytes using the original Windows ANSI code
  /// page; this method only applies the verified 6-bit transport encoding.
  static String binaryBodyRequest(
    int messageId,
    Uint8List body, {
    int sequence = 1,
  }) {
    return wrapPacket(
      sequence,
      encodePayload(
        DelphiDefaultMessage(recog: 0, ident: messageId),
        body: body,
      ),
    );
  }

  static void _checkUnsigned(int value, int max, String name) {
    if (value < 0 || value > max) {
      throw RangeError.range(value, 0, max, name);
    }
  }
}

/// Reassembles TCP chunks into legacy #n...! packets. The standalone '*'
/// acknowledgement is surfaced to the caller so the gateway can echo it,
/// matching TfrmMain.CSocketRead.
class DelphiPacketStreamDecoder {
  String _pending = '';

  int get bufferedCharacters => _pending.length;

  List<EncodedDelphiPacket> add(Uint8List bytes) {
    _pending += latin1.decode(bytes, allowInvalid: false);
    final packets = <EncodedDelphiPacket>[];

    while (true) {
      final start = _pending.indexOf('#');
      if (start < 0) {
        // Keep a trailing partial prefix only; other characters cannot begin
        // a legacy packet and are discarded as transport noise.
        _pending = _pending.endsWith('#') ? '#' : '';
        break;
      }
      if (start > 0) _pending = _pending.substring(start);
      final end = _pending.indexOf('!', 1);
      if (end < 0) break;
      if (_pending.length < 3) {
        _pending = _pending.substring(end + 1);
        continue;
      }

      final sequenceCode = _pending.codeUnitAt(1);
      final sequence = sequenceCode - 0x30;
      if (sequence < 1 || sequence > 9) {
        _pending = _pending.substring(end + 1);
        continue;
      }
      packets.add(EncodedDelphiPacket(
        sequence: sequence,
        payload: _pending.substring(2, end),
      ));
      _pending = _pending.substring(end + 1);
    }
    return packets;
  }

  int takeAcknowledgementCount(Uint8List bytes) =>
      latin1.decode(bytes, allowInvalid: false).split('*').length - 1;

  void clear() => _pending = '';
}
