import 'game_packet.dart';

/// States in the Delphi/Mir2 login → server → character → game sequence.
enum Mir2LoginStage {
  idle,
  connectingLoginGate,
  awaitingLoginResult,
  choosingServer,
  connectingSelectGate,
  awaitingCharacterList,
  choosingCharacter,
  awaitingGameStart,
  enteringGame,
  failed,
}

/// Parsed server entry from SM_PASSOKSELECTSERVER's slash-delimited body.
class Mir2ServerEntry {
  const Mir2ServerEntry({required this.name, required this.status});
  final String name;
  final int status;
}

/// Endpoint returned by SM_SELECTSERVEROK or SM_STARTPLAY.
class Mir2Endpoint {
  const Mir2Endpoint({required this.host, required this.port, this.certification});
  final String host;
  final int port;
  final int? certification;

  static Mir2Endpoint parse(String body, {bool withCertification = false}) {
    final fields = body.split('/');
    final expected = withCertification ? 3 : 2;
    if (fields.length != expected || fields.any((field) => field.trim().isEmpty)) {
      throw FormatException('Unexpected MIR2 endpoint body shape', body);
    }
    final port = int.tryParse(fields[1]);
    if (port == null || port < 1 || port > 65535) {
      throw FormatException('Invalid MIR2 TCP port', body);
    }
    final cert = withCertification ? int.tryParse(fields[2]) : null;
    if (withCertification && cert == null) {
      throw FormatException('Invalid MIR2 certification value', body);
    }
    return Mir2Endpoint(host: fields[0], port: port, certification: cert);
  }
}

/// Protocol-level login flow. UI and socket ownership remain outside this
/// class; callbacks are invoked by the application/network coordinator.
///
/// Message IDs and body layouts here are sourced from Delphi ClMain.pas and
/// MirGo internal/protocol/message.go + cmd/client/main.go. Version and run
/// login code are injected from verified project configuration; never guessed.
class Mir2LoginFlow {
  Mir2LoginFlow({
    required this.connect,
    required this.sendEncodedPayload,
    required this.clientVersion,
    required this.runLoginCode,
    this.onStageChanged,
    this.onServers,
    this.onCharacters,
    this.onError,
  });

  final void Function(String host, int port) connect;
  /// Accepts already-6Bit-encoded payload; transport adds #sequence...!.
  final void Function(String encodedPayload) sendEncodedPayload;
  final int clientVersion;
  final int runLoginCode;
  final void Function(Mir2LoginStage stage)? onStageChanged;
  final void Function(List<Mir2ServerEntry> servers)? onServers;
  final void Function(String rawBody)? onCharacters;
  final void Function(String message)? onError;

  static const int cmQueryChr = 100;
  static const int cmNewChr = 101;
  static const int cmDelChr = 102;
  static const int cmSelChr = 103;
  static const int cmSelectServer = 104;
  static const int cmProtocol = 2000;
  static const int cmIdPassword = 2001;

  static const int smQueryChr = 520;
  static const int smNewChrSuccess = 521;
  static const int smDelChrSuccess = 523;
  static const int smStartPlay = 525;
  static const int smStartFail = 526;
  static const int smQueryChrFail = 527;
  static const int smPassOkSelectServer = 529;
  static const int smSelectServerOk = 530;
  static const int smVersionFail = 1106;

  Mir2LoginStage _stage = Mir2LoginStage.idle;
  String _account = '';
  String _password = '';
  String _character = '';
  int? _certification;

  Mir2LoginStage get stage => _stage;

  void _setStage(Mir2LoginStage value) {
    _stage = value;
    onStageChanged?.call(value);
  }

  void _send(int ident, {int recog = 0, String body = ''}) {
    final header = Mir2LegacyCodec.encodeDefaultMessage(
      packetId: ident,
      recog: recog,
    );
    sendEncodedPayload(body.isEmpty
        ? header
        : header + Mir2LegacyCodec.encodeString(body));
  }

  /// Call after the LoginGate TCP connection is established.
  void login(String account, String password) {
    if (account.isEmpty || password.isEmpty) {
      throw ArgumentError('Account and password are required');
    }
    _account = account;
    _password = password;
    _setStage(Mir2LoginStage.awaitingLoginResult);
    // Delphi ClMain.pas SendLogin: CM_IDPASSWORD, body account/password.
    _send(cmIdPassword, body: '$account/$password');
  }

  /// User selects one of the server names returned by message 529.
  void selectServer(String name) {
    if (_stage != Mir2LoginStage.choosingServer || name.isEmpty) {
      throw StateError('Server selection is not currently available');
    }
    _setStage(Mir2LoginStage.connectingSelectGate);
    _send(cmSelectServer, body: name);
  }

