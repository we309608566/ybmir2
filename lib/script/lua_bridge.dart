import 'dart:async';
import 'dart:isolate';
import 'package:lua_dardo_plus/lua.dart';
import '../manager/game_logger.dart';
import 'lua_api_register.dart';
import 'lua_script_loader.dart';

typedef LuaHostEventCallback = void Function(Map<Object?, Object?> event);

class LuaBridge {
  LuaBridge._();
  static final LuaBridge instance = LuaBridge._();
  static const int defaultProtocolVersion = 1;
  static const Duration defaultScriptTimeout = Duration(milliseconds: 50);
  final LuaScriptLoader loader = LuaScriptLoader();
  final GameLogger _logger = GameLogger.instance;
  final Map<int, Completer<Map<Object?, Object?>>> _pending = <int, Completer<Map<Object?, Object?>>>{};
  ReceivePort? _receivePort;
  Isolate? _isolate;
  SendPort? _commandPort;
  Future<void>? _startingWorker;
  int _nextRequestId = 1;
  int _localPlayerId = 0;
  int loadedProtocolVersion = defaultProtocolVersion;
  Duration scriptTimeout = defaultScriptTimeout;
  LuaHostEventCallback? onHostEvent;
  bool get isRunning => _isolate != null;

  Future<void> initialize({int localPlayerId = 0, LuaHostEventCallback? onHostEvent}) async {
    _localPlayerId = localPlayerId;
    this.onHostEvent = onHostEvent;
    await _ensureWorker();
  }

  void setLocalPlayerId(int id) => _localPlayerId = id;

  Future<bool> runScript(String scriptName) async {
    try {
      final scripts = await loader.loadTree(scriptName);
      for (final script in scripts) {
        final result = await _request(<String, Object?>{
          'command': 'load', 'name': script.name, 'source': script.source,
          'localPlayerId': _localPlayerId,
        });
        if (result['ok'] != true) {
          _logger.error('Lua load failed: ' + script.name + ': ' + (result['error']?.toString() ?? 'unknown'));
          return false;
        }
        loadedProtocolVersion = script.protocolVersion;
      }
      return true;
    } catch (error, stackTrace) {
      _logger.error('runScript failed: $scriptName', error, stackTrace);
      return false;
    }
  }

