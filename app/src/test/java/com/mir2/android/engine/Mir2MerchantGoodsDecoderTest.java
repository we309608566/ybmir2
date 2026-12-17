package com.mir2.android.engine;

import static org.junit.Assert.assertEquals;

import java.util.List;
import org.junit.Test;

public class Mir2MerchantGoodsDecoderTest {
    @Test public void decodesNameSubmenuPriceAndStockGroups() {
        List<Mir2MerchantGoodsDecoder.Good> goods = Mir2MerchantGoodsDecoder.decode(
                "红药水/1/50/20\u002f蓝药水/2/100/8");
        assertEquals(2, goods.size());
        assertEquals("红药水", goods.get(0).name);
        assertEquals(1, goods.get(0).subMenu);
        assertEquals(50, goods.get(0).price);
        assertEquals(20, goods.get(0).stock);
        assertEquals("蓝药水", goods.get(1).name);
        assertEquals(2, goods.get(1).subMenu);
        assertEquals(100, goods.get(1).price);
        assertEquals(8, goods.get(1).stock);
    }

    @Test public void stopsAtEmptyTerminatorAndHandlesMalformedNumbersLikeAtoi() {
        List<Mir2MerchantGoodsDecoder.Good> goods = Mir2MerchantGoodsDecoder.decode(
                "药水/x/未知/5////");
        assertEquals(1, goods.size());
        assertEquals(0, goods.get(0).subMenu);
        assertEquals(0, goods.get(0).price);
        assertEquals(5, goods.get(0).stock);
        assertEquals(0, Mir2MerchantGoodsDecoder.decode(null).size());
    }
}
