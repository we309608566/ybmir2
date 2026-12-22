/// Complete pre-game client flow. The UI and transport layers dispatch events
/// into this coordinator; protocol payload details remain owned by the verified
/// Delphi protocol adapter, not by presentation widgets.
enum ClientFlowStage {
  boot,
  intro,
  login,
  registerAccount,
  updateAccount,
  changePassword,
  serverList,
  connectingGateway,
  characterSelection,
  creatingCharacter,
  deletingCharacter,
  enteringGame,
  game,
  closed,
}

class ClientFlowSnapshot {
  const ClientFlowSnapshot({
    required this.stage,
    this.selectedServer,
    this.selectedCharacterId,
    this.announcement,
    this.lastError,
  });

  final ClientFlowStage stage;
  final String? selectedServer;
  final int? selectedCharacterId;
  final String? announcement;
  final String? lastError;

  ClientFlowSnapshot copyWith({
    ClientFlowStage? stage,
    String? selectedServer,
    int? selectedCharacterId,
    String? announcement,
    String? lastError,
    bool clearCharacter = false,
    bool clearError = false,
    bool clearAnnouncement = false,
  }) =>
      ClientFlowSnapshot(
        stage: stage ?? this.stage,
        selectedServer: selectedServer ?? this.selectedServer,
        selectedCharacterId: clearCharacter
            ? null
            : selectedCharacterId ?? this.selectedCharacterId,
        announcement:
            clearAnnouncement ? null : announcement ?? this.announcement,
        lastError: clearError ? null : lastError ?? this.lastError,
      );
}

typedef ClientFlowListener = void Function(ClientFlowSnapshot snapshot);

class ClientFlowCoordinator {
  ClientFlowCoordinator({ClientFlowStage initialStage = ClientFlowStage.boot})
      : _snapshot = ClientFlowSnapshot(stage: initialStage);

  ClientFlowSnapshot _snapshot;
  final List<ClientFlowListener> _listeners = <ClientFlowListener>[];

  ClientFlowSnapshot get snapshot => _snapshot;

  void addListener(ClientFlowListener listener) {
    if (!_listeners.contains(listener)) _listeners.add(listener);
  }

  void removeListener(ClientFlowListener listener) => _listeners.remove(listener);

  void _emit(ClientFlowSnapshot next) {
    _snapshot = next;
    for (final listener in List<ClientFlowListener>.of(_listeners)) {
      listener(_snapshot);
    }
  }

  void showIntro() => _emit(_snapshot.copyWith(stage: ClientFlowStage.intro));
  void showLogin() => _emit(_snapshot.copyWith(
        stage: ClientFlowStage.login,
        clearError: true,
      ));
  void openRegistration() =>
      _emit(_snapshot.copyWith(stage: ClientFlowStage.registerAccount));
  void openAccountUpdate() =>
      _emit(_snapshot.copyWith(stage: ClientFlowStage.updateAccount));

  void accountUpdateAccepted() => _emit(_snapshot.copyWith(
        stage: ClientFlowStage.serverList,
        clearError: true,
      ));

  void openPasswordChange() =>
      _emit(_snapshot.copyWith(stage: ClientFlowStage.changePassword));

  void registrationAccepted() => showLogin();

  void passwordChangeAccepted() => _emit(_snapshot.copyWith(
        stage: ClientFlowStage.login,
        clearError: true,
      ));

  void loginAccepted() => _emit(_snapshot.copyWith(
        stage: ClientFlowStage.serverList,
        clearError: true,
      ));

  void gatewayConnecting(String serverName) => _emit(_snapshot.copyWith(
        stage: ClientFlowStage.connectingGateway,
        selectedServer: serverName,
        clearCharacter: true,
        clearError: true,
      ));

  void gatewayConnected() => _emit(_snapshot.copyWith(
        stage: ClientFlowStage.characterSelection,
        clearError: true,
      ));

  void characterListReceived() => _emit(_snapshot.copyWith(
        stage: ClientFlowStage.characterSelection,
        clearError: true,
      ));

  void characterOperationStarted({required bool creating}) => _emit(
        _snapshot.copyWith(
          stage: creating
              ? ClientFlowStage.creatingCharacter
              : ClientFlowStage.deletingCharacter,
        ),
      );

  void characterSelected(int characterId) => _emit(_snapshot.copyWith(
        stage: ClientFlowStage.characterSelection,
        selectedCharacterId: characterId,
      ));

  void characterOperationCompleted({required bool creating}) => _emit(
        _snapshot.copyWith(
          stage: ClientFlowStage.characterSelection,
          clearError: true,
        ),
      );

  void enteringGame() => _emit(
        _snapshot.copyWith(stage: ClientFlowStage.enteringGame),
      );

  void gameEntered() => _emit(
        _snapshot.copyWith(stage: ClientFlowStage.game, clearError: true),
      );

  void showAnnouncement(String message) => _emit(
        _snapshot.copyWith(announcement: message),
      );

  void fail(String message, {ClientFlowStage? returnTo}) => _emit(
        _snapshot.copyWith(
          stage: returnTo ?? _snapshot.stage,
          lastError: message,
        ),
      );

  void close() => _emit(_snapshot.copyWith(stage: ClientFlowStage.closed));
}
