/// Android shared-storage mapping for the manual's device-level /mir2 directory.
class GameConst {
  static const String rootPath = '/storage/emulated/0/mir2';
  static const String dataPath = '$rootPath/data';
  static const String mapPath = '$rootPath/map';
  static const String wavPath = '$rootPath/wav';
  static const String serverPath = '$rootPath/server';

  // TODO_SOURCE_VERIFY: do not treat sample tick/tile values as Delphi facts.
  static const int sampleTickRate = 50;
  static const int sampleTileSize = 32;
}

enum MsgId {
  reqLogin(1), reqSelectRole(2), reqMove(3), reqAttack(4),
  reqPickup(5), reqTalkNpc(6), reqUseItem(7),
  syncLoginResult(100), syncRoleList(101), syncEntitySpawn(102),
  syncEntityMove(103), syncEntityAction(104), syncEntityHpMp(105),
  syncEntityRemove(106), syncPlaySound(107), syncChatTip(108),
  syncSceneReady(109);

  const MsgId(this.value);
  final int value;

  static MsgId? fromValue(int value) {
    for (final id in MsgId.values) {
      if (id.value == value) return id;
    }
    return null;
  }
}
