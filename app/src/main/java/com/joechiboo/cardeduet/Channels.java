package com.joechiboo.cardeduet;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * 從 Duet 畫面上的說明文字認出頻道。已實測的只有繁體中文介面：
 * 清單裡每個頻道的說明是「⁨名稱⁩ 頻道」，開清單的按鈕叫「頻道」，清單開著時有「關閉頻道清單」。
 * 英文字樣是推測。純 Java，方便單元測試。
 */
final class Channels {
    private static final String[] SUFFIX = {" 頻道", " channel"};
    private static final String[] LIST_BUTTON = {"頻道", "channels"};
    private static final String[] CLOSE_LIST = {"關閉頻道清單", "close channel"};

    private Channels() {}

    /** 去掉 Duet 包在名稱外面的方向控制字元，並整理空白。 */
    static String clean(CharSequence label) {
        if (label == null) return "";
        return label.toString().replaceAll("[\\u2066-\\u2069\\u200e\\u200f\\u2060\\ufeff]", "")
            .replaceAll("\\s+", " ").trim();
    }

    /** 是頻道就回傳名稱，不是回傳 null。 */
    static String nameOf(CharSequence label) {
        String text = clean(label);
        String lower = text.toLowerCase(Locale.ROOT);
        for (String suffix : SUFFIX) {
            if (!lower.endsWith(suffix)) continue;
            String name = text.substring(0, text.length() - suffix.length()).trim();
            return name.isEmpty() ? null : name;
        }
        return null;
    }

    /** 開啟頻道清單的那顆按鈕。 */
    static boolean isListButton(CharSequence label) {
        String lower = clean(label).toLowerCase(Locale.ROOT);
        for (String word : LIST_BUTTON) if (lower.equals(word)) return true;
        return false;
    }

    /** 頻道清單開著時才有的「關閉」。 */
    static boolean isCloseList(CharSequence label) {
        String lower = clean(label).toLowerCase(Locale.ROOT);
        for (String word : CLOSE_LIST) if (lower.contains(word)) return true;
        return false;
    }

    /** 存進偏好設定用：一行一個。頻道名稱不會有換行。 */
    static String join(Collection<String> names) {
        StringBuilder out = new StringBuilder();
        for (String name : names) {
            String one = clean(name);
            if (one.isEmpty()) continue;
            if (out.length() > 0) out.append('\n');
            out.append(one);
        }
        return out.toString();
    }

    static List<String> split(String stored) {
        List<String> names = new ArrayList<String>();
        if (stored == null) return names;
        for (String line : stored.split("\n")) {
            String one = clean(line);
            if (!one.isEmpty() && !names.contains(one)) names.add(one);
        }
        return names;
    }
}
