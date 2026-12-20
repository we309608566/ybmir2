import 'dart:collection';
import 'dart:typed_data';

import 'package:vector_math/vector_math_64.dart';

import '../world/actor.dart';
import '../world/actor_state.dart';
import '../world/player_actor.dart';
import '../world/space_hash_grid.dart';
import 'game_packet.dart';
import 'net_isolate_worker.dart';
import 'packet_queue.dart';
import 'position_interpolator.dart';
import '../script/script_event_dispatcher.dart';

enum LoginConnectionState {
  notConnected,
  handshaking,
  loggedIn,
  disconnected,
}

enum _LegacyRoute { loginGate, characterGate, gameGate }

class ActorSnapshot {
  ActorSnapshot({
    required this.actorId,
    required Vector2 position,
    required this.receiveTime,
    this.direction,
    this.isWalking,
  }) : position = position.clone();

  final int actorId;
  final Vector2 position;
  final DateTime receiveTime;
  final Dir8? direction;
  final bool? isWalking;
}

typedef ActorSnapshotDecoder = Iterable<ActorSnapshot> Function(GamePacket packet);
typedef RemoteActorFactory = Actor Function(ActorSnapshot snapshot);

/// Main-isolate coordinator. Network callbacks only enqueue data; tick() is the
/// sole place where packets can change login/world/Actor state.
class WorldSyncManager {
  WorldSyncManager({
    required this.spaceHashGrid,
    required this.worker,
    required this.localPlayer,
    this.snapshotDecoder,
    this.remoteActorFactory,
    this.onLoginStateChanged,
    this.onServerListPacket,
    this.onCharacterListPacket,
    this.onWarning,
    this.scriptEventDispatcher,
    this.packetQueueMaxLength = 2048,
    this.maxPacketsPerTick = 128,
    this.interpolationDelay = const Duration(milliseconds: 100),
  }) : packetQueue = PacketQueue(maxLength: packetQueueMaxLength) {
    worker.onPacket = _enqueuePacket;
    worker.onState = _enqueueTransportState;
    worker.onWarning = _enqueueWarning;
    worker.onControl = _enqueueControl;
  }

  final SpaceHashGrid spaceHashGrid;
  final NetIsolateWorker worker;
  final PlayerActor localPlayer;
  final ActorSnapshotDecoder? snapshotDecoder;
  final RemoteActorFactory? remoteActorFactory;
  final void Function(LoginConnectionState state)? onLoginStateChanged;
  final void Function(GamePacket packet)? onServerListPacket;
  final void Function(GamePacket packet)? onCharacterListPacket;
  final void Function(String message)? onWarning;
  final ScriptEventDispatcher? scriptEventDispatcher;
  final int packetQueueMaxLength;
  final int maxPacketsPerTick;
  final Duration interpolationDelay;
  final PacketQueue packetQueue;

  final Map<int, Actor> _actorsById = <int, Actor>{};
  final Map<int, PositionInterpolator> _interpolators =
      <int, PositionInterpolator>{};
  final Queue<String> _transportEvents = Queue<String>();
  final Queue<String> _controlEvents = Queue<String>();
  final Queue<String> _warningEvents = Queue<String>();
  final Vector2 _samplePosition = Vector2.zero();

  static const double legacyTileWidth = 48;
  static const double legacyTileHeight = 32;
  static const int legacyClientVersionNumber = 120040918;

  LoginConnectionState loginState = LoginConnectionState.notConnected;
  _LegacyRoute _route = _LegacyRoute.loginGate;
  String _account = '';
  String _password = '';
  String _selectedCharacter = '';
  int _certification = 0;
  int _clientVersionNumber = 0;
  int _runLoginCode = 0;
  int? _localServerActorId;
  bool _credentialsReady = false;
  bool _manualDisconnect = false;

  int? get localServerActorId => _localServerActorId;
  int get remoteActorCount => _actorsById.length;
  int get interpolationCount => _interpolators.length;

  /// Starts at the original login-gate endpoint. CLIENT_VERSION_NUMBER and
  /// RUNLOGINCODE are build/server-variant values and must be supplied from
  /// verified source/config; no guessed defaults are used.
  ///
  /// Delphi's observed flow sends CM_IDPASSWORD on the login gate. Its client
  /// version is carried later in the raw **run-login string after SM_STARTPLAY;
  /// there is no verified standalone CM_PROTOCOL preflight send in ClMain.pas.
  void beginLogin({
    required String host,
    required int port,
    required String account,
    required String password,
    int clientVersionNumber = legacyClientVersionNumber,
    required int runLoginCode,
  }) {
    if (host.trim().isEmpty || port < 1 || port > 65535) {
      throw ArgumentError('Invalid login-gate endpoint');
    }
    _account = account;
    _password = password;
    _clientVersionNumber = clientVersionNumber;
    _runLoginCode = runLoginCode;
    _credentialsReady = account.isNotEmpty && password.isNotEmpty;
    _manualDisconnect = false;
    _route = _LegacyRoute.loginGate;
    _setLoginState(LoginConnectionState.handshaking);
    worker.connect(host, port, autoReconnect: true);
  }

