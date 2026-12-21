import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/common/game_const.dart';
import 'package:ybmir2/core/bus/game_message.dart';
import 'package:ybmir2/core/bus/message_bus.dart';
import 'package:ybmir2/core/authority/data_source/server_data_source.dart';

void main() {
  test('protocol ids remain stable and serializable', () {
    expect(MsgId.reqLogin.value, 1);
    expect(MsgId.syncSceneReady.value, 109);
    final message = GameMessage(id: MsgId.reqAttack, payload: {'targetId': 9}, sequence: 7);
    final decoded = GameMessage.fromJson(message.toJson());
    expect(decoded?.id, MsgId.reqAttack);
    expect(decoded?.payload['targetId'], 9);
    expect(decoded?.sequence, 7);
  });

  test('message handlers are dispatched by message id', () {
    final bus = MessageBus();
    var received = 0;
    bus.subscribe(MsgId.reqMove, (_) => received++);
    bus.enqueue(const GameMessage(id: MsgId.reqMove, payload: {'x': 1}));
    expect(bus.flush(), 1);
    expect(received, 1);
    expect(bus.pendingCount, 0);
  });

  test('handler-enqueued messages wait for next flush', () {
    final bus = MessageBus();
    var secondReceived = 0;
    bus.subscribe(MsgId.reqLogin, (_) {
      bus.enqueue(const GameMessage(id: MsgId.reqAttack, payload: {}));
    });
    bus.subscribe(MsgId.reqAttack, (_) => secondReceived++);
    bus.enqueue(const GameMessage(id: MsgId.reqLogin, payload: {}));
    bus.flush();
    expect(secondReceived, 0);
    bus.flush();
    expect(secondReceived, 1);
  });

  test('Mock datasource only accepts documented test credentials', () async {
    const source = MockServerDataSource();
    expect((await source.checkAccount('test', '123456')).ok, isTrue);
    expect((await source.checkAccount('test', 'wrong')).ok, isFalse);
    expect((await source.getRoleList(1)).single.name, 'TestWarrior');
    expect((await source.getRoleList(99)), isEmpty);
  });

  test('resource root points to Android shared storage mapping', () {
    expect(GameConst.rootPath, '/storage/emulated/0/mir2');
    expect(GameConst.dataPath, '${GameConst.rootPath}/data');
  });
}
