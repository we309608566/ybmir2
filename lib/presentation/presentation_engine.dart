import '../common/game_const.dart';
import '../core/bus/game_message.dart';
import '../core/bus/message_bus.dart';

class PresentationEngine {
  PresentationEngine({required this.syncBus, required this.onState}) {
    for (final id in [
      MsgId.syncLoginResult, MsgId.syncRoleList, MsgId.syncEntitySpawn,
      MsgId.syncEntityMove, MsgId.syncEntityAction, MsgId.syncEntityHpMp,
      MsgId.syncEntityRemove, MsgId.syncPlaySound, MsgId.syncChatTip,
      MsgId.syncSceneReady,
    ]) {
      syncBus.subscribe(id, _handleSync);
    }
  }

  final MessageBus syncBus;
  final void Function(GameMessage message) onState;

  void _handleSync(GameMessage message) => onState(message);

  void dispose() {
    for (final id in [
      MsgId.syncLoginResult, MsgId.syncRoleList, MsgId.syncEntitySpawn,
      MsgId.syncEntityMove, MsgId.syncEntityAction, MsgId.syncEntityHpMp,
      MsgId.syncEntityRemove, MsgId.syncPlaySound, MsgId.syncChatTip,
      MsgId.syncSceneReady,
    ]) {
      syncBus.unsubscribe(id, _handleSync);
    }
  }
}