  /// Call after SM_PASSOK_SELECTSERVER (529) has been delivered to the UI.
  void selectServer(String serverName) {
    if (_route != _LegacyRoute.loginGate || serverName.isEmpty) return;
    _sendDefaultMessage(
      packetId: 104, // CM_SELECTSERVER
      body: serverName,
    );
  }

  /// Call after SM_QUERYCHR (520) has been delivered to the character UI.
  void selectCharacter(String characterName) {
    if (_route != _LegacyRoute.characterGate || characterName.isEmpty) return;
    _selectedCharacter = characterName;
    _sendDefaultMessage(
      packetId: 103, // CM_SELCHR
      body: '$_account/$characterName',
    );
  }

  /// Send a legacy walk/run intent using Delphi SendActMsg's verified packing:
  /// Recog = MakeLong(tileX, tileY), Tag = direction. Server remains authoritative.
  void sendMovementIntent({
    required bool running,
    required int tileX,
    required int tileY,
    required int direction,
  }) {
    final packedPosition =
        ((tileY & 0xffff) << 16) | (tileX & 0xffff);
    sendAction(
      packetId: running ? 3013 : 3011, // CM_RUN / CM_WALK
      recog: packedPosition,
      tag: direction,
    );
  }

  /// Generic authoritative action sender. Local input is not applied to remote
  /// Actors; server responses remain the authority for world state.
  void sendAction({
    required int packetId,
    int recog = 0,
    int param = 0,
    int tag = 0,
    int series = 0,
    Uint8List? body,
  }) {
    if (loginState != LoginConnectionState.loggedIn) return;
    final header = Mir2LegacyCodec.encodeDefaultMessage(
      packetId: packetId,
      recog: recog,
      param: param,
      tag: tag,
      series: series,
    );
    final bodyText = body == null || body.isEmpty
        ? ''
        : Mir2LegacyCodec.encode6Bit(body);
    worker.sendProtocolText('$header$bodyText');
  }

  /// Consume at most [maxPacketsPerTick] packets from the existing fixed
  /// 20TPS game tick. Socket callbacks never call this method.
  void tick(double dt) {
    if (!dt.isFinite || dt < 0) {
      throw ArgumentError.value(dt, 'dt', 'must be finite and >= 0 seconds');
    }

    while (_transportEvents.isNotEmpty) {
      final event = _transportEvents.removeFirst();
      if (event == 'connected') {
        _onTransportConnected();
      } else if (event == 'disconnected') {
        if (!_manualDisconnect) {
          _setLoginState(LoginConnectionState.disconnected);
        }
      }
    }
    while (_warningEvents.isNotEmpty) {
      _warn(_warningEvents.removeFirst());
    }
    while (_controlEvents.isNotEmpty) {
      final control = _controlEvents.removeFirst();
      if (control.startsWith('+FAIL')) {
        _warn('Server rejected the last action (+FAIL)');
      }
    }

    var consumed = 0;
    while (consumed < maxPacketsPerTick) {
      final packet = packetQueue.takeNext();
      if (packet == null) break;
      scriptEventDispatcher?.enqueueFromServer(packet);
      _handlePacket(packet);
      consumed++;
    }

    scriptEventDispatcher?.tick();

    final renderTime = DateTime.now().subtract(interpolationDelay);
    final nearbyActors = spaceHashGrid.getNearby(localPlayer.worldPos, 800);
    for (final actor in nearbyActors) {
      if (actor is PlayerActor && actor.isLocalPlayer) continue;
      final interpolator = _interpolators[actor.actorId];
      if (interpolator == null) continue;
      interpolator.sampleInto(
        renderTime: renderTime,
        output: _samplePosition,
      );
      actor.worldPos.setFrom(_samplePosition);
      spaceHashGrid.updateActorPosition(actor);
    }
  }

  void dispose() {
    _manualDisconnect = true;
    packetQueue.clear();
    _transportEvents.clear();
    _controlEvents.clear();
    _warningEvents.clear();
    worker.dispose();
    _setLoginState(LoginConnectionState.notConnected);
  }

  void _enqueuePacket(GamePacket packet) {
    if (!packetQueue.enqueue(packet)) {
      _enqueueWarning('Packet queue full; incoming ${packet.priority.name} packet dropped');
    }
  }

  void _enqueueTransportState(String state) {
    _transportEvents.addLast(state);
  }

