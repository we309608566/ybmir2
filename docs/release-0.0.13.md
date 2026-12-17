# ybmir2 Android 0.0.13

## Included

- Native Android login-to-BiQi client with 640×480 logical canvas, WZL/WZX resource support, MAP collision, joystick and walk/run.
- Server learned-magic list decoding and source-layout CM_SPELL requests.
- Source-format NPC dialogue parsing and CM_MERCHANTDLGSELECT.
- Merchant main goods list parsing (name/submenu/price/stock) and detailed 73-byte Delphi TClientItem decoding.
- CM_USER_BUY_ITEM and CM_USER_GET_DETAIL_ITEM requests, including Delphi low/high MakeIndex packing and 6-bit string bodies.
- CM_USER_SELL_ITEM, CM_MERCHANT_QUERY_SELL_PRICE, CM_USER_REPAIR_ITEM, and CM_MERCHANT_QUERY_REPAIR_COST requests.
- Server bag snapshots kept separately from local mock inventory; sell/repair selection uses server bag MakeIndex values.
- Merchant success/failure and price events are applied; successful transactions request a fresh server bag snapshot.
- Delphi SM_STD_ITEMS standard item catalog and 13-slot SM_SEND_USE_ITEMS equipment snapshot decoding.
- World-HUD bag and equipment windows; source-mapped StdMode equip slots, consumable CM_EAT, CMDropItem, CMDropGold/SMGoldChanged, CMTakeOnItem and CMTakeOffItem operations.
- Merchant goods, detail-item, bag-item, equipment-slot, and protocol tests.
- Server door open/close/locked-door events update MAP collision state so movement reflects authoritative door state.

## Verification

- The preceding source revision passed the full Gradle unit-test suite and Android debug APK assembly.
- The 0.0.13 release workflow reruns unit tests and assembles the APK from the versioned commit.
- APK is debug-signed for sideload installation.

## Runtime requirements and remaining integration

- Place the original 10th-anniversary archives under /storage/emulated/0/mir2/data, /map, and /wav; the APK does not bundle these user-owned archives.
- To use a live server, configure /storage/emulated/0/mir2/server.cfg with the operator-provided login-gate host, port, and server selection name. No public endpoint is embedded.
- The client-side merchant transaction paths and response handling are implemented; successful acceptance, prices, and inventory results still require validation against the target server.
- Item stack quantity semantics and target-server acceptance checks for item and merchant actions, remaining authoritative skill/effect variants, and uncommon MagicFire/map-object event families remain integration work.
- Original frame offsets, artwork, and hit areas still require comparison with the actual device archives and user-side testing.