package com.joechiboo.cardeduet;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class MicTrackerTest {
    private static Set<Integer> ids(Integer... v) { return new HashSet<Integer>(Arrays.asList(v)); }

    @Test public void recordingFromBeforeIsNotDuet() {
        MicTracker t = new MicTracker(ids(7), 0);
        assertEquals(CallState.STARTING, t.update(ids(7), false, 1_000));
        assertEquals(CallState.OPENED_NO_MIC, t.update(ids(7), false, 15_000));
    }

    @Test public void newRecordingMeansListeningUntilQuiet() {
        MicTracker t = new MicTracker(ids(7), 0);
        assertEquals(CallState.LISTENING, t.update(ids(7, 9), false, 2_000));
        assertEquals(CallState.LISTENING, t.update(ids(7), true, 20_000));   // Duet 正在回答
        assertEquals(CallState.LISTENING, t.update(ids(7), false, 24_000));
        assertEquals(CallState.IDLE, t.update(ids(7), false, 25_000));
    }

    @Test public void endingOnThePhoneShowsWithinSeconds() {
        MicTracker t = new MicTracker(ids(), 0);
        assertEquals(CallState.LISTENING, t.update(ids(9), false, 1_000));
        assertEquals(CallState.LISTENING, t.update(ids(9), false, 60_000));  // 麥克風一直開著
        assertEquals(CallState.LISTENING, t.update(ids(), false, 64_500));   // 剛在手機上按了結束
        assertEquals(CallState.IDLE, t.update(ids(), false, 65_000));
    }

    @Test public void musicAloneDoesNotKeepItListening() {
        MicTracker t = new MicTracker(ids(), 0);
        t.update(ids(9), false, 0);
        assertEquals(CallState.LISTENING, t.update(ids(), true, 119_000));
        assertEquals(CallState.IDLE, t.update(ids(), true, 120_000));
    }

    @Test public void eachStateOffersAtMostOneButton() {
        for (CallState s : CallState.values()) assertFalse(s.name(), s.showsPlay() && s.showsStop());
        assertTrue(CallState.BLOCKED.showsPlay());
        assertTrue(CallState.LISTENING.showsStop());
    }
}
