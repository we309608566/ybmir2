import '../../../common/models.dart';

class LoginResult {
  const LoginResult({required this.ok, required this.message, this.accountId = 0});
  final bool ok;
  final int accountId;
  final String message;
}

abstract interface class IServerDataSource {
  Future<LoginResult> checkAccount(String account, String password);
  Future<List<RoleInfo>> getRoleList(int accountId);
  Future<Map<String, Object?>> loadMonsterConfig();
  Future<Map<String, Object?>> loadNpcConfig();
  Future<List<String>> listLuaScripts();
}

class MockServerDataSource implements IServerDataSource {
  @override
  Future<LoginResult> checkAccount(String account, String password) async {
    if (account == 'test' && password == '123456') {
      return const LoginResult(ok: true, accountId: 1, message: '登录成功（Mock）');
    }
    return const LoginResult(ok: false, message: '账号或密码错误');
  }

  @override
  Future<List<RoleInfo>> getRoleList(int accountId) async {
    if (accountId != 1) return const [];
    return const [RoleInfo(name: 'TestWarrior', job: 0, level: 1, hp: 100, mp: 20)];
  }

  @override
  Future<Map<String, Object?>> loadMonsterConfig() async => const {};
  @override
  Future<Map<String, Object?>> loadNpcConfig() async => const {};
  @override
  Future<List<String>> listLuaScripts() async => const [];
}
