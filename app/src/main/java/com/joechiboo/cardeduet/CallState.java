package com.joechiboo.cardeduet;

/** 車機畫面上會出現的狀態，以及各狀態要顯示的字。純 Java，方便單元測試。 */
enum CallState {
    IDLE("和 Duet 說話", "按播放鍵開始"),
    PRESS_AGAIN("和 Duet 說話", "請再按一次播放鍵"),
    STARTING("正在開啟 Duet", "請稍候"),
    LISTENING("Duet 正在聽", "請直接說話，按停止鍵結束"),
    OPENED_NO_MIC("Duet 已開啟，但沒有開始收音", "停車後請看手機畫面"),
    NEEDS_UNLOCK("手機鎖著", "停車後解鎖手機再試"),
    BLOCKED("手機不允許開啟畫面", "停車後在手機開啟「車上 Duet」完成設定"),
    FAILED("沒能開啟 Duet", "停車後在手機開啟「車上 Duet」檢查"),
    ENDING("正在結束", "請稍候"),
    MAYBE_STILL_LISTENING("Duet 可能還在聽", "停車後請在手機上結束語音");

    final String title;
    final String detail;

    CallState(String title, String detail) {
        this.title = title;
        this.detail = detail;
    }

    /** 車機此時應該出現停止鍵（而不是播放鍵）。 */
    boolean showsStop() {
        return this == STARTING || this == LISTENING || this == MAYBE_STILL_LISTENING;
    }

    /** 可以再按一次播放鍵重試。 */
    boolean showsPlay() {
        return !showsStop() && this != ENDING;
    }
}
