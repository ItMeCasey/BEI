package com.itmecasey.bei.net;

import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** The give request's stack block is capped, and anything unusable reads as "no data" so the plain item is given. */
class StackDataTest {
    @Test
    void emptyBlockIsNoData() {
        assertNull(StackData.decode(new byte[0], null));
        assertNull(StackData.decode(null, null));
    }

    @Test
    void oversizedBlockIsRefusedBeforeAnythingIsRead() {
        assertNull(StackData.decode(new byte[StackData.MAX_BYTES + 1], null));
    }
}
