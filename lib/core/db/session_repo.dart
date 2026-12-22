import 'db_repo.dart';
class SessionRepo { Future<void> clear() async { await (await DbRepo.open()).delete('sessions'); } }
