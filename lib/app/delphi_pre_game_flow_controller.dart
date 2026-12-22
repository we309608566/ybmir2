import 'dart:typed_data';

import 'client_flow_coordinator.dart';
import '../core/network/delphi_account_record.dart';
import '../core/network/delphi_gateway_session.dart';
import '../core/network/delphi_login_responses.dart';
import '../core/network/delphi_legacy_protocol.dart';
import '../core/network/socket_gateway.dart';

typedef DelphiServerListHandler = void Function(
  List<DelphiServerListEntry> servers,
);
typedef DelphiCharacterListHandler = void Function(
  List<DelphiCharacterSlot> characters,
);
typedef DelphiFlowErrorHandler = void Function(String message);
typedef DelphiFlowPacketHandler = void Function(DecodedDelphiPacket packet);

enum _GatewayPurpose { login, characterSelection, run }

/// Coordinates the verified pre-game Delphi request/response sequence.
/// The initial LoginGate endpoint and client version/run code are injected;
/// this class does not guess them from the display server list.
class DelphiPreGameFlowController {
  DelphiPreGameFlowController({
    required this.coordinator,
    required this.clientVersion,
    required this.runLoginCode,
    this.onServerList,
    this.onCharacterList,
    this.onCharacterGatewayReady,
    this.onGameEntered,
    this.onError,
    this.onStatus,
    this.onAnnouncement,
    this.onAccountUpdateRequired,
    this.onUnclassifiedPacket,
  }) {
    _session = DelphiGatewaySession(
      onMessage: _handlePacket,
      onStateChanged: _handleGatewayState,
      onError: _handleGatewayError,
      onProtocolError: (error) => onError?.call('协议数据错误：$error'),
    );
  }

  final ClientFlowCoordinator coordinator;
  final int clientVersion;
  final int runLoginCode;
  final DelphiServerListHandler? onServerList;
  final DelphiCharacterListHandler? onCharacterList;

  /// Called after the character-selection gateway connects. The UI should
  /// play the source-verified stone-door transition, then call
  /// requestCharacters() when the transition is complete.
  final void Function()? onCharacterGatewayReady;
  final DelphiFlowPacketHandler? onGameEntered;
  final DelphiFlowErrorHandler? onError;
  final DelphiFlowErrorHandler? onStatus;
  final DelphiFlowPacketHandler? onAnnouncement;
  final DelphiFlowPacketHandler? onAccountUpdateRequired;
  final DelphiFlowPacketHandler? onUnclassifiedPacket;

  late final DelphiGatewaySession _session;
  _GatewayPurpose? _pendingPurpose;
  String? _account;
  Uint8List? _selectedCharacterNameBytes;
  int? _certification;
  bool? _pendingCharacterCreate;

  GatewayState get gatewayState => _session.state;
  bool get isConnected => _session.isConnected;

  Future<void> connectLoginGateway(String host, int port) async {
    _pendingPurpose = _GatewayPurpose.login;
    await _session.connect(host, port);
  }

  void login(String account, String password) {
    _requireConnected();
    _account = account;
    _session.login(account, password);
  }

  void loginBytes({
    required String account,
    required Uint8List accountBytes,
    required Uint8List passwordBytes,
  }) {
    _requireConnected();
    _account = account;
    _session.loginBytes(accountBytes, passwordBytes);
  }

  void registerAccountRecord(Uint8List recordBytes) {
    _requireConnected();
    coordinator.openRegistration();
    _session.registerAccountRecord(recordBytes);
  }

  void registerAccount(DelphiUserEntryData data) {
    registerAccountRecord(DelphiAccountRecordBuilder.build(data));
  }

  void updateAccount(DelphiUserEntryData data) {
    updateAccountRecord(DelphiAccountRecordBuilder.build(data));
  }

  void updateAccountRecord(Uint8List recordBytes) {
    _requireConnected();
    coordinator.openAccountUpdate();
    _session.updateAccountRecord(recordBytes);
  }

  void changePassword(
    String account,
    String oldPassword,
    String newPassword,
  ) {
    _requireConnected();
    coordinator.openPasswordChange();
    _session.changePassword(account, oldPassword, newPassword);
  }

  void changePasswordBytes({
    required Uint8List accountBytes,
    required Uint8List oldPasswordBytes,
    required Uint8List newPasswordBytes,
  }) {
    _requireConnected();
    coordinator.openPasswordChange();
    _session.changePasswordBytes(
      accountBytes,
      oldPasswordBytes,
      newPasswordBytes,
    );
  }

  void selectServer(String serverName) {
    _requireConnected();
    coordinator.gatewayConnecting(serverName);
    _session.selectServer(serverName);
  }

