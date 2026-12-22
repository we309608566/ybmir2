class LruCache<K, V> {
  LruCache(this.maxCount) : assert(maxCount > 0);
  final int maxCount;
  final Map<K, V> _store = {};
  final List<K> _access = [];
  V? get(K key) { final value = _store[key]; if (value == null) return null; _access.remove(key); _access.add(key); return value; }
  void put(K key, V value) { _store.remove(key); _access.remove(key); _store[key] = value; _access.add(key); while (_store.length > maxCount) { _store.remove(_access.removeAt(0)); } }
  void remove(K key) { _store.remove(key); _access.remove(key); }
  void clear() { _store.clear(); _access.clear(); }
  int get size => _store.length;
}
