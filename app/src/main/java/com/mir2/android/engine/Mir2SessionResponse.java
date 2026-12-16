package com.mir2.android.engine;

/** Immutable session-level representation of a decoded MIR2 server message. */
public final class Mir2SessionResponse {
    public final int ident;
    public final int recog;
    public final int param;
    public final int tag;
    public final int series;
    public final String body;

    public Mir2SessionResponse(int ident, int recog, int param, int tag, int series, String body) {
        this.ident = ident;
        this.recog = recog;
        this.param = param;
        this.tag = tag;
        this.series = series;
        this.body = body == null ? "" : body;
    }
}
