package com.joechiboo.cardeduet;

import java.util.Locale;

/**
 * 從按鈕的文字判斷哪一顆是「開始語音」、哪一顆是「結束語音」。
 * 已知的只有英文介面的「Talk with Claude」（TechPP 的圖示說明）；中文字樣是推測，
 * 對不上時可在設定畫面自行填入。純 Java，方便單元測試。
 */
final class LabelMatcher {
    /** 錄一段語音訊息、聽寫、傳送等，都不是即時對話。 */
    private static final String[] NOT_TALK = {
        "message", "record", "dictat", "transcri", "send", "setting", "mute", "end", "stop", "close", "history",
        "訊息", "錄", "聽寫", "傳送", "設定", "靜音", "結束", "停止", "關閉", "記錄", "紀錄",
    };
    /** 越前面越像。 */
    private static final String[] TALK = {
        "talk with claude", "talk to claude", "talk with duet", "voice mode", "voice chat", "voice call",
        "start voice", "start call", "與 claude 對話", "和 claude 對話", "與 claude 交談", "和 claude 說話",
        "與 claude 通話", "語音對話", "語音通話", "語音模式", "開始通話",
    };
    private static final String[] END = {
        "end call", "end voice", "end conversation", "end chat", "hang up", "leave call", "stop voice",
        "結束通話", "結束語音", "結束對話", "掛斷", "離開通話", "停止語音",
    };
    /** 這些字太短，只有整顆按鈕就叫這個名字時才算。 */
    private static final String[] END_EXACT = {"end", "結束"};

    private LabelMatcher() {}

    static String normalize(CharSequence label) {
        return label == null ? "" : label.toString().trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    /** 0 表示不是；數字越大越像。custom 是使用者自填的字樣，完全相同者優先。 */
    static int talkScore(CharSequence label, String custom) {
        String text = normalize(label);
        if (text.isEmpty()) return 0;
        String mine = normalize(custom);
        if (!mine.isEmpty()) return text.equals(mine) ? 1000 : text.contains(mine) ? 900 : 0;
        for (String no : NOT_TALK) if (text.contains(no)) return 0;
        for (int i = 0; i < TALK.length; i++) if (text.contains(TALK[i])) return 100 - i;
        return 0;
    }

    static boolean isEnd(CharSequence label) {
        String text = normalize(label);
        for (String word : END_EXACT) if (text.equals(word)) return true;
        for (String word : END) if (text.contains(word)) return true;
        return false;
    }
}
