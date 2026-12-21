import '../../common/game_const.dart';

class GameMessage {
  const GameMessage({
    required this.id,
    required this.payload,
    this.senderPlayerId = 0,
    this.sequence = 0,
  });

  final MsgId id;
  final Map<String, Object?> payload;
  final int senderPlayerId;
  final int sequence;

  Map<String, Object?> toJson() => {
    'id': id.value,
    'senderPlayerId': senderPlayerId,
    'sequence': sequence,
    'payload': payload,
  };

  static GameMessage? fromJson(Map<String, Object?> json) {
    final rawId = json['id'];
    if (rawId is! int) return null;
    final id = MsgId.fromValue(rawId);
    final rawPayload = json['payload'];
    if (id == null || rawPayload is! Map) return null;
    return GameMessage(
      id: id,
      senderPlayerId: json['senderPlayerId'] is int ? json['senderPlayerId']! as int : 0,
      sequence: json['sequence'] is int ? json['sequence']! as int : 0,
      payload: rawPayload.map((key, value) => MapEntry(key.toString(), value)),
    );
  }
}