  Future<bool> callScriptFunc(String scriptName, String functionName, {List<Object?> arguments = const <Object?>[]}) async {
    if (!await runScript(scriptName)) return false;
    final safeArguments = arguments.map(_sanitizeArgument).toList(growable: false);
    final normalizedName = scriptName.replaceAll(r'\', '/').replaceAll('.lua', '');
    final result = await _request(<String, Object?>{
      'command': 'call', 'name': normalizedName, 'function': functionName,
      'arguments': safeArguments, 'localPlayerId': _localPlayerId,
    });
    if (result['ok'] != true) {
      _logger.error('Lua callback failed: ' + normalizedName + '.' + functionName + ': ' + (result['error']?.toString() ?? 'unknown'));
      return false;
    }
    return true;
  }

  Future<bool> reloadScriptFile(String scriptName) async {
    loader.invalidate(scriptName);
    return runScript(scriptName);
  }

  Future<Map<Object?, Object?>> _request(Map<String, Object?> message) async {
    await _ensureWorker();
    final id = _nextRequestId++;
    final completer = Completer<Map<Object?, Object?>>();
    _pending[id] = completer;
    _commandPort!.send(<String, Object?>{...message, 'id': id});
    try {
      return await completer.future.timeout(scriptTimeout);
    } on TimeoutException {
      _pending.remove(id);
      _logger.warn('Lua execution exceeded ' + scriptTimeout.inMilliseconds.toString() + 'ms; worker restarted');
      await _stopWorker();
      return <Object?, Object?>{'ok': false, 'error': 'script timeout'};
    }
  }

  Future<void> _ensureWorker() {
    if (_isolate != null && _commandPort != null) return Future<void>.value();
    return _startingWorker ??= _startWorker().whenComplete(() { _startingWorker = null; });
  }

  Future<void> _startWorker() async {
    final receive = ReceivePort();
    final ready = Completer<SendPort>();
    _receivePort = receive;
    receive.listen((dynamic message) {
      if (message is SendPort) {
        if (!ready.isCompleted) ready.complete(message);
        return;
      }
      if (message is! Map) return;
      if (message['type'] == 'host-event') {
        final event = Map<Object?, Object?>.from(message['event'] as Map);
        LuaApiRegister.dispatchHostEvent(
          event,
          onNotify: (title, body) => onHostEvent?.call(<Object?, Object?>{'type': 'notify', 'title': title, 'message': body}),
          onSound: (sound) => onHostEvent?.call(<Object?, Object?>{'type': 'sound', 'event': sound}),
        );
        if (event['type'] == 'log') onHostEvent?.call(event);
      } else if (message['type'] == 'result') {
        final completer = _pending.remove(message['id'] as int);
        if (completer != null && !completer.isCompleted) {
          completer.complete(Map<Object?, Object?>.from(message));
        }
      }
    });
    _isolate = await Isolate.spawn<SendPort>(_luaWorkerMain, receive.sendPort, errorsAreFatal: false);
    try {
      _commandPort = await ready.future.timeout(const Duration(seconds: 5));
    } catch (_) {
      await _stopWorker();
      rethrow;
    }
  }

  Future<void> _stopWorker() async {
    _isolate?.kill(priority: Isolate.immediate);
    _isolate = null;
    _commandPort = null;
    _receivePort?.close();
    _receivePort = null;
    for (final completer in _pending.values) {
      if (!completer.isCompleted) completer.complete(<Object?, Object?>{'ok': false, 'error': 'Lua worker stopped'});
    }
    _pending.clear();
  }

  Future<void> dispose() async {
    await _stopWorker();
    loader.clear();
  }

  static Object? _sanitizeArgument(Object? value) {
    if (value == null || value is String || value is num || value is bool) return value;
    throw ArgumentError('Lua callback arguments must be scalar values');
  }
}

void _luaWorkerMain(SendPort mainPort) {
  final commands = ReceivePort();
  final state = LuaState.newState();
  state.openLibs();
  final loadedSources = <String, String>{};
  mainPort.send(commands.sendPort);
  commands.listen((dynamic message) {
    if (message is! Map) return;
    final id = message['id'] as int? ?? 0;
    try {
      LuaApiRegister.register(state, eventPort: mainPort, localPlayerId: message['localPlayerId'] as int? ?? 0);
      if (message['command'] == 'load') {
        final name = message['name'] as String? ?? '';
        final source = message['source'] as String;
        if (loadedSources[name] != source) {
          final loadStatus = state.loadString(source);
          if (loadStatus != ThreadStatus.luaOk) {
            final errorText = state.toStr(-1) ?? 'Lua syntax error';
            state.setTop(0);
            throw FormatException(errorText);
          }
          final runStatus = state.pCall(0, 0, 0);
          if (runStatus != ThreadStatus.luaOk) {
            final errorText = state.toStr(-1) ?? 'Lua runtime error';
            state.setTop(0);
            throw StateError(errorText);
          }
          loadedSources[name] = source;
        }
        mainPort.send(<String, Object?>{'type': 'result', 'id': id, 'ok': true});
      } else if (message['command'] == 'call') {
        final functionName = message['function'] as String;
        state.getGlobal(functionName);
        if (!state.isFunction(-1)) {
          state.pop(1);
          throw StateError('Lua function not found: $functionName');
        }
        final arguments = (message['arguments'] as List?) ?? const <Object?>[];
        for (final argument in arguments) {
          if (argument is String) {
            state.pushString(argument);
          } else if (argument is int) {
            state.pushInteger(argument);
          } else if (argument is num) {
            state.pushNumber(argument.toDouble());
          } else if (argument is bool) {
            state.pushBoolean(argument);
          } else {
            state.pushNil();
          }
        }
        final callStatus = state.pCall(arguments.length, 0, 0);
        if (callStatus != ThreadStatus.luaOk) {
          final errorText = state.toStr(-1) ?? 'Lua callback runtime error';
          state.setTop(0);
          throw StateError(errorText);
        }
        mainPort.send(<String, Object?>{'type': 'result', 'id': id, 'ok': true});
      } else {
        throw StateError('Unknown Lua worker command: ' + (message['command']?.toString() ?? 'null'));
      }
    } catch (error, stackTrace) {
      mainPort.send(<String, Object?>{'type': 'result', 'id': id, 'ok': false, 'error': error.toString(), 'stack': stackTrace.toString()});
    }
  });
}
