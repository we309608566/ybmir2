import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/network/delphi_legacy_protocol.dart';
import 'package:ybmir2/core/network/delphi_login_responses.dart';

DecodedDelphiPacket packet({
  required int id,
  int series = 0,
  required String body,
}) {
  final payload = DelphiLegacyProtocolCodec.encodePayload(
    DelphiDefaultMessage(recog: 0, ident: id, series: series),
    body: DelphiLegacyProtocolCodec.asciiBody(body),
  );
  return DelphiLegacyProtocolCodec.decodePayload(
    sequence: 1,
    payload: payload,
  );
}

void main() {
  group('Delphi pre-game response parser', () {
    test('parses the server list count from Series and name/status pairs', () {
      final servers = DelphiLoginResponseParser.parseServerList(packet(
        id: DelphiMessageIds.passwordAcceptedServerList,
        series: 2,
        body: 'Realm A/1/Realm B/0/',
      ));

      expect(servers, hasLength(2));
      expect(String.fromCharCodes(servers[0].nameBytes), 'Realm A');
      expect(servers[0].status, 1);
      expect(String.fromCharCodes(servers[1].nameBytes), 'Realm B');
      expect(servers[1].status, 0);
    });

    test('preserves non-ASCII server-name bytes without UTF-8 corruption', () {
      final payload = DelphiLegacyProtocolCodec.encodePayload(
        const DelphiDefaultMessage(
          recog: 0,
          ident: DelphiMessageIds.passwordAcceptedServerList,
          series: 1,
        ),
        body: Uint8List.fromList([0xd6, 0xd0, 0xb9, 0xfa, 0x2f, 0x31, 0x2f]),
      );
      final decoded = DelphiLegacyProtocolCodec.decodePayload(
        sequence: 1,
        payload: payload,
      );
      final servers = DelphiLoginResponseParser.parseServerList(decoded);

      expect(servers, hasLength(1));
      expect(servers.single.nameBytes.toList(), [0xd6, 0xd0, 0xb9, 0xfa]);
      expect(servers.single.status, 1);
    });

    test('rejects a server list whose body is shorter than Series', () {
      expect(
        () => DelphiLoginResponseParser.parseServerList(packet(
          id: DelphiMessageIds.passwordAcceptedServerList,
          series: 2,
          body: 'Realm A/1/',
        )),
        throwsFormatException,
      );
    });

    test('parses the character-gateway address, port and certification', () {
      final endpoint = DelphiLoginResponseParser.parseCharacterGateway(packet(
        id: DelphiMessageIds.selectServerAccepted,
        body: '127.0.0.1/7100/98765',
      ));

      expect(endpoint.host, '127.0.0.1');
      expect(endpoint.port, 7100);
      expect(endpoint.certification, 98765);
    });

    test('parses two character slots and selected marker', () {
      final slots = DelphiLoginResponseParser.parseCharacters(packet(
        id: DelphiMessageIds.characterList,
        body: '*Hero/0/2/10/0/Other/1/3/5/1/',
      ));

      expect(slots, hasLength(2));
      expect(String.fromCharCodes(slots[0].nameBytes), 'Hero');
      expect(slots[0].selected, isTrue);
      expect(slots[0].job, 0);
      expect(slots[0].hair, 2);
      expect(slots[0].level, 10);
      expect(slots[0].sex, 0);
      expect(String.fromCharCodes(slots[1].nameBytes), 'Other');
      expect(slots[1].selected, isFalse);
      expect(slots[1].level, 5);
    });

    test('parses the run-gateway address and port', () {
      final endpoint = DelphiLoginResponseParser.parseRunGateway(packet(
        id: DelphiMessageIds.startPlay,
        body: '127.0.0.1/7200',
      ));

      expect(endpoint.host, '127.0.0.1');
      expect(endpoint.port, 7200);
      expect(endpoint.certification, isNull);
    });
  });
}