  void _enqueueWarning(String message) {
    _warningEvents.addLast(message);
  }

  void _enqueueControl(String control) {
    _controlEvents.addLast(control);
  }

  void _warn(String message) {
    onWarning?.call(message);
  }

  void _onTransportConnected() {
    _setLoginState(LoginConnectionState.handshaking);
    switch (_route) {
      case _LegacyRoute.loginGate:
        if (!_credentialsReady) {
          _warn('Login credentials are not configured');
          break;
        }
        // Delphi TfrmMain.SendLogin: CM_IDPASSWORD + EncodeString(uid/passwd).
        _sendDefaultMessage(packetId: 2001, body: '$_account/$_password');
        break;
      case _LegacyRoute.characterGate:
        // Delphi SendQueryChr: CM_QUERYCHR + EncodeString(LoginId/Certification).
        _sendDefaultMessage(
          packetId: 100,
          body: '$_account/$_certification',
        );
        break;
      case _LegacyRoute.gameGate:
        // Delphi SendRunLogin: **account/character/cert/version/runLoginCode.
        final raw = '**$_account/$_selectedCharacter/$_certification/'
            '$_clientVersionNumber/$_runLoginCode';
        worker.sendProtocolText(Mir2LegacyCodec.encodeString(raw));
        break;
    }
  }

  void _handlePacket(GamePacket packet) {
    switch (packet.packetId) {
      case 529: // SM_PASSOK_SELECTSERVER
        onServerListPacket?.call(packet);
        break;
      case 530: // SM_SELECTSERVER_OK: body = address/port/certification/
        final fields = _decodeSlashFields(packet.payload);
        if (fields.length < 3) {
          _warn('SM_SELECTSERVER_OK route payload is incomplete');
          break;
        }
        final nextPort = int.tryParse(fields[1]);
        final certification = int.tryParse(fields[2]);
        if (fields[0].isEmpty ||
            nextPort == null ||
            nextPort < 1 ||
            nextPort > 65535 ||
            certification == null) {
          _warn('SM_SELECTSERVER_OK contains an invalid endpoint/certification');
          break;
        }
        _certification = certification;
        _route = _LegacyRoute.characterGate;
        _switchEndpoint(fields[0], nextPort);
        break;
      case 520: // SM_QUERYCHR
        onCharacterListPacket?.call(packet);
        break;
      case 525: // SM_STARTPLAY: body = address/port/
        final fields = _decodeSlashFields(packet.payload);
        if (fields.length < 2) {
          _warn('SM_STARTPLAY route payload is incomplete');
          break;
        }
        final nextPort = int.tryParse(fields[1]);
        if (fields[0].isEmpty ||
            nextPort == null ||
            nextPort < 1 ||
            nextPort > 65535) {
          _warn('SM_STARTPLAY contains an invalid game endpoint');
          break;
        }
        _route = _LegacyRoute.gameGate;
        _switchEndpoint(fields[0], nextPort);
        break;
      case 50: // SM_LOGON: game-server login accepted; header is id/x/y/dir.
        if (_route == _LegacyRoute.gameGate) {
          _localServerActorId = packet.recog;
          localPlayer.worldPos.setValues(
            (packet.param * legacyTileWidth).toDouble(),
            (packet.tag * legacyTileHeight).toDouble(),
          );
          localPlayer.dir = Dir8.values[packet.series & 7];
          spaceHashGrid.updateActorPosition(localPlayer);
          _setLoginState(LoginConnectionState.loggedIn);
        }
        break;
      case 14: // SM_HIT
      case 15: // SM_HEAVYHIT
      case 16: // SM_BIGHIT
      case 17: // SM_SPELL
      case 18: // SM_POWERHIT
      case 19: // SM_LONGHIT
      case 24: // SM_WIDEHIT
      case 25: // SM_FIREHIT
      case 36: // SM_CRSHIT
      case 38: // SM_TWINHIT
        final actor = packet.recog == (_localServerActorId ?? localPlayer.actorId)
            ? localPlayer
            : _actorsById[packet.recog];
        if (actor != null) {
          actor.state.setActive(
            ActorStatus.attack,
            true,
            duration: actor.attackSpeed,
          );
        }
        break;
      case 501:
      case 502:
      case 503:
        _warn('MIR2 account authentication rejected (SM ${packet.packetId})');
        break;
      case 1106: // SM_VERSION_FAIL
        _warn('Server rejected client version (SM_VERSION_FAIL)');
        _setLoginState(LoginConnectionState.disconnected);
        break;
      default:
        try {
          if (_isLegacyMovementPacket(packet.packetId)) {
            _applySnapshot(ActorSnapshot(
              actorId: packet.recog,
              position: Vector2(
                (packet.param * legacyTileWidth).toDouble(),
                (packet.tag * legacyTileHeight).toDouble(),
              ),
              receiveTime: packet.receiveTime,
              direction: Dir8.values[packet.series & 7],
              isWalking: packet.packetId != 10,
            ));
          } else {
            final decoder = snapshotDecoder;
            if (decoder != null) {
              for (final snapshot in decoder(packet)) {
                _applySnapshot(snapshot);
              }
            }
          }
        } catch (error) {
          _warn('World snapshot decode warning: $error');
        }
    }
  }

