package com.mir2.android.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class Mir2MerchantDialogTest {
    @Test public void parsesNpcNameTaggedLinksAndLineBreaks() {
        Mir2MerchantDialog dialog = Mir2MerchantDialog.decode(
                42, "比奇药店老板/<C>欢迎光临\\<购买药水/buy_potion> 或 <修理装备/repair>");
        assertEquals(42, dialog.npcId);
        assertEquals("比奇药店老板", dialog.npcName);
        assertEquals(2, dialog.lines.size());
        assertTrue(dialog.lines.get(0).centered);
        assertEquals("欢迎光临", dialog.lines.get(0).plainText());
        assertEquals("购买药水 或 修理装备", dialog.lines.get(1).plainText());
        assertEquals("buy_potion", dialog.lines.get(1).segments.get(0).link);
        assertEquals("repair", dialog.lines.get(1).segments.get(2).link);
    }

    @Test public void handlesPlainTextMalformedTagsAndEmptyPayload() {
        Mir2MerchantDialog plain = Mir2MerchantDialog.decode(7, "仓库管理员/请稍候");
        assertEquals("仓库管理员", plain.npcName);
        assertEquals("请稍候", plain.lines.get(0).plainText());
        Mir2MerchantDialog empty = Mir2MerchantDialog.decode(0, null);
        assertEquals("", empty.plainText());
        Mir2MerchantDialog malformed = Mir2MerchantDialog.decode(1, "NPC/文字<未闭合");
        assertEquals("文字<未闭合", malformed.lines.get(0).plainText());
    }

    @Test public void distinguishesCenteredTagsFromClickableLinks() {
        Mir2MerchantDialog dialog = Mir2MerchantDialog.decode(2, "NPC/<C>居中</C><选项/action>");
        assertTrue(dialog.lines.get(0).centered);
        assertEquals("居中选项", dialog.lines.get(0).plainText());
        boolean foundChoice = false;
        for (Mir2MerchantDialog.Segment segment : dialog.lines.get(0).segments) {
            if ("选项".equals(segment.text) && "action".equals(segment.link)) {
                foundChoice = true;
            }
        }
        assertTrue(foundChoice);
    }
}
