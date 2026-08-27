package com.myagent.myagent.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmojiAssetStoreTest {
    @Test
    void readsBundledEmojiByCentralDirectoryEntry() {
        String warning = EmojiImageNode.resourceName("⚠️");

        assertTrue(EmojiAssetStore.contains(warning));
        byte[] png = EmojiAssetStore.read(warning);

        assertNotNull(png);
        assertTrue(png.length > 8);
        assertArrayEquals(new byte[]{(byte) 0x89, 'P', 'N', 'G'},
                new byte[]{png[0], png[1], png[2], png[3]});
    }

    @Test
    void reportsMissingEmojiWithoutScanningFallback() {
        assertFalse(EmojiAssetStore.contains("emoji_u10ffff.png"));
        assertNull(EmojiAssetStore.read("emoji_u10ffff.png"));
    }
}
