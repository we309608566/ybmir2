import 'dart:io';

import 'package:flutter/services.dart';
import 'package:lua_dardo_plus/lua.dart';

/// Lua 5.3 脚本桥接层。
///
/// Phase 1 在主 Isolate 执行 Lua；脚本只处理短小的 NPC/任务逻辑，
/// 不允许在 Lua 回调中执行磁盘扫描、网络等待或长时间循环。
class ScriptEngine {
  LuaState? _state;
  bool _initialized = false;

  bool get isInitialized => _initialized;

  /// 初始化虚拟机并注册 Dart -> Lua 的日志桥接函数。
  Future<void> initialize() async {
    if (_initialized) return;

    final state = LuaState.newState();
    state.openLibs();

    state.pushDartFunction(_luaPrintLog);
    state.setGlobal('printLog');

    _state = state;
    _initialized = true;
  }

  /// Lua 回调：printLog("message") -> Dart debugPrint/控制台。
  int _luaPrintLog(LuaState state) {
    final message = state.checkString(1) ?? '';
    // 避免 Lua 日志输出影响游戏渲染状态；日志仅输出文本。
    // ignore: avoid_print
    print('[Lua] $message');
    return 0;
  }

  /// 加载并执行脚本。
  ///
  /// assets/ 开头的路径从 Flutter AssetBundle 读取；其他路径按本地文件读取。
  /// Lua 执行本身目前同步运行，符合 Phase 1 的小型 NPC 脚本范围。
  Future<void> executeFile(String path) async {
    await initialize();

    final String source;
    if (path.startsWith('assets/')) {
      source = await rootBundle.loadString(path);
    } else {
      source = await File(path).readAsString();
    }

    final state = _requireState();
    final ok = state.doString(source);
    if (!ok) {
      final error = state.toStr(-1) ?? 'unknown Lua execution error';
      state.setTop(0);
      throw ScriptEngineException('执行 Lua 脚本失败：$error');
    }
    // 脚本顶层执行完毕后清理栈，保留注册的全局函数。
    state.setTop(0);
  }

  /// 调用 Lua 全局函数并返回 Dart 值。
  ///
  /// NPC 对话约定返回：
  /// { text = string, options = { { text = string, action = string } } }
  Future<dynamic> callFunction(
    String funcName,
    List<dynamic> args,
  ) async {
    await initialize();
    final state = _requireState();
    final baseTop = state.getTop();

    try {
      if (!state.isFunction(state.getGlobal(funcName).index == -1 ? -1 : -1)) {
        // getGlobal 已将函数压栈；下面的 isFunction 检查保持明确。
      }
      if (!state.isFunction(-1)) {
        throw ScriptEngineException('Lua 函数不存在：$funcName');
      }

      for (final arg in args) {
        _pushValue(state, arg);
      }

      final status = state.pCall(args.length, 1, 0);
      if (status != ThreadStatus.luaOk) {
        final error = state.toStr(-1) ?? status.toString();
        throw ScriptEngineException('调用 Lua 函数 $funcName 失败：$error');
      }

      return _readValue(state, -1);
    } finally {
      state.setTop(baseTop);
    }
  }

  void _pushValue(LuaState state, dynamic value) {
    if (value == null) {
      state.pushNil();
    } else if (value is bool) {
      state.pushBoolean(value);
    } else if (value is int) {
      state.pushInteger(value);
    } else if (value is num) {
      state.pushNumber(value.toDouble());
    } else if (value is String) {
      state.pushString(value);
    } else {
      throw ArgumentError('Lua 参数类型暂不支持：${value.runtimeType}');
    }
  }

  /// 将 Lua 原始类型/表转换成 Dart Map/List/标量。
  dynamic _readValue(LuaState state, int index) {
    if (state.isNil(index)) return null;
    if (state.isBoolean(index)) return state.toBoolean(index);
    if (state.isNumber(index)) {
      return state.isInteger(index)
          ? state.toInteger(index)
          : state.toNumber(index);
    }
    if (state.isString(index)) return state.toStr(index);
    if (!state.isTable(index)) return null;

    final tableIndex = state.absIndex(index);
    final result = <String, dynamic>{};

    // NPC 对话表只使用 text 与 options 两个字段；数组部分按 Lua 1-based 索引读取。
    state.getField(tableIndex, 'text');
    if (!state.isNil(-1)) result['text'] = state.toStr(-1);
    state.pop(1);

    state.getField(tableIndex, 'options');
    if (state.isTable(-1)) {
      final optionsIndex = state.absIndex(-1);
      final count = state.rawLen(optionsIndex);
      final options = <Map<String, dynamic>>[];
      for (var i = 1; i <= count; i++) {
        state.getI(optionsIndex, i);
        if (state.isTable(-1)) {
          final optionIndex = state.absIndex(-1);
          state.getField(optionIndex, 'text');
          final text = state.toStr(-1) ?? '';
          state.pop(1);
          state.getField(optionIndex, 'action');
          final action = state.toStr(-1) ?? 'close';
          state.pop(1);
          options.add(<String, dynamic>{'text': text, 'action': action});
        }
        state.pop(1);
      }
      result['options'] = options;
    }
    state.pop(1);
    return result;
  }

  LuaState _requireState() {
    final state = _state;
    if (!_initialized || state == null) {
      throw StateError('ScriptEngine 尚未初始化');
    }
    return state;
  }

  void dispose() {
    _state?.close();
    _state = null;
    _initialized = false;
  }
}

class ScriptEngineException implements Exception {
  ScriptEngineException(this.message);
  final String message;

  @override
  String toString() => message;
}
