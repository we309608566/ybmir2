import 'dart:isolate';
import 'package:lua_dardo_plus/lua.dart';
import '../manager/game_logger.dart';

class LuaApiRegister {
  static const List<String> allowedFunctions = <String>[
    'logInfo', 'logWarn', 'logError', 'sendClientNotify',
    'playSoundEvent', 'getLocalPlayerId',
  ];

  static void register(LuaState state, {required SendPort eventPort, required int localPlayerId}) {
    void registerLog(String name, String level) {
      state.pushDartFunction((LuaState lua) {
        eventPort.send(<String, Object?>{
          'type': 'host-event',
          'event': <String, Object?>{'type': 'log', 'level': level, 'message': lua.toStr(1) ?? ''},
        });
        return 0;
      });
      state.setGlobal(name);
    }
    registerLog('logInfo', 'info');
    registerLog('logWarn', 'warn');
    registerLog('logError', 'error');

    state.pushDartFunction((LuaState lua) {
      eventPort.send(<String, Object?>{
        'type': 'host-event',
        'event': <String, Object?>{
          'type': 'notify', 'title': lua.toStr(1) ?? '', 'message': lua.toStr(2) ?? '',
        },
      });
      return 0;
    });
    state.setGlobal('sendClientNotify');

    state.pushDartFunction((LuaState lua) {
      eventPort.send(<String, Object?>{
        'type': 'host-event',
        'event': <String, Object?>{'type': 'sound', 'event': lua.toStr(1) ?? ''},
      });
      return 0;
    });
    state.setGlobal('playSoundEvent');

    state.pushDartFunction((LuaState lua) {
      lua.pushInteger(localPlayerId);
      return 1;
    });
    state.setGlobal('getLocalPlayerId');

    // Remove filesystem/process/module/debug/dynamic-code access.
    for (final name in <String>[
      'io', 'os', 'package', 'debug', 'dofile', 'loadfile',
      'require', 'load', 'collectgarbage', 'print', 'warn',
    ]) {
      state.pushNil();
      state.setGlobal(name);
    }
  }

  static void dispatchHostEvent(
    Map<Object?, Object?> event, {
    GameLogger? logger,
    void Function(String title, String message)? onNotify,
    void Function(String event)? onSound,
  }) {
    final log = logger ?? GameLogger.instance;
    switch (event['type']) {
      case 'log':
        final message = event['message'] as String? ?? '';
        switch (event['level']) {
          case 'warn': log.warn(message); break;
          case 'error': log.error(message); break;
          default: log.info(message);
        }
        break;
      case 'notify':
        onNotify?.call(event['title'] as String? ?? '', event['message'] as String? ?? '');
        break;
      case 'sound':
        onSound?.call(event['event'] as String? ?? '');
        break;
    }
  }
}
