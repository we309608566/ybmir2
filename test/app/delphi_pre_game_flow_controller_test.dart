import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/app/client_flow_coordinator.dart';
import 'package:ybmir2/app/delphi_pre_game_flow_controller.dart';
import 'package:ybmir2/core/network/delphi_legacy_protocol.dart';\nimport 'package:ybmir2/core/network/delphi_login_responses.dart';

void main() {
  test('controller sends login over TCP and routes server-list response',
      () async {
    final server = await ServerSocket.bind(InternetAddress.loopbackIPv4, 0);
    final requestBytes = Completer<List<int>>();
    final serverSocketReady = Completer<Socket>();
    final serverSubscription = server.listen((socket) {
      serverSocketReady.complete(socket);
      socket.listen((bytes) {
        if (!requestBytes.isCompleted) requestBytes.complete(bytes);
      });
    });

    final coordinator = ClientFlowCoordinator();
    final serverList = Completer<List<DelphiServerListEntry>>();
    final controller = DelphiPreGameFlowController(
      coordinator: coordinator,
      clientVersion: 20100926,
      runLoginCode: 7,
      onServerList: (servers) => serverList.complete(servers),
    );

    try {
      await controller.connectLoginGateway('127.0.0.1', server.port);
      expect(coordinator.snapshot.stage, ClientFlowStage.login);

      controller.login('user', 'pass');
      final request = latin1.decode(
        await requestBytes.future.timeout(const Duration(seconds: 3)),
      );
      expect(request.startsWith('#1'), isTrue);
      expect(request.endsWith('!'), isTrue);

      final serverSocket = await serverSocketReady.future;
      final response = DelphiLegacyProtocolCodec.encodePayload(
        const DelphiDefaultMessage(
          recog: 0,
          ident: DelphiMessageIds.passwordAcceptedServerList,
          series: 1,
        ),
        body: DelphiLegacyProtocolCodec.asciiBody('Realm/1/'),
      );
      serverSocket.add(ascii.encode(
        DelphiLegacyProtocolCodec.wrapPacket(1, response),
      ));

      final entries = await serverList.future.timeout(
        const Duration(seconds: 3),
      );
      expect(entries, hasLength(1));
      expect(String.fromCharCodes(entries.single.nameBytes), 'Realm');
      expect(entries.single.status, 1);
      expect(coordinator.snapshot.stage, ClientFlowStage.serverList);
    } finally {
      await controller.close();
      await serverSubscription.cancel();
      await server.close();
    }
  });
}
