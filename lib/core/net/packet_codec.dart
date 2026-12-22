import 'dart:typed_data';

/// Placeholder packet layout for framework checks only.
/// Verify against Delphi before real protocol use.
class PacketCodec {
  static const int magic = 0xAA55AA55;
  static const int headerSize = 14;
  static const int bodyOffset = 22;

  static Uint8List encode(int messageId, Uint8List body) {
    final data = Uint8List(bodyOffset + body.length);
    final view = ByteData.sublistView(data);
    view.setUint32(0, magic, Endian.little);
    view.setUint32(4, body.length + headerSize, Endian.little);
    view.setUint16(16, messageId, Endian.little);
    data.setRange(bodyOffset, data.length, body);
    return data;
  }

  static List<Uint8List> decode(Uint8List bytes) {
    if (bytes.length < bodyOffset) {
      return const [];
    }
    if (ByteData.sublistView(bytes).getUint32(0, Endian.little) != magic) {
      return const [];
    }
    return [Uint8List.fromList(bytes)];
  }

  static int? msgIdOf(Uint8List packet) {
    if (packet.length < bodyOffset) {
      return null;
    }
    return ByteData.sublistView(packet).getUint16(16, Endian.little);
  }

  static Uint8List bodyOf(Uint8List packet) {
    if (packet.length < bodyOffset) {
      return Uint8List(0);
    }
    return Uint8List.sublistView(packet, bodyOffset);
  }
}
