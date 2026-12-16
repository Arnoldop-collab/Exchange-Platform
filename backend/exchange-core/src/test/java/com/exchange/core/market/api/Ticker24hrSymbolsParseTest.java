package com.exchange.core.market.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.common.api.BusinessException;
import java.util.List;
import org.junit.jupiter.api.Test;

class Ticker24hrSymbolsParseTest {

    @Test
    void parsesBinanceStyleJsonArray() {
        List<String> symbols =
                MarketDataController.parseSymbolsJson("[\"BTCUSDT\",\"ETHUSDT\"]");
        assertEquals(List.of("BTCUSDT", "ETHUSDT"), symbols);
    }

    @Test
    void allowsUnquotedTokens() {
        assertEquals(List.of("BTCUSDT"), MarketDataController.parseSymbolsJson("[BTCUSDT]"));
    }

    @Test
    void emptyArray() {
        assertTrue(MarketDataController.parseSymbolsJson("[]").isEmpty());
    }

    @Test
    void rejectsNonArray() {
        assertThrows(BusinessException.class, () -> MarketDataController.parseSymbolsJson("BTCUSDT"));
    }
}
