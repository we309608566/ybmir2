import 'dart:io';
import 'dart:typed_data';

/// Format-neutral sprite metadata emitted by a resource decoder.
class SpriteFrameData {
  const SpriteFrameData({
    required this.index,
    required this.width,
    required this.height,
    required this.originX,
    required this.originY,
    required this.rgba,
  });

  final int index;
  final int width;
  final int height;
  final int originX;
  final int originY;
  final Uint8List rgba;
}

abstract interface class DecodedSpriteLibrary {
  String get sourcePath;
  int get frameCount;
  Future<SpriteFrameData?> decodeFrame(int index);
}

/// A decoder handles one explicitly recognized resource format/version.
abstract interface class SpriteLibraryDecoder {
  String get formatId;
  Future<bool> supports(File source);
  Future<DecodedSpriteLibrary> open(File source);
}

/// Scene/render code consumes a common decoded-library interface and never
/// needs to branch on WIL/WIX header variants.
class SpriteDecoderRegistry {
  final Map<String, SpriteLibraryDecoder> _decoders = {};

  List<String> get registeredFormats => List.unmodifiable(_decoders.keys);

  void register(SpriteLibraryDecoder decoder) {
    final id = decoder.formatId.trim();
    if (id.isEmpty) throw ArgumentError.value(decoder.formatId, 'formatId');
    if (_decoders.containsKey(id)) {
      throw StateError('A decoder is already registered for $id');
    }
    _decoders[id] = decoder;
  }

  Future<DecodedSpriteLibrary> open(File source) async {
    if (!await source.exists()) {
      throw FileSystemException('Resource file does not exist', source.path);
    }
    for (final decoder in _decoders.values) {
      if (await decoder.supports(source)) return decoder.open(source);
    }
    throw UnsupportedError(
      'No registered decoder recognizes ${source.path}; '
      'registered=${registeredFormats.join(',')}',
    );
  }
}
