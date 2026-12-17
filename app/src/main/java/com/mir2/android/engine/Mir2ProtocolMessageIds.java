package com.mir2.android.engine;

/**
 * Confirmed server-to-client message identifiers used by the native RunGate
 * event adapter. Values follow the source-derived Delphi/Go protocol table.
 */
public final class Mir2ProtocolMessageIds {
    public static final int SM_MAP_DESCRIPTION = 54;
    public static final int SM_ITEM_SHOW = 610;
    public static final int SM_ITEM_HIDE = 611;

    private Mir2ProtocolMessageIds() { }
}
