package com.mir2.android.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Parsed Delphi SMMerchantSay payload: NPC name followed by tagged, backslash-separated lines. */
public final class Mir2MerchantDialog {
    public static final class Segment {
        public final String text;
        /** Empty for ordinary text; otherwise the server-provided link/action value. */
        public final String link;
        Segment(String text, String link) { this.text = text; this.link = link; }
    }
    public static final class Line {
        public final List<Segment> segments;
        public final boolean centered;
        Line(List<Segment> segments, boolean centered) {
            this.segments = Collections.unmodifiableList(segments);
            this.centered = centered;
        }
        public String plainText() {
            StringBuilder out = new StringBuilder();
            for (Segment segment : segments) out.append(segment.text);
            return out.toString();
        }
    }

    public final int npcId;
    public final String npcName;
    public final List<Line> lines;

    private Mir2MerchantDialog(int npcId, String npcName, List<Line> lines) {
        this.npcId = npcId;
        this.npcName = npcName;
        this.lines = Collections.unmodifiableList(lines);
    }

    public String plainText() {
        StringBuilder out = new StringBuilder(npcName == null ? "" : npcName);
        for (Line line : lines) {
            if (out.length() > 0) out.append('\n');
            out.append(line.plainText());
        }
        return out.toString();
    }

    public static Mir2MerchantDialog decode(int npcId, String payload) {
        if (npcId < 0) throw new IllegalArgumentException("NPC ID cannot be negative");
        String value = payload == null ? "" : payload;
        int slash = value.indexOf('/');
        String name = slash < 0 ? value : value.substring(0, slash);
        String body = slash < 0 ? "" : value.substring(slash + 1);
        List<Line> lines = new ArrayList<>();
        if (!body.isEmpty()) {
            for (String rawLine : body.split("\\\\", -1)) {
                List<Segment> segments = new ArrayList<>();
                boolean centered = false;
                int cursor = 0;
                while (cursor < rawLine.length()) {
                    int open = rawLine.indexOf('<', cursor);
                    if (open < 0) {
                        if (cursor < rawLine.length()) segments.add(new Segment(rawLine.substring(cursor), ""));
                        break;
                    }
                    if (open > cursor) segments.add(new Segment(rawLine.substring(cursor, open), ""));
                    int close = rawLine.indexOf('>', open + 1);
                    if (close < 0) {
                        segments.add(new Segment(rawLine.substring(open), ""));
                        break;
                    }
                    String tag = rawLine.substring(open + 1, close);
                    cursor = close + 1;
                    if ("C".equals(tag)) { centered = true; continue; }
                    if ("/C".equals(tag) || tag.isEmpty()) continue;
                    int separator = tag.indexOf('/');
                    String text = separator < 0 ? tag : tag.substring(0, separator);
                    String link = separator < 0 ? "" : tag.substring(separator + 1);
                    segments.add(new Segment(text, link));
                }
                lines.add(new Line(segments, centered));
            }
        }
        return new Mir2MerchantDialog(npcId, name, lines);
    }
}
