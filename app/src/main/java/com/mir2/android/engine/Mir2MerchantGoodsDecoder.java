package com.mir2.android.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Parses Delphi ClientGetSendGoodsList text: name/submenu/price/stock groups. */
public final class Mir2MerchantGoodsDecoder {
    public static final class Good {
        public final String name;
        public final int subMenu;
        public final int price;
        public final int stock;

        private Good(String name, int subMenu, int price, int stock) {
            this.name = name;
            this.subMenu = subMenu;
            this.price = price;
            this.stock = stock;
        }
    }

    private Mir2MerchantGoodsDecoder() { }

    public static List<Good> decode(String body) {
        if (body == null || body.isEmpty()) return Collections.emptyList();
        String[] fields = body.split("/", -1);
        List<Good> result = new ArrayList<>();
        for (int i = 0; i + 3 < fields.length; i += 4) {
            String name = fields[i];
            String submenu = fields[i + 1];
            String price = fields[i + 2];
            String stock = fields[i + 3];
            if (name.isEmpty() || price.isEmpty() || stock.isEmpty()) break;
            result.add(new Good(name, parseNumber(submenu), parseNumber(price), parseNumber(stock)));
        }
        return Collections.unmodifiableList(result);
    }

    private static int parseNumber(String value) {
        try { return Integer.parseInt(value); }
        catch (NumberFormatException ignored) { return 0; }
    }
}
