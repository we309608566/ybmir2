import 'db_repo.dart';
class CharRepo { Future<List<Map<String, Object?>>> forAccount(int id) async => (await DbRepo.open()).query('characters', where: 'account_id = ?', whereArgs: [id]); }
