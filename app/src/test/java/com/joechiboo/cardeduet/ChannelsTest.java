package com.joechiboo.cardeduet;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.Test;

public class ChannelsTest {
    @Test public void readsNameFromDuetLabel() {
        // Duet 實際的說明文字：名稱外面包著方向控制字元
        assertEquals("車載系統", Channels.nameOf("\u2068車載系統\u2069 頻道"));
        assertEquals("工作-待辦清單整理", Channels.nameOf("工作-待辦清單整理 頻道"));
        assertEquals("hermes", Channels.nameOf("hermes channel"));
    }

    @Test public void otherButtonsAreNotChannels() {
        assertNull(Channels.nameOf("頻道"));
        assertNull(Channels.nameOf("新增頻道"));
        assertNull(Channels.nameOf("關閉頻道清單"));
        assertNull(Channels.nameOf("與 Claude 交談"));
        assertNull(Channels.nameOf(null));
    }

    @Test public void tellsListButtonFromCloseButton() {
        assertTrue(Channels.isListButton(" 頻道 "));
        assertFalse(Channels.isListButton("車載系統 頻道"));
        assertFalse(Channels.isListButton("關閉頻道清單"));
        assertTrue(Channels.isCloseList("關閉頻道清單"));
        assertFalse(Channels.isCloseList("頻道"));
    }

    @Test public void storedListKeepsOrderAndDropsBlanks() {
        String stored = Channels.join(Arrays.asList("一般事務", " ", "車載系統", "一般事務"));
        assertEquals(Arrays.asList("一般事務", "車載系統"), Channels.split(stored));
        assertTrue(Channels.split("").isEmpty());
        assertTrue(Channels.split(null).isEmpty());
    }
}
