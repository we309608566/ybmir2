package com.mir2.android.engine;

import java.io.IOException;
import java.util.List;

/** Session-facing gate contract independent of the local server implementation. */
public interface Mir2SessionBackend {
    Mir2SessionResponse exchange(int messageId, String body);
    Mir2SessionResponse exchange(int messageId, int recog, String body);
    void reconnectAfterServerSelect();
    int certification();
    void setSpawn(int x, int y);
    Mir2SessionResponse runLogin(String raw);
    Mir2SessionResponse[] acknowledgeLoginNotice();
    /** Receives unsolicited server messages on a worker thread; local backends have no event stream. */
    default List<Mir2SessionResponse> pollServerEvents(int timeoutMs) throws IOException {
        if (timeoutMs < 1 || timeoutMs > 60000) {
            throw new IllegalArgumentException("event poll timeout must be in 1..60000 ms");
        }
        return java.util.Collections.emptyList();
    }
    Mir2SessionResponse move(int direction, boolean run, Mir2MapCollision collision) throws IOException;
    /** Original Delphi movement layout: Recog=MakeLong(destination X, destination Y), Tag=direction. */
    default Mir2SessionResponse move(int direction, boolean run, int targetX, int targetY,
                                     Mir2MapCollision collision) throws IOException {
        return move(direction, run, collision);
    }
    /** Sends a basic attack action; unsupported backends return null. */
    default Mir2SessionResponse attack(int messageId, int direction) throws IOException { return null; }
    /** Original Delphi CM_HIT layout: Recog=MakeLong(player X, player Y), Tag=direction. */
    default Mir2SessionResponse attack(int messageId, int tileX, int tileY, int direction)
            throws IOException {
        return attack(messageId, direction);
    }
    /** Sends Delphi CM_PICKUP; the server selects the eligible nearby ground drop. */
    /** Requests an authoritative full bag snapshot from the server. */
    default void queryBagItems() throws IOException {
        throw new UnsupportedOperationException("bag synchronization is not supported by this backend");
    }
    /** Equips a server bag item into the Delphi equipment slot. */
    default void takeOnItem(int makeIndex, int slot) throws IOException {
        throw new UnsupportedOperationException("equipment changes are not supported by this backend");
    }
    /** Unequips the Delphi equipment slot. */
    default void takeOffItem(int slot) throws IOException {
        throw new UnsupportedOperationException("equipment changes are not supported by this backend");
    }
    /** Uses a bag item through Delphi CMEAT. */
    default void useItem(int makeIndex) throws IOException {
        throw new UnsupportedOperationException("item use is not supported by this backend");
    }
    /** Drops a quantity from the server-owned bag item. */
    default void dropItem(int makeIndex, int quantity) throws IOException {
        throw new UnsupportedOperationException("item drop is not supported by this backend");
    }
    /** Drops an amount of server-owned gold through Delphi CMDROPGOLD. */
    default void dropGold(int amount) throws IOException {
        throw new UnsupportedOperationException("gold drop is not supported by this backend");
    }
    default void openDoor(int doorId, int tileX, int tileY) throws IOException {
        throw new UnsupportedOperationException("door interaction is not supported by this backend");
    }
    default void pickup() throws IOException {
        throw new UnsupportedOperationException("ground-item pickup is not supported by this backend");
    }

    /** Sends Delphi CM_SPELL: Param=magic ID, Tag=target X, Series=target Y. */
    default void castSpell(int magicId, int targetX, int targetY) throws IOException {
        throw new UnsupportedOperationException("spell casting is not supported by this backend");
    }
    /** Sends Delphi CM_CLICKNPC with the server-owned NPC object ID. */
    default void clickNpc(int npcId) throws IOException {
        throw new UnsupportedOperationException("NPC interaction is not supported by this backend");
    }

    /** Sends a Delphi CMMerchantDlgSelect link tag for the currently opened NPC. */
    default void selectMerchantDialog(int npcId, String tag) throws IOException {
        throw new UnsupportedOperationException("merchant dialog selection is not supported by this backend");
    }

    default void queryMerchantSellPrice(int makeIndex) throws IOException {
        throw new UnsupportedOperationException("merchant sell-price query is not supported by this backend");
    }
    default void sellMerchantItem(int makeIndex) throws IOException {
        throw new UnsupportedOperationException("merchant item selling is not supported by this backend");
    }
    default void buyMerchantItem(int npcId, int makeIndex, String itemName) throws IOException {
        throw new UnsupportedOperationException("merchant item buying is not supported by this backend");
    }
    default void getMerchantDetailItems(int npcId, int offset, String menuName) throws IOException {
        throw new UnsupportedOperationException("merchant detail list is not supported by this backend");
    }
    default void queryMerchantRepairCost(int makeIndex) throws IOException {
        throw new UnsupportedOperationException("merchant repair-cost query is not supported by this backend");
    }
    default void repairMerchantItem(int makeIndex) throws IOException {
        throw new UnsupportedOperationException("merchant item repair is not supported by this backend");
    }
    /** True when the backend can submit the original fixed-layout registration payload. */
    default boolean supportsRegistrationProfile() { return false; }
    /** Sends CM_ADDNEWUSER with the original TUserEntry + TUserEntryAdd buffers. */
    default Mir2SessionResponse registerAccountProfile(String[] fields) {
        throw new UnsupportedOperationException("original registration payload is not supported");
    }
    void storeRegistrationProfile(String account, String[] fields);
    String[] registrationProfile(String account);
    List<String> trace();
}
