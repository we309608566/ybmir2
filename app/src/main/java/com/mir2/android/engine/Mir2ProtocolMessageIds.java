package com.mir2.android.engine;

/**
 * Confirmed server-to-client message identifiers used by the native RunGate
 * event adapter. Values follow the source-derived Delphi/Go protocol table.
 */
public final class Mir2ProtocolMessageIds {
    public static final int SM_RUSH = 6;
    public static final int SM_RUSH_KUNG = 7;
    public static final int SM_BACKSTEP = 9;
    public static final int SM_TURN = 10;
    public static final int SM_WALK = 11;
    public static final int SM_SIT_DOWN = 12;
    public static final int SM_RUN = 13;
    public static final int SM_HIT = 14;
    public static final int SM_HEAVY_HIT = 15;
    public static final int SM_BIG_HIT = 16;
    public static final int SM_SPELL = 17;
    public static final int SM_POWER_HIT = 18;
    public static final int SM_LONG_HIT = 19;
    public static final int SM_DIG_DOWN = 21;
    public static final int SM_FLY_AXE = 22;
    public static final int SM_LIGHTING = 23;
    public static final int SM_WIDE_HIT = 24;
    public static final int SM_CRUSH_HIT = 25;
    public static final int SM_TWIN_HIT = 26;
    public static final int SM_MOVE_FAIL = 28;
    public static final int SM_HIDE = 29;
    public static final int SM_DISAPPEAR = 30;
    public static final int SM_ALIVE = 27;
    public static final int SM_STRUCK = 31;
    public static final int SM_DEATH = 32;
    public static final int SM_SKELETON = 33;
    public static final int SM_NOW_DEATH = 34;
    public static final int SM_ABILITY = 52;
    public static final int SM_ADD_ITEM = 200;
    public static final int SM_BAG_ITEMS = 201;
    public static final int SM_DEL_ITEM = 202;
    public static final int SM_UPDATE_ITEM = 203;
    public static final int SM_SEND_USE_ITEMS = 621;
    public static final int SM_DEL_ITEMS = 709;
    public static final int SM_STD_ITEMS = 715;
    public static final int SM_SEND_MY_MAGIC = 211;
    public static final int SM_HEALTH_SPELL_CHANGED = 53;
    public static final int SM_MAP_DESCRIPTION = 54;
    public static final int SM_FEATURE_CHANGED = 41;
    public static final int SM_USERNAME = 42;
    public static final int SM_DIG_UP = 20;
    public static final int SM_MAGIC_FIRE = 638;
    public static final int SM_MAGIC_FIRE_FAIL = 639;
    public static final int CM_MERCHANT_QUERY_SELL_PRICE = 1012;
    public static final int CM_USER_SELL_ITEM = 1013;
    public static final int CM_USER_BUY_ITEM = 1014;
    public static final int CM_USER_GET_DETAIL_ITEM = 1015;
    public static final int CM_USER_REPAIR_ITEM = 1023;
    public static final int CM_MERCHANT_QUERY_REPAIR_COST = 1024;
    public static final int CM_MERCHANT_DIALOG_SELECT = 1011;
    public static final int SM_SEND_GOODS_LIST = 645;
    public static final int SM_SEND_USER_SELL = 646;
    public static final int SM_SEND_BUY_PRICE = 647;
    public static final int SM_USER_SELL_ITEM_OK = 648;
    public static final int SM_USER_SELL_ITEM_FAIL = 649;
    public static final int SM_BUY_ITEM_SUCCESS = 650;
    public static final int SM_BUY_ITEM_FAIL = 651;
    public static final int SM_SEND_DETAIL_GOODS_LIST = 652;
    public static final int SM_SEND_USER_REPAIR = 668;
    public static final int SM_USER_REPAIR_ITEM_OK = 669;
    public static final int SM_USER_REPAIR_ITEM_FAIL = 670;
    public static final int SM_SEND_REPAIR_COST = 671;
    public static final int SM_SEND_GOODS_LIST = 645;
    public static final int SM_SEND_USER_SELL = 646;
    public static final int SM_SEND_BUY_PRICE = 647;
    public static final int SM_USER_SELL_ITEM_OK = 648;
    public static final int SM_USER_SELL_ITEM_FAIL = 649;
    public static final int SM_BUY_ITEM_SUCCESS = 650;
    public static final int SM_BUY_ITEM_FAIL = 651;
    public static final int SM_SEND_DETAIL_GOODS_LIST = 652;
    public static final int SM_USER_REPAIR_ITEM_OK = 669;
    public static final int SM_USER_REPAIR_ITEM_FAIL = 670;
    public static final int SM_SEND_REPAIR_COST = 671;
    public static final int SM_MERCHANT_SAY = 643;
    public static final int SM_MERCHANT_DIALOG_CLOSE = 644;
    public static final int SM_SPACE_MOVE_HIDE = 800;
    public static final int SM_SPACE_MOVE_SHOW = 801;
    public static final int SM_GHOST = 803;
    public static final int SM_SPACE_MOVE_HIDE_2 = 806;
    public static final int SM_SPACE_MOVE_SHOW_2 = 807;
    public static final int SM_ITEM_SHOW = 610;
    public static final int SM_ITEM_HIDE = 611;
    public static final int SM_CLEAR_OBJECTS = 633;
    public static final int SM_SHOW_EVENT = 804;
    public static final int SM_HIDE_EVENT = 805;
    public static final int SM_CHANGE_FACE = 1104;
    public static final int SM_HORSE_RUN = 5010;

