import 'dart:io';
import 'package:flutter_test/flutter_test.dart';
import 'package:vector_math/vector_math_64.dart';

import 'package:ybmir2/bootstrap/game_boot_orchestrator.dart';
import 'package:ybmir2/bootstrap/build_config.dart';
import 'package:ybmir2/debug/debug_switch.dart';
import 'package:ybmir2/debug/leak_long_run_checker.dart';
import 'package:ybmir2/resource/resource_manager.dart';
import 'package:ybmir2/manager/permission_manager.dart';
import 'package:ybmir2/world/actor.dart';
import 'package:ybmir2/world/space_hash_grid.dart';

class _TestActor extends Actor {
  _TestActor(int id, Vector2 position)
      : super(actorId: id, worldPos: position);
}

void main() {
  group('Phase 10 stability diagnostics', () {
    test('boot orchestrator respects strict subsystem order', () async {
      final order = <String>[];
      final orchestrator = GameBootOrchestrator(
        requestPermission: () async { order.add('permission'); return true; },
        validateDirectory: () async { order.add('directory'); return true; },
        initializeResources: () async { order.add('resource-init'); },
        preloadResources: () async { order.add('resource-preload'); },
        initializeInput: () async { order.add('input'); },
        initializeWorld: () async { order.add('world'); },
        initializeNetwork: () async { order.add('network'); },
        initializeRender: () async { order.add('render'); },
        initializeScripts: () async { order.add('scripts'); },
        enterScene: () async { order.add('scene'); },
      );

      final result = await orchestrator.boot();
      expect(result.success, isTrue);
      expect(order, <String>[
        'permission', 'directory', 'resource-init', 'resource-preload',
        'input', 'world', 'network', 'render', 'scripts', 'scene',
      ]);
    });

    test('resource search finds files in approved subfolders and ignores root', () async {
      final root = await Directory.systemTemp.createTemp('ybmir2-resource-search-');
      final manager = PermissionManager.instance;
      final previousRoot = manager.gameRootPath;
      manager.gameRootPath = root.path;
      try {
        await Directory('${root.path}/data/nested').create(recursive: true);
        await Directory('${root.path}/map').create();
        await Directory('${root.path}/wav').create();
        await Directory('${root.path}/server/scripts').create(recursive: true);
        await File('${root.path}/Hum.wil').writeAsString('root-must-not-match');
        await File('${root.path}/data/nested/Hum.wil').writeAsString('data-match');
        await File('${root.path}/map/001.map').writeAsString('map-match');
        await File('${root.path}/wav/login.wav').writeAsString('wav-match');
        await File('${root.path}/server/scripts/login.lua').writeAsString('script-match');

        expect(
          await manager.findResourceFile('Hum.wil',
              searchDirectories: const <String>['data', 'server']),
          '${root.path}/data/nested/Hum.wil',
        );
        expect(
          await manager.findResourceFile('001.map',
              searchDirectories: const <String>['map']),
          '${root.path}/map/001.map',
        );
        expect(
          await manager.findResourceFile('login.wav',
              searchDirectories: const <String>['wav']),
          '${root.path}/wav/login.wav',
        );
        expect(
          await manager.findResourceFile('login.lua',
              searchDirectories: const <String>['server', 'data']),
          '${root.path}/server/scripts/login.lua',
        );
        expect(
          await manager.findResourceFile('root-only.wil',
              searchDirectories: const <String>['data', 'map', 'server']),
          isNull,
        );
      } finally {
        manager.gameRootPath = previousRoot;
        await root.delete(recursive: true);
      }
    });

    test('spatial hash add, move and remove preserve bidirectional index', () {
      final grid = SpaceHashGrid();
      final actor = _TestActor(1, Vector2(10, 10));

      grid.insertActor(actor);
      expect(grid.actorCount, 1);
      expect(grid.debugIntegrityErrors(), isEmpty);

      actor.worldPos.setValues(130, 10);
      grid.updateActorPosition(actor);
      expect(grid.debugIntegrityErrors(), isEmpty);

      grid.removeActor(actor);
      expect(grid.actorCount, 0);
      expect(grid.debugIntegrityErrors(), isEmpty);
    });

    test('long-run checker reports queue buildup and unhealthy isolates', () {
      final grid = SpaceHashGrid();
      final checker = LeakLongRunChecker(
        spaceGrid: grid,
        resources: ResourceManager(),
        networkQueueLength: () => 1600,
        isolateProbes: <String, IsolateHealthProbe>{
          'network': () => false,
        },
      );

      final report = checker.checkNow();
      expect(report.ok, isFalse);
      expect(report.warnings, anyElement(contains('网络队列堆积')));
      expect(report.warnings, anyElement(contains('Isolate 不健康')));
      checker.dispose();
    });

    test('build config keeps release policy centralized', () {
      BuildConfig.instance.initialize();
      expect(BuildConfig.instance.isDebug ||
          BuildConfig.instance.isProfile ||
          BuildConfig.instance.isRelease, isTrue);
      expect(DebugSwitch.instance.enableDebugPanel,
          !BuildConfig.instance.isRelease);
    });
  });
}
