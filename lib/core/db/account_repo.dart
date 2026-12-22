import 'db_repo.dart';
class AccountRepo { Future<int?> count() async => (await (await DbRepo.open()).rawQuery('SELECT COUNT(*) AS c FROM accounts')).first['c'] as int?; }
