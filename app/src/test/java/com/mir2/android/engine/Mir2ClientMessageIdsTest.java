package com.mir2.android.engine;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class Mir2ClientMessageIdsTest {
    @Test public void usesSourceConfirmedDelphiClientCommandIdentifiers() {
        assertEquals(81, Mir2LocalProtocolServer.CM_QUERY_BAG_ITEMS);
        assertEquals(1001, Mir2LocalProtocolServer.CM_PICKUP);
        assertEquals(1002, Mir2LocalProtocolServer.CM_OPEN_DOOR);
        assertEquals(1003, Mir2LocalProtocolServer.CM_TAKE_ON_ITEM);
        assertEquals(1004, Mir2LocalProtocolServer.CM_TAKE_OFF_ITEM);
        assertEquals(1000, Mir2LocalProtocolServer.CM_DROP_ITEM);
        assertEquals(1006, Mir2LocalProtocolServer.CM_EAT);
        assertEquals(1007, Mir2LocalProtocolServer.CM_BUTCH);
        assertEquals(1016, Mir2LocalProtocolServer.CM_DROP_GOLD);
        assertEquals(653, Mir2ProtocolMessageIds.SM_GOLD_CHANGED);
        assertEquals(1010, Mir2LocalProtocolServer.CM_CLICK_NPC);
        assertEquals(1011, Mir2LocalProtocolServer.CM_MERCHANT_DIALOG_SELECT);
        assertEquals(1012, Mir2ProtocolMessageIds.CM_MERCHANT_QUERY_SELL_PRICE);
        assertEquals(1013, Mir2ProtocolMessageIds.CM_USER_SELL_ITEM);
        assertEquals(1014, Mir2ProtocolMessageIds.CM_USER_BUY_ITEM);
        assertEquals(1015, Mir2ProtocolMessageIds.CM_USER_GET_DETAIL_ITEM);
        assertEquals(1023, Mir2ProtocolMessageIds.CM_USER_REPAIR_ITEM);
        assertEquals(1024, Mir2ProtocolMessageIds.CM_MERCHANT_QUERY_REPAIR_COST);
        assertEquals(3017, Mir2LocalProtocolServer.CM_SPELL);
        assertEquals(200, Mir2ProtocolMessageIds.SM_ADD_ITEM);
        assertEquals(201, Mir2ProtocolMessageIds.SM_BAG_ITEMS);
        assertEquals(202, Mir2ProtocolMessageIds.SM_DEL_ITEM);
        assertEquals(203, Mir2ProtocolMessageIds.SM_UPDATE_ITEM);
        assertEquals(715, Mir2ProtocolMessageIds.SM_STD_ITEMS);
    }
}
