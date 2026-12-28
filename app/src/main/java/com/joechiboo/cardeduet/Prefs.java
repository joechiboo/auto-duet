package com.joechiboo.cardeduet;

import android.content.Context;
import android.content.SharedPreferences;

/** 選用的開啟方式與自填的按鈕字樣。 */
final class Prefs {
    /** 請系統叫出預設助理（等同長按電源鍵）。需先把預設助理設為 Duet。 */
    static final String ASSIST_SYSTEM = "assist:system";
    /** 由中繼畫面叫出預設助理，走公開 API。需先把預設助理設為 Duet。 */
    static final String ASSIST_SHOW = "assist:show";
    /** 開啟 Duet，再代按語音鈕。不必更換預設助理。 */
    static final String TAP = "tap";
    /** 後面接 intent URI：手機上實際找到的 Duet 入口。 */
    static final String INTENT = "intent-uri:";

    private Prefs() {}

    private static SharedPreferences of(Context c) {
        return c.getSharedPreferences("car-duet", Context.MODE_PRIVATE);
    }

    static String method(Context c) { return of(c).getString("method", TAP); }

    static void setMethod(Context c, String method) { of(c).edit().putString("method", method).apply(); }

    static String talkLabel(Context c) { return of(c).getString("talkLabel", ""); }

    static void setTalkLabel(Context c, String label) { of(c).edit().putString("talkLabel", label.trim()).apply(); }
}
