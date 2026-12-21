import 'dart:ui';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/presentation/original_control_router.dart';

void main() {
  group('Delphi TDWinCtl input routing', () {
    test('button captures on down and clicks only when released in its alpha area', () {
      var clicks = 0;
      final button = OriginalControl(
        id: 'button',
        left: 10,
        top: 10,
        width: 30,
        height: 20,
        isButton: true,
        wilPixelValueAt: (x, y) => x < 5 ? 0 : 255,
        onClick: (_) => clicks++,
      );
      final router = OriginalControlRouter()..addControl(button);

      expect(router.pointerDown(const Offset(25, 15)), isTrue);
      expect(button.downed, isTrue);
      expect(router.capturedControl, same(button));
      router.pointerUp(const Offset(12, 15)); // inside rectangle, transparent pixel
      expect(clicks, 0);
      expect(button.downed, isFalse);
      expect(router.capturedControl, isNull);
    });

    test('release outside the button cancels click but releases capture', () {
      var clicks = 0;
      final button = OriginalControl(
        id: 'button',
        left: 10,
        top: 10,
        width: 30,
        height: 20,
        isButton: true,
        onClick: (_) => clicks++,
      );
      final router = OriginalControlRouter()..addControl(button);
      router.pointerDown(const Offset(15, 15));
      router.pointerUp(const Offset(80, 80));
      expect(clicks, 0);
      expect(button.downed, isFalse);
      expect(router.capturedControl, isNull);
    });

    test('top-level DWinList uses forward order and children use reverse order', () {
      final hits = <String>[];
      final first = OriginalControl(
        id: 'first',
        left: 0,
        top: 0,
        width: 100,
        height: 100,
        onMouseDown: (_) => hits.add('first'),
      );
      final second = OriginalControl(
        id: 'second',
        left: 0,
        top: 0,
        width: 100,
        height: 100,
        onMouseDown: (_) => hits.add('second'),
      );
      final router = OriginalControlRouter()
        ..addControl(first)
        ..addControl(second);
      router.pointerDown(const Offset(5, 5));
      expect(hits, ['first']);

      final parent = OriginalControl(id: 'parent', left: 0, top: 0, width: 100, height: 100);
      final lower = OriginalControl(id: 'lower', left: 0, top: 0, width: 50, height: 50, onMouseDown: (_) => hits.add('lower'));
      final upper = OriginalControl(id: 'upper', left: 0, top: 0, width: 50, height: 50, onMouseDown: (_) => hits.add('upper'));
      parent.addChild(lower);
      parent.addChild(upper);
      final childRouter = OriginalControlRouter()..addControl(parent);
      childRouter.pointerDown(const Offset(5, 5));
      expect(hits.last, 'upper');
    });

    test('modal control consumes outside taps instead of falling through', () {
      var worldClicks = 0;
      final world = OriginalControl(
        id: 'world',
        left: 0,
        top: 0,
        width: 200,
        height: 200,
        onMouseDown: (_) => worldClicks++,
      );
      final modal = OriginalControl(
        id: 'modal',
        left: 20,
        top: 20,
        width: 40,
        height: 40,
      );
      final router = OriginalControlRouter()
        ..addControl(world)
        ..modalControl = modal;
      expect(router.pointerDown(const Offset(180, 180)), isTrue);
      expect(worldClicks, 0);
    });

    test('transparent pixel mask is used unless OnInRealArea overrides it', () {
      final control = OriginalControl(
        id: 'masked',
        left: 0,
        top: 0,
        width: 20,
        height: 20,
        wilPixelValueAt: (_, __) => 0,
        onInRealArea: (_) => true,
      );
      expect(control.inRange(const Offset(5, 5)), isTrue);
    });
  });
}