  /// Call when the selected-server TCP connection is established.
  void onSelectGateConnected() {
    if (_stage != Mir2LoginStage.connectingSelectGate) {
      throw StateError('Not waiting for a selected-server connection');
    }
    // MirGo mirrors Delphi's version handshake on the selected gate.
    _send(cmProtocol, recog: clientVersion);
    _send(cmIdPassword, body: '$_account/$_password');
    _setStage(Mir2LoginStage.awaitingCharacterList);
  }

  void createCharacter({
    required String name,
    required int hair,
    required int job,
    required int sex,
  }) {
    if (_stage != Mir2LoginStage.choosingCharacter || name.isEmpty) {
      throw StateError('Character creation is not currently available');
    }
    // Delphi SendNewChr: account/name/hair/job/sex.
    _send(cmNewChr, body: '$_account/$name/$hair/$job/$sex');
  }

  void deleteCharacter(String name) {
    if (_stage != Mir2LoginStage.choosingCharacter || name.isEmpty) {
      throw StateError('Character deletion is not currently available');
    }
    // Delphi SendDelChr sends the character name as its body.
    _send(cmDelChr, body: name);
  }

  void _queryCharacters() {
    final certification = _certification;
    if (certification == null) {
      throw StateError('Cannot query characters before server certification');
    }
    _send(cmQueryChr, body: '$_account/$certification');
    _setStage(Mir2LoginStage.awaitingCharacterList);
  }

  void selectCharacter(String name) {
    if (_stage != Mir2LoginStage.choosingCharacter || name.isEmpty) {
      throw StateError('Character selection is not currently available');
    }
    _character = name;
    _setStage(Mir2LoginStage.awaitingGameStart);
    // Delphi SendSelChr: LoginId + "/" + character name.
    _send(cmSelChr, body: '$_account/$_character');
  }

  /// Dispatch only the login/character messages with verified IDs.
  void onPacket(GamePacket packet) {
    final body = Mir2LegacyCodec.decodeString(packet.payload);
    try {
      switch (packet.packetId) {
        case smPassOkSelectServer:
          final fields = body.split('/');
          if (fields.isEmpty || fields.length.isOdd) {
            throw FormatException('Malformed server list body', body);
          }
          final servers = <Mir2ServerEntry>[];
          for (var i = 0; i < fields.length; i += 2) {
            if (fields[i].isNotEmpty) {
              final status = int.tryParse(fields[i + 1]);
              if (status == null) {
                throw FormatException('Malformed server status', fields[i + 1]);
              }
              servers.add(Mir2ServerEntry(name: fields[i], status: status));
            }
          }
          if (servers.isEmpty) throw const FormatException('Server list is empty');
          if (_stage == Mir2LoginStage.awaitingCharacterList) {
            // Selected-gate re-authentication succeeded: Delphi waits for the
            // door transition, then sends CM_QUERYCHR(LoginId/Certification).
            _queryCharacters();
          } else {
            onServers?.call(List.unmodifiable(servers));
            _setStage(Mir2LoginStage.choosingServer);
          }
          break;
        case smSelectServerOk:
          final endpoint = Mir2Endpoint.parse(body, withCertification: true);
          _certification = endpoint.certification;
          _setStage(Mir2LoginStage.connectingSelectGate);
          connect(endpoint.host, endpoint.port);
          break;
        case smQueryChr:
          onCharacters?.call(body);
          _setStage(Mir2LoginStage.choosingCharacter);
          break;
        case smNewChrSuccess:
        case smDelChrSuccess:
          // Delphi refreshes the character list after either mutation.
          _queryCharacters();
          break;
        case smQueryChrFail:
          onCharacters?.call('');
          _setStage(Mir2LoginStage.choosingCharacter);
          break;
        case smStartPlay:
          // Delphi's start-play body identifies the run gate; MirGo single
          // server mode keeps the current socket and sends the raw run-login.
          // Multi-gate endpoint switching is not inferred from body alone.
          Mir2Endpoint.parse(body);
          final cert = _certification;
          if (cert == null) throw const FormatException('Missing server certification');
          final raw = '**$_account/$_character/$cert/$clientVersion/$runLoginCode';
          sendEncodedPayload(Mir2LegacyCodec.encodeString(raw));
          _setStage(Mir2LoginStage.enteringGame);
          break;
        case smStartFail:
          _setStage(Mir2LoginStage.failed);
          onError?.call('服务器当前无法开始游戏（SM_STARTFAIL）');
          break;
        case smVersionFail:
          _setStage(Mir2LoginStage.failed);
          onError?.call('客户端与服务器版本不一致（SM_VERSION_FAIL）');
          break;
      }
    } on FormatException catch (error) {
      _setStage(Mir2LoginStage.failed);
      onError?.call('原版登录协议数据格式错误：$error');
    }
  }
}