    /** Source-confirmed Delphi messages that invoke an actor's attack action handler. */
    public static boolean isActorAttackAction(int ident) {
        switch (ident) {
            case SM_HIT:
            case SM_HEAVY_HIT:
            case SM_BIG_HIT:
            case SM_POWER_HIT:
            case SM_LONG_HIT:
            case SM_WIDE_HIT:
            case SM_CRUSH_HIT:
            case SM_TWIN_HIT:
            case SM_FLY_AXE:
            case SM_LIGHTING:
                return true;
            default:
                return false;
        }
    }

    /** Messages whose Delphi client handlers decode the body as packed binary records. */
    public static boolean hasBinaryBody(int ident) {
        switch (ident) {
            case SM_RUSH:
            case SM_RUSH_KUNG:
            case SM_BACKSTEP:
            case SM_TURN:
            case SM_WALK:
            case SM_SIT_DOWN:
            case SM_RUN:
            case SM_HIT:
            case SM_HEAVY_HIT:
            case SM_BIG_HIT:
            case SM_POWER_HIT:
            case SM_LONG_HIT:
            case SM_DIG_DOWN:
            case SM_FLY_AXE:
            case SM_LIGHTING:
            case SM_WIDE_HIT:
            case SM_CRUSH_HIT:
            case SM_TWIN_HIT:
            case SM_MOVE_FAIL:
            case SM_ALIVE:
            case SM_ADD_ITEM:
            case SM_BAG_ITEMS:
            case SM_DEL_ITEM:
            case SM_UPDATE_ITEM:
            case SM_SEND_USE_ITEMS:
            case SM_DEL_ITEMS:
            case SM_STD_ITEMS:
            case SM_SEND_MY_MAGIC:
            case SM_ABILITY:
            case SM_STRUCK:
            case SM_DEATH:
            case SM_SKELETON:
            case SM_NOW_DEATH:
            case SM_DIG_UP:
            case SM_MAGIC_FIRE:
            case SM_SHOW_EVENT:
            case SM_SPACE_MOVE_SHOW:
            case SM_SPACE_MOVE_SHOW_2:
            case SM_CHANGE_FACE:
            case SM_HORSE_RUN:
                return true;
            default:
                return false;
        }
    }

    private Mir2ProtocolMessageIds() { }
}
