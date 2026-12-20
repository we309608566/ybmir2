/// Network scheduling classes. Earlier entries are always consumed first.
enum PacketPriority {
  high,
  normal,
  low,
}

/// Maps known MIR2 server message identifiers to the requested queue class.
/// Unknown messages are kept at normal priority rather than silently dropped.
PacketPriority priorityForPacketId(int packetId) {
  if (packetId == 50 ||
      (packetId >= 2000 && packetId <= 2004) ||
      (packetId >= 500 && packetId <= 533) ||
      packetId == 1106 ||
      packetId == 52 ||
      packetId == 53 ||
      packetId == 54 ||
      packetId == 82) {
    return PacketPriority.high;
  }
  if (packetId == 100 ||
      packetId == 101 ||
      packetId == 102 ||
      packetId == 103 ||
      packetId == 104) {
    return PacketPriority.low;
  }
  return PacketPriority.normal;
}
