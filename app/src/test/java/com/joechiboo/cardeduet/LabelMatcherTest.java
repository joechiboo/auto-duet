package com.joechiboo.cardeduet;

import static org.junit.Assert.*;
import org.junit.Test;

public class LabelMatcherTest {
    @Test public void picksLiveVoiceNotRecording() {
        assertTrue(LabelMatcher.talkScore("Talk with Claude", "") > 0);
        assertTrue(LabelMatcher.talkScore(" 與 Claude  對話 ", "") > 0);
        assertEquals(0, LabelMatcher.talkScore("Record a voice message", ""));
        assertEquals(0, LabelMatcher.talkScore("錄製語音訊息", ""));
        assertEquals(0, LabelMatcher.talkScore("End voice call", ""));
        assertEquals(0, LabelMatcher.talkScore("語音通話紀錄", ""));
        assertEquals(0, LabelMatcher.talkScore("Voice settings", ""));
        assertEquals(0, LabelMatcher.talkScore(null, ""));
    }

    @Test public void customLabelReplacesGuessing() {
        assertEquals(0, LabelMatcher.talkScore("Talk with Claude", "開講"));
        assertTrue(LabelMatcher.talkScore("開講", "開講") > LabelMatcher.talkScore("開講吧", "開講"));
    }

    @Test public void endOnlyMatchesShortWordsExactly() {
        assertTrue(LabelMatcher.isEnd("End"));
        assertTrue(LabelMatcher.isEnd("結束通話"));
        assertFalse(LabelMatcher.isEnd("Send"));
        assertFalse(LabelMatcher.isEnd("Weekend plan"));
        assertFalse(LabelMatcher.isEnd("結束日期"));
    }
}
