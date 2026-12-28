package com.joechiboo.cardeduet;

import java.util.HashSet;
import java.util.Set;

/**
 * 由「手機上正在收音的錄音編號」推測 Duet 是否在聽。Android 不會說是哪個 App 在錄，
 * 所以只能算：按下之後才新出現的錄音，視為 Duet 的。純 Java，方便單元測試。
 */
final class MicTracker {
    /** 按下後多久還沒開始收音，就算沒成功。 */
    static final long START_TIMEOUT_MS = 15_000;
    /** Duet 說話時麥克風可能暫停；安靜超過這段時間才當作結束。 */
    static final long QUIET_MS = 30_000;
    /** 只剩聲音、沒有收音最多算這麼久；再久多半是音樂，不是 Duet。 */
    static final long SOUND_ONLY_MS = 120_000;

    private final Set<Integer> before;
    private final long startedAt;
    private boolean heard;
    private long lastHeardAt;
    private long lastMicAt;

    MicTracker(Set<Integer> recordingBefore, long now) {
        before = new HashSet<Integer>(recordingBefore);
        startedAt = now;
    }

    /** @param audioPlaying 手機上有聲音在播（Duet 可能正在回答），此時不算安靜 */
    CallState update(Set<Integer> recordingNow, boolean audioPlaying, long now) {
        boolean live = hasNew(recordingNow);
        if (live) { heard = true; lastMicAt = now; }
        if (live || (heard && audioPlaying)) lastHeardAt = now;
        if (!heard) return now - startedAt >= START_TIMEOUT_MS ? CallState.OPENED_NO_MIC : CallState.STARTING;
        boolean over = now - lastHeardAt >= QUIET_MS || now - lastMicAt >= SOUND_ONLY_MS;
        return over ? CallState.IDLE : CallState.LISTENING;
    }

    boolean hasNew(Set<Integer> recordingNow) {
        for (Integer id : recordingNow) if (!before.contains(id)) return true;
        return false;
    }
}