  void selectServerBytes({
    required String displayName,
    required Uint8List serverNameBytes,
  }) {
    _requireConnected();
    coordinator.gatewayConnecting(displayName);
    _session.selectServerBytes(serverNameBytes);
  }

  void createCharacterBytes({
    required Uint8List nameBytes,
    required int hair,
    required int job,
    required int sex,
  }) {
    _requireConnected();
    final account = _account;
    if (account == null) throw StateError('Login account is not available.');
    coordinator.characterOperationStarted(creating: true);
    _pendingCharacterCreate = true;
    _session.createCharacterBytes(account, nameBytes, hair, job, sex);
  }

  void deleteCharacterBytes(Uint8List nameBytes) {
    _requireConnected();
    coordinator.characterOperationStarted(creating: false);
    _pendingCharacterCreate = false;
    _session.deleteCharacterBytes(nameBytes);
  }

  /// Call after the original stone-door animation completes.
  void requestCharacters() {
    _requireConnected();
    final account = _account;
    final certification = _certification;
    if (account == null || certification == null) {
      throw StateError('Login account/certification is not available.');
    }
    _session.queryCharacters(account, certification);
  }

  void createCharacter({
    required String name,
    required int hair,
    required int job,
    required int sex,
  }) {
    _requireConnected();
    final account = _account;
    if (account == null) throw StateError('Login account is not available.');
    coordinator.characterOperationStarted(creating: true);
    _pendingCharacterCreate = true;
    _session.createCharacter(account, name, hair, job, sex);
  }

  void deleteCharacter(String name) {
    _requireConnected();
    coordinator.characterOperationStarted(creating: false);
    _pendingCharacterCreate = false;
    _session.deleteCharacter(name);
  }

  void selectCharacter({required int slotIndex, required String name}) {
    _requireConnected();
    final account = _account;
    if (account == null) throw StateError('Login account is not available.');
    selectCharacterBytes(
      slotIndex: slotIndex,
      nameBytes: DelphiLegacyProtocolCodec.asciiBody(name),
    );
  }

  void selectCharacterBytes({
    required int slotIndex,
    required Uint8List nameBytes,
  }) {
    _requireConnected();
    final account = _account;
    if (account == null) throw StateError('Login account is not available.');
    _selectedCharacterNameBytes = Uint8List.fromList(nameBytes);
    coordinator.characterSelected(slotIndex);
  }

  void acknowledgeLoginNotice() {
    _requireConnected();
    _session.acknowledgeLoginNotice();
  }

  void startSelectedCharacter() {
    _requireConnected();
    final account = _account;
    final nameBytes = _selectedCharacterNameBytes;
    if (account == null || nameBytes == null) {
      throw StateError('No character has been selected.');
    }
    coordinator.enteringGame();
    _session.selectCharacterBytes(account, nameBytes);
  }

  Future<void> close() => _session.disconnect();

  void _handleGatewayState(GatewayState state) {
    if (state != GatewayState.connected) return;
    final purpose = _pendingPurpose;
    _pendingPurpose = null;
    switch (purpose) {
      case _GatewayPurpose.login:
        coordinator.showLogin();
        break;
      case _GatewayPurpose.characterSelection:
        coordinator.gatewayConnected();
        onCharacterGatewayReady?.call();
        break;
      case _GatewayPurpose.run:
        final account = _account;
        final characterNameBytes = _selectedCharacterNameBytes;
        final certification = _certification;
        if (account == null || characterNameBytes == null || certification == null) {
          onError?.call('RunGate 已连接，但登录上下文不完整。');
          return;
        }
        _session.runLoginBytes(
          account: account,
          characterNameBytes: characterNameBytes,
          certification: certification,
          clientVersion: clientVersion,
          runLoginCode: runLoginCode,
        );
        break;
      case null:
        break;
    }
  }

  void _handleGatewayError(Object error, StackTrace stackTrace) {
    coordinator.fail('网关连接错误：$error');
    onError?.call('网关连接错误：$error');
  }

