import 'dart:typed_data';

import 'packet_priority.dart';

enum Mir2ProtocolVariant { legacy6Bit }

/// A decoded server packet. Payload contains the decoded bytes following the
/// 12-byte TDefaultMessage header; receiveTime is captured by the network isolate.
class GamePacket {
  GamePacket({
    required this.packetId,
    required Uint8List payload,
    required this.receiveTime,
    required this.priority,
    this.variant = Mir2ProtocolVariant.legacy6Bit,
  }) : payload = Uint8List.fromList(payload);

  final int packetId;
  final Uint8List payload;
  final DateTime receiveTime;
  final PacketPriority priority;
  final Mir2ProtocolVariant variant;

  Map<String, Object> toMessage() => <String, Object>{
        'packetId': packetId,
        'payload': payload,
        'receiveMicros': receiveTime.microsecondsSinceEpoch,
        'priority': priority.index,
        'variant': variant.index,
      };

  factory GamePacket.fromMessage(Map<Object?, Object?> message) {
    final rawPayload = message['payload'];
    if (rawPayload is! Uint8List) {
      throw const FormatException('Packet payload is not Uint8List');
    }
    final priorityIndex = message['priority'] as int? ?? 1;
    final safePriority =
        priorityIndex.clamp(0, PacketPriority.values.length - 1).toInt();
    return GamePacket(
      packetId: message['packetId'] as int,
      payload: rawPayload,
      receiveTime: DateTime.fromMicrosecondsSinceEpoch(
        message['receiveMicros'] as int,
      ),
      priority: PacketPriority.values[safePriority],
      variant: Mir2ProtocolVariant.values[
        ((message['variant'] as int?) ?? 0)
            .clamp(0, Mir2ProtocolVariant.values.length - 1)
            .toInt(),
      ],
    );
  }
}

/// Verified MIR2 legacy wire primitives, matching Delphi EDcode and mirgo:
/// TDefaultMessage = 12 little-endian bytes, 6Bit encoded to 16 characters.
class Mir2LegacyCodec {
  static const int defaultMessageBytes = 12;
  static const int defaultMessageEncodedLength = 16;
  static const int encodeOffset = 0x3c;

  static Uint8List decode6Bit(String source) {
    if (source.isEmpty) return Uint8List(0);
    final output = <int>[];
    var bitBuffer = 0;
    var bitCount = 0;
    for (final code in source.codeUnits) {
      final value = code - encodeOffset;
      if (value < 0 || value > 0x3f) {
        throw const FormatException('Invalid MIR2 6Bit character');
      }
      bitBuffer = (bitBuffer << 6) | value;
      bitCount += 6;
      while (bitCount >= 8) {
        bitCount -= 8;
        output.add((bitBuffer >> bitCount) & 0xff);
      }
      bitBuffer &= (1 << bitCount) - 1;
    }
    return Uint8List.fromList(output);
  }

  static String encode6Bit(Uint8List source) {
    if (source.isEmpty) return '';
    final out = StringBuffer();
    var bitBuffer = 0;
    var bitCount = 0;
    for (final byte in source) {
      bitBuffer = (bitBuffer << 8) | byte;
      bitCount += 8;
      while (bitCount >= 6) {
        bitCount -= 6;
        out.writeCharCode(((bitBuffer >> bitCount) & 0x3f) + encodeOffset);
      }
      bitBuffer &= (1 << bitCount) - 1;
    }
    if (bitCount > 0) {
      out.writeCharCode(((bitBuffer << (6 - bitCount)) & 0x3f) + encodeOffset);
    }
    return out.toString();
  }

  static String encodeString(String value) =>
      encode6Bit(Uint8List.fromList(value.codeUnits));

  static String decodeString(Uint8List value) =>
      String.fromCharCodes(value);

  static String encodeDefaultMessage({
    required int packetId,
    int recog = 0,
    int param = 0,
    int tag = 0,
    int series = 0,
  }) {
    final bytes = Uint8List(defaultMessageBytes);
    final data = ByteData.sublistView(bytes);
    data.setInt32(0, recog, Endian.little);
    data.setUint16(4, packetId, Endian.little);
    data.setUint16(6, param, Endian.little);
    data.setUint16(8, tag, Endian.little);
    data.setUint16(10, series, Endian.little);
    return encode6Bit(bytes);
  }

  /// Detects only variants backed by verified source. Unknown wire layouts
  /// return null and must not be force-decoded.
  static Mir2ProtocolVariant? detectVariant(String encoded) {
    if (encoded.length < defaultMessageEncodedLength) return null;
    try {
      final header = decode6Bit(
        encoded.substring(0, defaultMessageEncodedLength),
      );
      if (header.length < defaultMessageBytes) return null;
      return Mir2ProtocolVariant.legacy6Bit;
    } on FormatException {
      return null;
    }
  }

  static GamePacket decodeMessage(String encoded, DateTime receiveTime) {
    if (detectVariant(encoded) == null) {
      throw const FormatException('Unknown MIR2 protocol variant or malformed header');
    }
    final header = decode6Bit(
      encoded.substring(0, defaultMessageEncodedLength),
    );
    if (header.length < defaultMessageBytes) {
      throw const FormatException('Invalid MIR2 TDefaultMessage header');
    }
    final packetId = ByteData.sublistView(header).getUint16(4, Endian.little);
    final body = encoded.length == defaultMessageEncodedLength
        ? Uint8List(0)
        : decode6Bit(encoded.substring(defaultMessageEncodedLength));
    return GamePacket(
      packetId: packetId,
      payload: body,
      receiveTime: receiveTime,
      priority: priorityForPacketId(packetId),
    );
  }

  static String frame(String encodedPayload, {int sequence = 1}) {
    if (sequence < 1 || sequence > 9) {
      throw RangeError.range(sequence, 1, 9, 'sequence');
    }
    return '#$sequence$encodedPayload!';
  }
}
