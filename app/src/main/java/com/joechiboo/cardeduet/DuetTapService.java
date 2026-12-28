package com.joechiboo.cardeduet;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 選用的無障礙服務：Duet 沒有公開的語音入口時，替使用者按它畫面上的語音鈕。
 *
 * 限制：設定檔只准看 Duet；只在車機按下後的幾秒內動作，按過一次就停；
 * 只記下按鈕的說明（contentDescription）；按鈕上的短字只拿來比對，不保存。
 */
public final class DuetTapService extends AccessibilityService {
    private static final long TALK_WINDOW_MS = 9_000;
    private static final long END_WINDOW_MS = 4_000;
    private static final long RETRY_MS = 250;

    private static DuetTapService on;
    /** 最近一次在 Duet 畫面上看到的按鈕名稱，給設定畫面挑選。只留在記憶體。 */
    static final Set<String> seen = new LinkedHashSet<String>();

    private static boolean armed;
    private static boolean wantTalk;
    private static long until;

    private final Handler main = new Handler(Looper.getMainLooper());

    static boolean isOn() { return on != null; }

    static void arm(boolean talk) {
        armed = true;
        wantTalk = talk;
        until = SystemClock.elapsedRealtime() + (talk ? TALK_WINDOW_MS : END_WINDOW_MS);
        if (on != null) on.again(RETRY_MS);
    }

    @Override protected void onServiceConnected() { on = this; }

    @Override public boolean onUnbind(android.content.Intent intent) {
        on = null;
        main.removeCallbacksAndMessages(null);
        return super.onUnbind(intent);
    }

    @Override public void onInterrupt() {}

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { if (armed) again(50); }

    private void again(long ms) {
        main.removeCallbacks(attempt);
        main.postDelayed(attempt, ms);
    }

    private final Runnable attempt = new Runnable() {
        @Override public void run() {
            if (!armed) return;
            if (SystemClock.elapsedRealtime() > until) {
                armed = false;
                Log.i(DuetCall.TAG, "找不到按鈕；看到的有：" + seen);
                if (!wantTalk) DuetCall.ended();
                return;
            }
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null && DuetProbe.DUET.contentEquals(String.valueOf(root.getPackageName()))) look(root);
            if (armed) again(RETRY_MS);
        }
    };

    private void look(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> buttons = new ArrayList<AccessibilityNodeInfo>();
        collect(root, buttons, 0);
        AccessibilityNodeInfo best = null;
        int bestScore = 0;
        boolean talking = false;
        String mine = Prefs.talkLabel(this);
        seen.clear();
        for (AccessibilityNodeInfo b : buttons) {
            String label = name(b, 0);
            if (!label.isEmpty() && label.length() <= 40) seen.add(label);
            if (label.isEmpty() && b.getText() != null) label = b.getText().toString();
            if (label.isEmpty() || label.length() > 40) continue;
            if (LabelMatcher.isEnd(label)) {
                talking = true;
                if (!wantTalk) { best = b; bestScore = 1; }
            } else if (wantTalk) {
                int score = LabelMatcher.talkScore(label, mine);
                if (score > bestScore) { best = b; bestScore = score; }
            }
        }
        if (wantTalk && talking) { armed = false; return; }  // 已經在通話，不要再按
        if (best == null || !best.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
        armed = false;
        Log.i(DuetCall.TAG, "已代按：" + name(best, 0));
        if (!wantTalk) DuetCall.ended();
    }

    private static void collect(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out, int depth) {
        if (node == null || depth > 60) return;
        if (node.isClickable() && node.isEnabled() && node.isVisibleToUser()) out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) collect(node.getChild(i), out, depth + 1);
    }

    /** 按鈕的說明：自己的，沒有就看裡面圖示的。 */
    private static String name(AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > 3) return "";
        CharSequence own = node.getContentDescription();
        if (own != null && own.toString().trim().length() > 0) return own.toString().trim();
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null || child.isClickable()) continue;
            String inside = name(child, depth + 1);
            if (!inside.isEmpty()) return inside;
        }
        return "";
    }
}