  void _handlePacket(DecodedDelphiPacket packet) {
    switch (packet.message.ident) {
      case DelphiMessageIds.accountNotFound:
        _fail('账号不存在。', returnTo: ClientFlowStage.login);
        break;
      case DelphiMessageIds.passwordFail:
        final reason = switch (packet.message.recog) {
          -1 => '密码错误。',
          -2 => '密码错误次数过多，账号暂时锁定。',
          -3 => '账号已登录或异常锁定。',
          -4 => '账号访问失败。',
          -5 => '账号已锁定。',
          _ => '账号不存在或未知登录错误。',
        };
        _fail(reason, returnTo: ClientFlowStage.login);
        break;
      case DelphiMessageIds.registerSuccess:
        coordinator.registrationAccepted();
        onStatus?.call('账号注册成功。');
        break;
      case DelphiMessageIds.registerFail:
        final reason = switch (packet.message.recog) {
          0 => '账号已被使用。',
          -2 => '注册失败，服务器繁忙。',
          _ => '账号注册失败，检查账号字符和长度。',
        };
        _fail(reason, returnTo: ClientFlowStage.registerAccount);
        break;
      case DelphiMessageIds.changePasswordSuccess:
        coordinator.passwordChangeAccepted();
        onStatus?.call('密码修改成功。');
        break;
      case DelphiMessageIds.changePasswordFail:
        final reason = switch (packet.message.recog) {
          -1 => '原密码不正确。',
          -2 => '新密码确认不一致。',
          _ => '密码修改失败。',
        };
        _fail(reason, returnTo: ClientFlowStage.changePassword);
        break;
      case DelphiMessageIds.needUpdateAccount:
        coordinator.openAccountUpdate();
        onAccountUpdateRequired?.call(packet);
        break;
      case DelphiMessageIds.updateAccountSuccess:
        coordinator.accountUpdateAccepted();
        onStatus?.call('账号资料更新成功。');
        break;
      case DelphiMessageIds.updateAccountFail:
        coordinator.accountUpdateAccepted();
        onStatus?.call('账号资料更新失败，返回区服选择。');
        break;
      case DelphiMessageIds.sendNotice:
        coordinator.showAnnouncement('服务器公告');
        onAnnouncement?.call(packet);
        break;
      case DelphiMessageIds.versionFail:
        _fail('客户端版本与服务器版本不一致。', returnTo: ClientFlowStage.login);
        break;
      case DelphiMessageIds.passwordAcceptedServerList:
        final servers = DelphiLoginResponseParser.parseServerList(packet);
        coordinator.loginAccepted();
        onServerList?.call(servers);
        break;
      case DelphiMessageIds.selectServerAccepted:
        final endpoint =
            DelphiLoginResponseParser.parseCharacterGateway(packet);
        _certification = endpoint.certification;
        _switchGateway(
          endpoint.host,
          endpoint.port,
          _GatewayPurpose.characterSelection,
        );
        break;
      case DelphiMessageIds.characterList:
        final characters = DelphiLoginResponseParser.parseCharacters(packet);
        coordinator.characterListReceived();
        final operation = _pendingCharacterCreate;
        if (operation != null) {
          coordinator.characterOperationCompleted(creating: operation);
          _pendingCharacterCreate = null;
        }
        onCharacterList?.call(characters);
        break;
      case DelphiMessageIds.createCharacterSuccess:
        requestCharacters();
        break;
      case DelphiMessageIds.createCharacterFail:
        final reason = switch (packet.message.recog) {
          0 => '角色名称包含非法字符。',
          2 => '角色名称已被使用。',
          3 => '每个账号最多创建两个角色。',
          4 => '创建角色时发生错误。',
          _ => '创建角色失败。',
        };
        _pendingCharacterCreate = null;
        _fail(reason, returnTo: ClientFlowStage.characterSelection);
        break;
      case DelphiMessageIds.deleteCharacterSuccess:
        requestCharacters();
        break;
      case DelphiMessageIds.deleteCharacterFail:
        _pendingCharacterCreate = null;
        _fail('删除角色失败。', returnTo: ClientFlowStage.characterSelection);
        break;
      case DelphiMessageIds.startPlay:
        final endpoint = DelphiLoginResponseParser.parseRunGateway(packet);
        _switchGateway(endpoint.host, endpoint.port, _GatewayPurpose.run);
        break;
      case DelphiMessageIds.startFail:
        _fail('游戏服务器当前无法接纳角色。');
        break;
      case DelphiMessageIds.characterListFail:
        _fail('获取角色列表失败。');
        break;
      case DelphiMessageIds.outOfConnection:
        _fail('服务器已断开连接。');
        break;
      case DelphiMessageIds.logon:
        coordinator.gameEntered();
        onGameEntered?.call(packet);
        break;
      default:
        onUnclassifiedPacket?.call(packet);
        break;
    }
  }

  void _switchGateway(
    String host,
    int port,
    _GatewayPurpose purpose,
  ) {
    _pendingPurpose = purpose;
    _session.disconnect().then((_) => _session.connect(host, port)).catchError(
      (Object error, StackTrace stackTrace) {
        _handleGatewayError(error, stackTrace);
      },
    );
  }

  void _fail(String message, {ClientFlowStage? returnTo}) {
    coordinator.fail(message, returnTo: returnTo);
    onError?.call(message);
  }

  void _requireConnected() {
    if (!_session.isConnected) {
      throw StateError('Delphi gateway is not connected.');
    }
  }
}
