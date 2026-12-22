import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/bootstrap.dart';
void main() { test('batch A resource root is fixed', () { expect(Bootstrap.root, '/storage/emulated/0/mir2/'); }); }
