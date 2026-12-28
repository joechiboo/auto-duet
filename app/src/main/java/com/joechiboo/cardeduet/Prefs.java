package com.joechiboo.cardeduet;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** 選用的開啟方式、自填的按鈕字樣，以及要放上車機的頻道。 */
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

    /** 上次在 Duet 頻道清單讀到的頻道，依畫面上的順序。 */
    static List<String> channels(Context c) { return Channels.split(of(c).getString("channels", "")); }

    static void setChannels(Context c, Collection<String> names) {
        of(c).edit().putString("channels", Channels.join(names)).apply();
    }

    /** 勾選要放上車機的頻道；Duet 那邊已經不存在的不算。 */
    static List<String> carChannels(Context c) {
        List<String> picked = Channels.split(of(c).getString("carChannels", ""));
        List<String> out = new ArrayList<String>();
        for (String name : channels(c)) if (picked.contains(name)) out.add(name);
        return out;
    }

    static void setCarChannel(Context c, String name, boolean on) {
        List<String> picked = Channels.split(of(c).getString("carChannels", ""));
        picked.remove(name);
        if (on) picked.add(name);
        of(c).edit().putString("carChannels", Channels.join(picked)).apply();
    }
}
