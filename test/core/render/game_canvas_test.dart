import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/render/game_canvas.dart';
import 'package:ybmir2/core/render/render_manager.dart';

void main() {
  testWidgets('game canvas paints in the supplied logical coordinate space',
      (tester) async {
    final manager = RenderManager(const [_MarkerLayer()]);
    await tester.pumpWidget(
      Directionality(
        textDirection: TextDirection.ltr,
        child: SizedBox(
          width: 800,
          height: 450,
          child: GameCanvas(
            logicalCanvasSize: const Size(640, 360),
            renderManager: manager,
          ),
        ),
      ),
    );
    expect(find.byType(GameCanvas), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('pointer input is converted back to logical canvas coordinates',
      (tester) async {
    Offset? received;
    await tester.pumpWidget(
      MediaQuery(
        data: const MediaQueryData(
          size: Size(640, 360),
          padding: EdgeInsets.zero,
          viewPadding: EdgeInsets.zero,
        ),
        child: Directionality(
          textDirection: TextDirection.ltr,
          child: Align(
            alignment: Alignment.topLeft,
            child: SizedBox(
              width: 640,
              height: 360,
              child: GameCanvas(
                logicalCanvasSize: const Size(640, 360),
                renderManager: RenderManager(const []),
                onTap: (point) => received = point,
              ),
            ),
          ),
        ),
      ),
    );
    // Align loosens the test view's 800x600 constraints so GameCanvas
    // receives the intended 640x360 constraints instead of the root size.
    final gestureTopLeft = tester.getTopLeft(find.byType(GestureDetector));
    await tester.tapAt(gestureTopLeft + const Offset(120, 90));
    expect(received, const Offset(120, 90));
  });
}

class _MarkerLayer implements RenderLayer {
  const _MarkerLayer();

  @override
  void draw(Canvas canvas, Camera camera, Size size) {
    canvas.drawRect(
      const Rect.fromLTWH(10, 10, 20, 20),
      Paint()..color = const Color(0xffffffff),
    );
  }
}
