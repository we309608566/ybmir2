import 'dart:async';
import '../../../common/game_const.dart';
import '../../../common/models.dart';
import '../../bus/game_message.dart';
import '../../bus/message_bus.dart';
import '../data_source/server_data_source.dart';
import '../entity/game_entity.dart';

class AuthorityTickLoop {
  AuthorityTickLoop({required this.requestBus, required this.syncBus, required this.source, this.tickRate = GameConst.sampleTickRate}) {
    requestBus.subscribe(MsgId.reqLogin, _onLogin);
    requestBus.subscribe(MsgId.reqSelectRole, _onSelectRole);
    requestBus.subscribe(MsgId.reqMove, _onMove);
    requestBus.subscribe(MsgId.reqAttack, _onAttack);
  }

  final MessageBus requestBus;
  final MessageBus syncBus;
  final IServerDataSource source;
  final int tickRate;
  final Map<int, GameEntity> entities = {};
  Timer? _timer;
  int _accountId = 0;
  int _nextEntityId = 1;
  DateTime? _lastTick;

  void start() {
    if (_timer != null) return;
    _lastTick = DateTime.now();
    _timer = Timer.periodic(Duration(milliseconds: (1000 / tickRate).round()), (_) => tick());
  }

  void tick() {
    final now = DateTime.now();
    final previous = _lastTick ?? now;
    final dtSeconds = now.difference(previous).inMicroseconds / 1000000.0;
    _lastTick = now;
    requestBus.flush();
    // Stage 1 intentionally performs no movement/collision/combat simulation.
    // dtSeconds is explicit for later verified simulation work.
    assert(dtSeconds >= 0);
  }

  Future<void> _onLogin(GameMessage message) async {
    final result = await source.checkAccount(
      message.payload['account'] as String? ?? '',
      message.payload['password'] as String? ?? '',
    );
    _accountId = result.ok ? result.accountId : 0;
    syncBus.enqueue(GameMessage(id: MsgId.syncLoginResult, payload: {
      'success': result.ok, 'message': result.message, 'accountId': _accountId,
    }));
    if (result.ok) {
      final roles = await source.getRoleList(_accountId);
      syncBus.enqueue(GameMessage(id: MsgId.syncRoleList, payload: {
        'roles': roles.map((role) => role.toJson()).toList(growable: false),
      }));
    }
  }

  Future<void> _onSelectRole(GameMessage message) async {
    if (_accountId == 0) return;
    final roleIndex = message.payload['roleIndex'] as int? ?? 0;
    final roles = await source.getRoleList(_accountId);
    if (roleIndex < 0 || roleIndex >= roles.length) {
      syncBus.enqueue(const GameMessage(id: MsgId.syncChatTip, payload: {'text': '角色索引无效'}));
      return;
    }
    final role = roles[roleIndex];
    final entityId = _nextEntityId++;
    entities[entityId] = GameEntity(
      id: entityId, type: 'player', position: const Vector2(0, 0), hp: role.hp, mp: role.mp,
    );
    syncBus.enqueue(GameMessage(id: MsgId.syncSceneReady, payload: {
      'entityId': entityId, 'role': role.toJson(),
    }));
  }

  void _onMove(GameMessage message) {
    syncBus.enqueue(GameMessage(id: MsgId.syncChatTip, payload: {
      'text': 'MOVE 请求已由 Authority 接收（阶段1仅回执）',
      'requestSequence': message.sequence,
    }));
  }

  void _onAttack(GameMessage message) {
    syncBus.enqueue(GameMessage(id: MsgId.syncEntityAction, payload: {
      'accepted': true, 'action': 'attack', 'requestSequence': message.sequence,
    }));
  }

  void dispose() {
    _timer?.cancel();
    _timer = null;
  }
}
