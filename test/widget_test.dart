import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/bootstrap.dart';

void main() {
  test('resource root is fixed for batch A', () {
    expect(Bootstrap.root, '/storage/emulated/0/mir2/');
  });
}