  bool _isLegacyMovementPacket(int packetId) =>
      packetId == 6 || // SM_RUSH
      packetId == 7 || // SM_RUSHKUNG
      packetId == 9 || // SM_BACKSTEP
      packetId == 10 || // SM_TURN
      packetId == 11 || // SM_WALK
      packetId == 13; // SM_RUN

  void _applySnapshot(ActorSnapshot snapshot) {
    if (snapshot.actorId == (_localServerActorId ?? localPlayer.actorId)) {
      localPlayer.worldPos.setFrom(snapshot.position);
      if (snapshot.direction != null) localPlayer.dir = snapshot.direction!;
      if (snapshot.isWalking != null) {
        localPlayer.state.setActive(ActorStatus.walk, snapshot.isWalking!);
        localPlayer.state.setActive(ActorStatus.idle, !snapshot.isWalking!);
      }
      spaceHashGrid.updateActorPosition(localPlayer);
      return;
    }
    var actor = _actorsById[snapshot.actorId];
    if (actor == null) {
      actor = remoteActorFactory?.call(snapshot) ??
          PlayerActor(
            actorId: snapshot.actorId,
            worldPos: snapshot.position,
            isLocalPlayer: false,
          );
      _actorsById[snapshot.actorId] = actor;
      spaceHashGrid.insertActor(actor);
      _applySnapshotState(actor, snapshot);
      final interpolator = PositionInterpolator();
      interpolator.addSnapshot(snapshot.position, snapshot.receiveTime);
      _interpolators[snapshot.actorId] = interpolator;
      actor.lowFreqUpdate = _isBeyondInterpolationRange(snapshot.position);
      return;
    }
    final interpolator = _interpolators[snapshot.actorId];
    final beyondRange = _isBeyondInterpolationRange(snapshot.position);
    if (beyondRange) {
      // Far actors keep authoritative coordinates but skip smooth interpolation.
      actor.worldPos.setFrom(snapshot.position);
      actor.lowFreqUpdate = true;
      spaceHashGrid.updateActorPosition(actor);
      interpolator?.addSnapshot(snapshot.position, snapshot.receiveTime);
    } else if (actor.lowFreqUpdate) {
      // Re-entering the active radius snaps once to the latest server position,
      // then starts a fresh pair of interpolation samples (no stale drift).
      actor.worldPos.setFrom(snapshot.position);
      actor.lowFreqUpdate = false;
      interpolator?.reset();
      interpolator?.addSnapshot(snapshot.position, snapshot.receiveTime);
      spaceHashGrid.updateActorPosition(actor);
    } else {
      interpolator?.addSnapshot(snapshot.position, snapshot.receiveTime);
    }
    _applySnapshotState(actor, snapshot);
  }

  bool _isBeyondInterpolationRange(Vector2 position) {
    final dx = position.x - localPlayer.worldPos.x;
    final dy = position.y - localPlayer.worldPos.y;
    return dx * dx + dy * dy >
        SpaceHashGrid.lowFrequencyDistance * SpaceHashGrid.lowFrequencyDistance;
  }

  void _applySnapshotState(Actor actor, ActorSnapshot snapshot) {
    if (snapshot.direction != null) actor.dir = snapshot.direction!;
    if (snapshot.isWalking != null) {
      actor.state.setActive(ActorStatus.walk, snapshot.isWalking!);
      actor.state.setActive(ActorStatus.idle, !snapshot.isWalking!);
    }
  }

  void _switchEndpoint(String host, int port) {
    worker.disconnect();
    worker.connect(host, port, autoReconnect: true);
  }

  void _sendDefaultMessage({required int packetId, required String body}) {
    final header = Mir2LegacyCodec.encodeDefaultMessage(packetId: packetId);
    worker.sendProtocolText(
      '$header${Mir2LegacyCodec.encodeString(body)}',
    );
  }

  List<String> _decodeSlashFields(Uint8List payload) {
    if (payload.isEmpty) return const <String>[];
    return Mir2LegacyCodec.decodeString(payload).split('/');
  }

  void _setLoginState(LoginConnectionState next) {
    if (loginState == next) return;
    loginState = next;
    onLoginStateChanged?.call(next);
  }
}
