import 'dart:convert';
import 'dart:typed_data';

import 'socket_gateway.dart';
import 'delphi_legacy_protocol.dart';

typedef DelphiMessageHandler = void Function(DecodedDelphiPacket packet);

/// Binds the source-verified Delphi packet codec to the raw TCP transport.
/// Endpoint selection remains the caller's responsibility.
class DelphiGatewaySession {
  DelphiGatewaySession({
    required this.onMessage,
    this.onStateChanged,
    this.onError,
    this.onProtocolError,
  }) {
    _gateway = SocketGateway(
      onBytes: _handleBytes,
      onStateChanged: onStateChanged,
      onError: onError,
    );
  }

  final DelphiMessageHandler onMessage;
  final GatewayStateHandler? onStateChanged;
  final GatewayErrorHandler? onError;
  final void Function(Object error)? onProtocolError;

  late final SocketGateway _gateway;
  final DelphiPacketStreamDecoder _stream = DelphiPacketStreamDecoder();
  int _nextSequence = 1;

  GatewayState get state => _gateway.state;
  bool get isConnected => _gateway.isConnected;

  Future<void> connect(String host, int port) =>
      _gateway.connect(host, port);

  Future<void> disconnect() async {
    _stream.clear();
    await _gateway.disconnect();
  }

  void acknowledgeLoginNotice() => _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(
            recog: 0,
            ident: DelphiMessageIds.loginNoticeOk,
          ),
        ),
      );

  void login(String account, String password) => _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.login),
          body: DelphiLegacyProtocolCodec.asciiBody('$account/$password'),
        ),
      );

  void loginBytes(Uint8List accountBytes, Uint8List passwordBytes) => _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.login),
          body: DelphiLegacyProtocolCodec.loginBodyBytes(
            accountBytes,
            passwordBytes,
          ),
        ),
      );

  void selectServer(String serverName) => _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.selectServer),
          body: DelphiLegacyProtocolCodec.asciiBody(serverName),
        ),
      );

  void changePassword(
    String account,
    String oldPassword,
    String newPassword,
  ) =>
      _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.changePassword),
          body: DelphiLegacyProtocolCodec.asciiBody(
            '$account\t$oldPassword\t$newPassword',
          ),
        ),
      );

  void changePasswordBytes(
    Uint8List accountBytes,
    Uint8List oldPasswordBytes,
    Uint8List newPasswordBytes,
  ) =>
      _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(
            recog: 0,
            ident: DelphiMessageIds.changePassword,
          ),
          body: DelphiLegacyProtocolCodec.changePasswordBodyBytes(
            accountBytes,
            oldPasswordBytes,
            newPasswordBytes,
          ),
        ),
      );

  void queryCharacters(String account, int certification) => _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.queryCharacter),
          body: DelphiLegacyProtocolCodec.asciiBody('$account/$certification'),
        ),
      );

  void createCharacter(
    String account,
    String characterName,
    int hair,
    int job,
    int sex,
  ) =>
      _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.newCharacter),
          body: DelphiLegacyProtocolCodec.asciiBody(
            '$account/$characterName/$hair/$job/$sex',
          ),
        ),
      );

  void deleteCharacter(String characterName) => _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.deleteCharacter),
          body: DelphiLegacyProtocolCodec.asciiBody(characterName),
        ),
      );

  void selectCharacter(String account, String characterName) => _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.selectCharacter),
          body: DelphiLegacyProtocolCodec.asciiBody('$account/$characterName'),
        ),
      );

  void selectServerBytes(Uint8List serverNameBytes) => _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.selectServer),
          body: serverNameBytes,
        ),
      );

  void createCharacterBytes(
    String account,
    Uint8List characterNameBytes,
    int hair,
    int job,
    int sex,
  ) =>
      _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.newCharacter),
          body: DelphiLegacyProtocolCodec.newCharacterBodyBytes(
            account,
            characterNameBytes,
            hair,
            job,
            sex,
          ),
        ),
      );

  void deleteCharacterBytes(Uint8List characterNameBytes) => _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.deleteCharacter),
          body: characterNameBytes,
        ),
      );

  void selectCharacterBytes(
    String account,
    Uint8List characterNameBytes,
  ) =>
      _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.selectCharacter),
          body: DelphiLegacyProtocolCodec.selectCharacterBodyBytes(
            account,
            characterNameBytes,
          ),
        ),
      );

  void runLoginBytes({
    required String account,
    required Uint8List characterNameBytes,
    required int certification,
    required int clientVersion,
    required int runLoginCode,
  }) =>
      _send(DelphiLegacyProtocolCodec.encode6Bit(
        DelphiLegacyProtocolCodec.runLoginBodyBytes(
          account: account,
          characterNameBytes: characterNameBytes,
          certification: certification,
          clientVersion: clientVersion,
          runLoginCode: runLoginCode,
        ),
      ));

  void runLogin({
    required String account,
    required String characterName,
    required int certification,
    required int clientVersion,
    required int runLoginCode,
  }) =>
      _send(DelphiLegacyProtocolCodec.runLoginPayload(
        account: account,
        characterName: characterName,
        certification: certification,
        clientVersion: clientVersion,
        runLoginCode: runLoginCode,
      ));

  /// Registration/update bodies are fixed Delphi short-string records. Raw
  /// record bytes are accepted until the Windows ANSI record encoder is done.
  void registerAccountRecord(Uint8List recordBytes) => _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.registerAccount),
          body: recordBytes,
        ),
      );

  void updateAccountRecord(Uint8List recordBytes) => _send(
        DelphiLegacyProtocolCodec.encodePayload(
          const DelphiDefaultMessage(recog: 0, ident: DelphiMessageIds.updateAccount),
          body: recordBytes,
        ),
      );

  void _send(String encodedPayload) {
    if (!_gateway.isConnected) {
      throw StateError('Delphi gateway is not connected.');
    }
    final sequence = _nextSequence;
    _nextSequence = sequence == 9 ? 1 : sequence + 1;
    final frame = DelphiLegacyProtocolCodec.wrapPacket(sequence, encodedPayload);
    _gateway.send(Uint8List.fromList(ascii.encode(frame)));
  }

  void _handleBytes(Uint8List bytes) {
    final acknowledgementCount = _stream.takeAcknowledgementCount(bytes);
    if (acknowledgementCount > 0 && _gateway.isConnected) {
      // Delphi CSocketRead echoes one '*' for a received acknowledgement.
      _gateway.send(Uint8List.fromList(const [0x2a]));
    }

    for (final packet in _stream.add(bytes)) {
      try {
        onMessage(DelphiLegacyProtocolCodec.decodePayload(
          sequence: packet.sequence,
          payload: packet.payload,
        ));
      } on Object catch (error) {
        onProtocolError?.call(error);
      }
    }
  }
}
