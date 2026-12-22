import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/network/delphi_legacy_protocol.dart';

void main() {
  group('Delphi 6-bit codec (EDcode.pas OLDMODE)', () {
    test('matches the source-derived 12-byte TDefaultMessage fixture', () {
      final message = const DelphiDefaultMessage(recog: 0, ident: 2001);
      final bytes = DelphiLegacyProtocolCodec.encodeDefaultMessage(message);

      expect(bytes.toList(), [
        0x00, 0x00, 0x00, 0x00,
        0xd1, 0x07,
        0x00, 0x00,
        0x00, 0x00,
        0x00, 0x00,
      ]);
      expect(
        DelphiLegacyProtocolCodec.encode6Bit(bytes),
        '<<<<<I@C<<<<<<<<',
      );
    });

    test('matches the Delphi 6-bit string fixture', () {
      expect(
        DelphiLegacyProtocolCodec.encode6Bit(
          Uint8List.fromList(ascii.encode('user/pass')),
        ),
        'YSIaX^ylTSIo',
      );
    });

    test('decodes the default message fields in little-endian order', () {
      final bytes = Uint8List.fromList([
        0x78, 0x56, 0x34, 0x12,
        0xd1, 0x07,
        0x02, 0x00,
        0x03, 0x00,
        0x04, 0x00,
      ]);
      final decoded = DelphiLegacyProtocolCodec.decodeDefaultMessage(bytes);

      expect(decoded.recog, 0x12345678);
      expect(decoded.ident, 2001);
      expect(decoded.param, 2);
      expect(decoded.tag, 3);
      expect(decoded.series, 4);
    });

    test('round trips a complete login request payload', () {
      const message = DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.login);
      final payload = DelphiLegacyProtocolCodec.encodePayload(
        message,
        body: DelphiLegacyProtocolCodec.asciiBody('user/pass'),
      );
      final decoded = DelphiLegacyProtocolCodec.decodePayload(
        sequence: 3,
        payload: payload,
      );

      expect(decoded.sequence, 3);
      expect(decoded.message.ident, DelphiMessageIds.login);
      expect(decoded.message.recog, 0);
      expect(ascii.decode(decoded.body), 'user/pass');
    });

    test('matches the unheaded Delphi run-login payload', () {
      expect(
        DelphiLegacyProtocolCodec.runLoginPayload(
          account: 'user',
          characterName: 'hero',
          certification: 123,
          clientVersion: 20100926,
          runLoginCode: 7,
        ),
        'F^eqXrQnGr]aXbxkHODoGoDlHO<lJODrGoX',
      );
    });

    test('wraps packets with the legacy single-digit sequence delimiter', () {
      expect(
        DelphiLegacyProtocolCodec.wrapPacket(9, 'PAYLOAD'),
        '#9PAYLOAD!',
      );
      expect(
        () => DelphiLegacyProtocolCodec.wrapPacket(10, 'PAYLOAD'),
        throwsRangeError,
      );
    });

    test('rejects non-ASCII until the Windows ANSI adapter is supplied', () {
      expect(
        () => DelphiLegacyProtocolCodec.asciiBody('角色'),
        throwsArgumentError,
      );
    });

    test('reassembles partial TCP frames and multiple packets', () {
      final stream = DelphiPacketStreamDecoder();
      final first = ascii.encode('#1HEADER');
      final second = ascii.encode('!#2BODY!');

      expect(stream.add(Uint8List.fromList(first)), isEmpty);
      final packets = stream.add(Uint8List.fromList(second));

      expect(packets, hasLength(2));
      expect(packets[0].sequence, 1);
      expect(packets[0].payload, 'HEADER');
      expect(packets[1].sequence, 2);
      expect(packets[1].payload, 'BODY');
      expect(stream.bufferedCharacters, 0);
    });

    test('counts acknowledgement markers independently of packet framing', () {
      final stream = DelphiPacketStreamDecoder();
      expect(
        stream.takeAcknowledgementCount(
          Uint8List.fromList(ascii.encode('*#1X!*')),
        ),
        2,
      );
    });
  });
}
