import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/network/game_packet.dart';
import 'package:ybmir2/network/mir2_login_flow.dart';
import 'package:ybmir2/network/packet_priority.dart';

GamePacket serverPacket(int id, String body) => GamePacket(
      packetId: id,
      payload: Uint8List.fromList(body.codeUnits),
      receiveTime: DateTime.utc(2026),
      priority: PacketPriority.high,
    );

void main() {
  group('MIR2 original login flow', () {
    test('login sends Delphi CM_IDPASSWORD with account/password body', () {
      final sent = <String>[];
      final flow = Mir2LoginFlow(
        connect: (_, __) {},
        sendEncodedPayload: sent.add,
        clientVersion: 120040918,
        runLoginCode: 1,
      );

      flow.login('tester', 'secret');

      expect(flow.stage, Mir2LoginStage.awaitingLoginResult);
      final decoded = Mir2LegacyCodec.decodeMessage(
        sent.single,
        DateTime.utc(2026),
      );
      expect(decoded.packetId, 2001);
      expect(Mir2LegacyCodec.decodeString(decoded.payload), 'tester/secret');
    });

    test('server list → select server → re-authenticate → characters', () {
      final sent = <String>[];
      final connects = <String>[];
      List<Mir2ServerEntry>? servers;
      String? characters;
      final flow = Mir2LoginFlow(
        connect: (host, port) => connects.add('$host:$port'),
        sendEncodedPayload: sent.add,
        clientVersion: 120040918,
        runLoginCode: 1,
        onServers: (value) => servers = value,
        onCharacters: (value) => characters = value,
      );

      flow.login('tester', 'secret');
      flow.onPacket(serverPacket(529, 'Server1/1/Server2/3'));
      expect(servers!.map((e) => e.name), ['Server1', 'Server2']);
      flow.selectServer('Server1');

      final select = Mir2LegacyCodec.decodeMessage(sent.last, DateTime.utc(2026));
      expect(select.packetId, 104);
      expect(Mir2LegacyCodec.decodeString(select.payload), 'Server1');

      flow.onPacket(serverPacket(530, '127.0.0.1/7100/98765'));
      expect(connects, ['127.0.0.1:7100']);
      flow.onSelectGateConnected();
      expect(flow.stage, Mir2LoginStage.awaitingCharacterList);

      final version = Mir2LegacyCodec.decodeMessage(sent[sent.length - 2], DateTime.utc(2026));
      expect(version.packetId, 2000);
      expect(version.recog, 120040918);
      final auth = Mir2LegacyCodec.decodeMessage(sent.last, DateTime.utc(2026));
      expect(auth.packetId, 2001);

      flow.onPacket(serverPacket(520, '*hero/0/1/10/0'));
      expect(flow.stage, Mir2LoginStage.choosingCharacter);
      expect(characters, '*hero/0/1/10/0');
    });

    test('select character sends CM_SELCHR; start play sends raw run-login', () {
      final sent = <String>[];
      final flow = Mir2LoginFlow(
        connect: (_, __) {},
        sendEncodedPayload: sent.add,
        clientVersion: 120040918,
        runLoginCode: 7,
      );
      flow.login('tester', 'secret');
      flow.onPacket(serverPacket(529, '一区/1'));
      flow.selectServer('Server1');
      flow.onPacket(serverPacket(530, '127.0.0.1/7100/98765'));
      flow.onSelectGateConnected();
      flow.onPacket(serverPacket(520, '*hero/0/1/10/0'));
      flow.selectCharacter('hero');

      final select = Mir2LegacyCodec.decodeMessage(sent.last, DateTime.utc(2026));
      expect(select.packetId, 103);
      expect(Mir2LegacyCodec.decodeString(select.payload), 'tester/hero');

      flow.onPacket(serverPacket(525, '127.0.0.1/7200'));
      expect(flow.stage, Mir2LoginStage.enteringGame);
      expect(Mir2LegacyCodec.decodeString(
        Mir2LegacyCodec.decode6Bit(sent.last),
      ), '**tester/hero/98765/120040918/7');
    });

    test('rejects malformed endpoint instead of guessing', () {
      expect(
        () => Mir2Endpoint.parse('host/not-a-port/12', withCertification: true),
        throwsFormatException,
      );
    });
  });
}
