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
    public static final int SM_RUN = 13;
    public static final int SM_ALIVE = 27;
    public static final int SM_STRUCK = 31;
    public static final int SM_DEATH = 32;
    public static final int SM_SKELETON = 33;
    public static final int SM_NOW_DEATH = 34;
    public static final int SM_ABILITY = 52;
    public static final int SM_HEALTH_SPELL_CHANGED = 53;
    public static final int SM_MAP_DESCRIPTION = 54;
    public static final int SM_DIG_UP = 20;
    public static final int SM_MAGIC_FIRE = 638;
    public static final int SM_ITEM_SHOW = 610;
    public static final int SM_ITEM_HIDE = 611;
    public static final int SM_SHOW_EVENT = 804;
    public static final int SM_CHANGE_FACE = 1104;
    public static final int SM_HORSE_RUN = 5010;

    /** Messages whose Delphi client handlers decode the body as packed binary records. */
    public static boolean hasBinaryBody(int ident) {
        switch (ident) {
            case SM_RUSH:
            case SM_RUSH_KUNG:
            case SM_BACKSTEP:
            case SM_TURN:
            case SM_WALK:
            case SM_RUN:
            case SM_ALIVE:
            case SM_ABILITY:
            case SM_STRUCK:
            case SM_DEATH:
            case SM_SKELETON:
            case SM_NOW_DEATH:
            case SM_DIG_UP:
            case SM_MAGIC_FIRE:
            case SM_SHOW_EVENT:
            case SM_CHANGE_FACE:
            case SM_HORSE_RUN:
                return true;
            default:
                return false;
        }
    }

    private Mir2ProtocolMessageIds() { }
}
