import 'game_message.dart';
import '../../common/game_const.dart';

typedef MessageHandler = void Function(GameMessage message);
typedef MessageLog = void Function(String line);

class MessageBus {
  MessageBus({this.onLog});

  final MessageLog? onLog;
  final Map<MsgId, List<MessageHandler>> _handlers = {};
  final List<GameMessage> _queue = [];
  int _sequence = 0;
  bool _flushing = false;

  void subscribe(MsgId id, MessageHandler handler) {
    (_handlers[id] ??= <MessageHandler>[]).add(handler);
  }

  void unsubscribe(MsgId id, MessageHandler handler) {
    _handlers[id]?.remove(handler);
  }

  void enqueue(GameMessage message) {
    final sequenced = GameMessage(
      id: message.id,
      payload: message.payload,
      senderPlayerId: message.senderPlayerId,
      sequence: message.sequence == 0 ? ++_sequence : message.sequence,
    );
    _queue.add(sequenced);
    onLog?.call('enqueue #${sequenced.sequence} ${sequenced.id.name}');
  }

  /// Processes only the queue snapshot. Messages enqueued by handlers are
  /// deliberately deferred to the next flush, preventing recursive dispatch.
  int flush({int maxMessages = 4096}) {
    if (_flushing || _queue.isEmpty) return 0;
    _flushing = true;
    final batch = _queue.take(maxMessages).toList(growable: false);
    _queue.removeRange(0, batch.length);
    var delivered = 0;
    try {
      for (final message in batch) {
        final handlers = List<MessageHandler>.of(_handlers[message.id] ?? const []);
        onLog?.call('dispatch #${message.sequence} ${message.id.name}');
        for (final handler in handlers) {
          handler(message);
          delivered++;
        }
      }
    } finally {
      _flushing = false;
    }
    return delivered;
  }

  int get pendingCount => _queue.length;
  void clear() => _queue.clear();
}
