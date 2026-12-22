import 'db_repo.dart';
class ServerRepo { Future<List<Map<String, Object?>>> all() async => (await DbRepo.open()).query('servers'); }
