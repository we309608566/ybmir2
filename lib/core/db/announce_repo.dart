import 'db_repo.dart';
class AnnounceRepo { Future<List<Map<String, Object?>>> all() async => (await DbRepo.open()).query('announcements'); }
