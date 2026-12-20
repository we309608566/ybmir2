import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/manager/permission_manager.dart';

void main() {
  group('fixed mir2 resource root', () {
    final manager = PermissionManager.instance;

    setUp(() {
      manager.gameRootPath = PermissionManager.defaultGameRootPath;
    });

    test('resolves game resources from the fixed root', () {
      expect(
        manager.resolveGamePath('Hum.wil'),
        '/storage/emulated/0/mir2/Hum.wil',
      );
      expect(
        manager.resolveGamePath('map/0.map'),
        '/storage/emulated/0/mir2/map/0.map',
      );
    });

    test('resolves server configuration under the same root', () {
      expect(
        manager.resolveGamePath('server/!setup.txt'),
        '/storage/emulated/0/mir2/server/!setup.txt',
      );
      expect(
        manager.serverRootPath,
        '/storage/emulated/0/mir2/server',
      );
    });

    test('allows absolute paths only inside the fixed root', () {
      expect(
        manager.resolveGamePath('/storage/emulated/0/mir2/server/db/chr.db'),
        '/storage/emulated/0/mir2/server/db/chr.db',
      );
      expect(
        () => manager.resolveGamePath('/sdcard/other/Hum.wil'),
        throwsArgumentError,
      );
    });

    test('rejects parent traversal outside the fixed root', () {
      expect(
        () => manager.resolveGamePath('../../Download/Hum.wil'),
        throwsArgumentError,
      );
    });
  });
}
