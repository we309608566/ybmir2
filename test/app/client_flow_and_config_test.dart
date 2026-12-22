import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/app/client_flow_coordinator.dart';
import 'package:ybmir2/core/config/ini_config.dart';

void main() {
  group('IniDocument', () {
    test('parses sections, comments, quoted values and case-insensitive keys', () {
      final ini = IniDocument.parse('''
; client settings
[Data]
DataPath = "data/"
[Video]
EnableIntro = 1
IntroFps = 18
''');

      expect(ini.get('data', 'datapath'), 'data/');
      expect(ini.getBool('VIDEO', 'enableintro', fallback: false), isTrue);
      expect(ini.getInt('Video', 'IntroFps', fallback: 15), 18);
    });

    test('reports missing settings and uses documented defaults', () {
      final config = AppConfig.fromIni(IniDocument.parse(''));
      expect(config.dataPath, 'data/');
      expect(config.enableIntro, isTrue);
      expect(config.introFps, 15);
      expect(config.clientVersion, '2.0.1.1');
      expect(config.warnings, isNotEmpty);
    });

    test('configures the Windows ANSI code page with GBK default', () {
      final defaultConfig = AppConfig.fromIni(IniDocument.parse(''));
      final configured = AppConfig.fromIni(IniDocument.parse('''
[Encoding]
WindowsAnsiCodePage = GB18030
'''));

      expect(defaultConfig.windowsAnsiCodePage, 'GBK');
      expect(configured.windowsAnsiCodePage, 'GB18030');
    });

    test('loads the Delphi initial LoginGate endpoint from Setup', () {
      final config = AppConfig.fromIni(IniDocument.parse('''
[Setup]
ServerAddr = 192.0.2.10
ServerPort = 7000
'''));

      expect(config.loginServerAddress, '192.0.2.10');
      expect(config.loginServerPort, 7000);
      expect(config.clientVersionNumber, 120040918);
      expect(config.runLoginCode, 9);
    });

    test('loads valid servers and skips invalid endpoints', () {
      final ini = IniDocument.parse('''
[Server1]
Name = "Recommended"
IP = 127.0.0.1
Port = 7000
Version = 2.0.1.1
Recommended = 1
[Server2]
Name = Broken
IP = "bad host"
Port = 7001
''');
      final servers = ServerListConfig.fromIni(ini);

      expect(servers.servers, hasLength(1));
      expect(servers.servers.single.name, 'Recommended');
      expect(servers.servers.single.port, 7000);
      expect(servers.servers.single.recommended, isTrue);
      expect(servers.warnings, hasLength(1));
    });

    test('rejects malformed key/value lines with line number', () {
      expect(
        () => IniDocument.parse('[Data]\nmissing-separator'),
        throwsA(isA<FormatException>().having(
          (error) => error.message,
          'message',
          contains('line 2'),
        )),
      );
    });
  });

  group('ClientFlowCoordinator', () {
    test('tracks the complete pre-game flow and selected server/character', () {
      final flow = ClientFlowCoordinator();
      final stages = <ClientFlowStage>[];
      flow.addListener((snapshot) => stages.add(snapshot.stage));

      flow.showIntro();
      flow.showLogin();
      flow.openRegistration();
      flow.openPasswordChange();
      flow.showLogin();
      flow.loginAccepted();
      flow.gatewayConnecting('Test Realm');
      flow.characterListReceived();
      flow.characterSelected(42);
      flow.enteringGame();
      flow.gameEntered();

      expect(stages, [
        ClientFlowStage.intro,
        ClientFlowStage.login,
        ClientFlowStage.registerAccount,
        ClientFlowStage.changePassword,
        ClientFlowStage.login,
        ClientFlowStage.serverList,
        ClientFlowStage.connectingGateway,
        ClientFlowStage.characterSelection,
        ClientFlowStage.characterSelection,
        ClientFlowStage.enteringGame,
        ClientFlowStage.game,
      ]);
      expect(flow.snapshot.selectedServer, 'Test Realm');
      expect(flow.snapshot.selectedCharacterId, 42);
    });

    test('supports the Delphi account-update detour before server selection', () {
      final flow = ClientFlowCoordinator();
      flow.showLogin();
      flow.openAccountUpdate();
      expect(flow.snapshot.stage, ClientFlowStage.updateAccount);

      flow.accountUpdateAccepted();
      expect(flow.snapshot.stage, ClientFlowStage.serverList);
    });

    test('keeps announcement and error data separate from stage changes', () {
      final flow = ClientFlowCoordinator();
      flow.showLogin();
      flow.showAnnouncement('Maintenance notice');
      flow.fail('Authentication rejected');

      expect(flow.snapshot.stage, ClientFlowStage.login);
      expect(flow.snapshot.announcement, 'Maintenance notice');
      expect(flow.snapshot.lastError, 'Authentication rejected');

      flow.loginAccepted();
      expect(flow.snapshot.lastError, isNull);
      expect(flow.snapshot.announcement, 'Maintenance notice');
    });
  });
}
