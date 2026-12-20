import 'dart:async';
import 'dart:io';
import 'dart:typed_data';
import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/manager/permission_manager.dart';
import 'package:ybmir2/script/lua_api_register.dart';
import 'package:ybmir2/script/lua_bridge.dart';
import 'package:ybmir2/script/lua_script_loader.dart';
import 'package:ybmir2/script/script_event_dispatcher.dart';
import 'package:ybmir2/network/game_packet.dart';
import 'package:ybmir2/network/packet_priority.dart';

void main() {
  late Directory root;
  final permission = PermissionManager.instance;
  String clientPath() => root.path + '/scripts/client';

  setUp(() async {
    root = await Directory.systemTemp.createTemp('ybmir2_lua_test_');
    permission.gameRootPath = root.path;
    permission.hasAllFileAccessPermission = true;
    await Directory(clientPath()).create(recursive: true);
  });

  tearDown(() async {
    await LuaBridge.instance.dispose();
    permission.gameRootPath = null;
    permission.hasAllFileAccessPermission = false;
    if (await root.exists()) await root.delete(recursive: true);
  });

  test('loader resolves declared dependencies and invalidates dependents', () async {
    await File(clientPath() + '/common.lua').writeAsString('-- @protocol-version 7\nreturn true');
    await File(clientPath() + '/panel.lua').writeAsString(
      '-- @depends common\n-- @protocol-version 7\nfunction onOpen() end',
    );
    final loader = LuaScriptLoader(permissionManager: permission);
    final first = await loader.loadTree('panel');
    expect(first.map((item) => item.name).toList(), <String>['common', 'panel']);
    expect(first.last.protocolVersion, 7);
    expect(loader.scriptDep['panel'], <String>['common']);
    await File(clientPath() + '/common.lua').writeAsString('''-- @protocol-version 7
return false''');
    loader.invalidate('common');
    final second = await loader.loadTree('panel');
    expect(second.first.source, contains('return false'));
  });

  test('Lua VM runs in isolate and emits only allow-listed presentation events', () async {
    await File(clientPath() + '/notice.lua').writeAsString('''
assert(io == nil and os == nil and package == nil and debug == nil)
assert(getLocalPlayerId() == 42)
-- @protocol-version 7\nfunction onNotice(title, body)
  sendClientNotify(title, body)
  playSoundEvent("ui.notice")
  logInfo("notice callback")
end
''');
    final events = <Map<Object?, Object?>>[];
    final bridge = LuaBridge.instance..scriptTimeout = const Duration(seconds: 2);
    await bridge.initialize(localPlayerId: 42, onHostEvent: events.add);
    expect(await bridge.callScriptFunc('notice', 'onNotice', arguments: <Object?>['Test', 'Hello']), isTrue);
    expect(events.any((event) => event['type'] == 'notify' && event['message'] == 'Hello'), isTrue);
    expect(events.any((event) => event['type'] == 'sound' && event['event'] == 'ui.notice'), isTrue);
    expect(LuaApiRegister.allowedFunctions, contains('getLocalPlayerId'));
    expect(LuaApiRegister.allowedFunctions, isNot(contains('sendPacket')));
  });

  test('syntax errors do not kill the host process', () async {
    await File(clientPath() + '/broken.lua').writeAsString('-- @protocol-version 7\nfunction (');
    final bridge = LuaBridge.instance..scriptTimeout = const Duration(seconds: 2);
    await bridge.initialize();
    expect(await bridge.runScript('broken'), isFalse);
    expect(bridge.isRunning, isTrue);
  });

  test('runaway Lua chunk is terminated by isolate watchdog', () async {
    await File(clientPath() + '/hang.lua').writeAsString(
      '-- @protocol-version 7\\nwhile true do end',
    );
    final bridge = LuaBridge.instance
      ..scriptTimeout = const Duration(milliseconds: 100);
    await bridge.initialize();
    expect(await bridge.runScript('hang'), isFalse);
    expect(bridge.isRunning, isFalse);
  });

  test('server protocol mismatch is rejected before callback dispatch', () async {
    await File(clientPath() + '/notice.lua').writeAsString('''
-- @protocol-version 3
function onNotice()
  sendClientNotify("should-not-run", "mismatch")
end
''');
    final events = <Map<Object?, Object?>>[];
    final bridge = LuaBridge.instance
      ..scriptTimeout = const Duration(seconds: 2);
    await bridge.initialize(onHostEvent: events.add);
    final dispatcher = ScriptEventDispatcher(
      bridge: bridge,
      callbackTimeout: const Duration(seconds: 2),
    );
    dispatcher.packetDecoder = (GamePacket packet) => const ScriptEvent(
      scriptName: 'notice',
      functionName: 'onNotice',
      serverProtocolVersion: 2,
    );
    dispatcher.enqueueFromServer(GamePacket(
      packetId: 999,
      payload: Uint8List(0),
      receiveTime: DateTime.utc(2026),
      priority: PacketPriority.normal,
    ));
    dispatcher.tick();
    await Future<void>.delayed(const Duration(milliseconds: 100));
    expect(dispatcher.pendingCount, 0);
    expect(events.where((event) => event['message'] == 'mismatch'), isEmpty);
    expect(bridge.loadedProtocolVersion, 3);
  });
}
