package com.mir2.android.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Parses the original Delphi SM_MERCHANTSAY body: npc-name/dialog, backslash lines, and <text/tag> links. */
public final class Mir2NpcDialogDecoder {
    public static final class Choice {
        public final String text;
        public final String tag;
        private Choice(String text, String tag) { this.text = text; this.tag = tag; }
    }

    public static final class Dialog {
        public final int npcId;
        public final String npcName;
        public final String text;
        public final List<Choice> choices;
        private Dialog(int npcId, String npcName, String text, List<Choice> choices) {
            this.npcId = npcId;
            this.npcName = npcName;
            this.text = text;
            this.choices = Collections.unmodifiableList(choices);
        }
    }

    private Mir2NpcDialogDecoder() { }

    public static Dialog decode(int npcId, String body) {
        if (npcId <= 0) throw new IllegalArgumentException("NPC ID must be positive");
        String value = body == null ? "" : body;
        int slash = value.indexOf('/');
        String name = slash < 0 ? value : value.substring(0, slash);
        String dialog = slash < 0 ? "" : value.substring(slash + 1);
        List<Choice> choices = new ArrayList<>();
        List<String> visibleLines = new ArrayList<>();
        for (String line : dialog.split("\\\\", -1)) {
            StringBuilder visible = new StringBuilder();
            int cursor = 0;
            while (cursor < line.length()) {
                int open = line.indexOf('<', cursor);
                if (open < 0) {
                    visible.append(line.substring(cursor));
                    break;
                }
                visible.append(line, cursor, open);
                int close = line.indexOf('>', open + 1);
                if (close < 0) {
                    visible.append(line.substring(open));
                    break;
                }
                String tag = line.substring(open + 1, close);
                cursor = close + 1;
                if ("C".equals(tag) || "/C".equals(tag) || tag.isEmpty()) continue;
                int linkSlash = tag.indexOf('/');
                String display = linkSlash < 0 ? tag : tag.substring(0, linkSlash);
                String link = linkSlash < 0 ? "" : tag.substring(linkSlash + 1);
                visible.append(display);
                if (!link.isEmpty()) choices.add(new Choice(display, link));
            }
            visibleLines.add(visible.toString());
        }
        StringBuilder text = new StringBuilder();
        for (String visible : visibleLines) {
            if (text.length() > 0) text.append('\n');
            text.append(visible);
        }
        return new Dialog(npcId, name, text.toString(), choices);
    }
}
