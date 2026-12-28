package com.joechiboo.cardeduet;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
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
 * 選用的無障礙服務：Duet 沒有公開的語音入口時，替使用者按它畫面上的按鈕。
 * 會做三件事：按語音鈕、按結束鈕，以及（選了頻道時）先打開頻道清單切到那個頻道。
 *
 * 限制：設定檔只准看 Duet；只在車機按下、或在設定畫面按「重新讀取頻道」後的幾秒內動作，
 * 做完就停；只讀按鈕與頻道的說明（contentDescription），不讀對話內容；
 * 頻道名稱存在本機，按鈕上的短字只拿來比對，不保存。
 */
public final class DuetTapService extends AccessibilityService {
    private static final long TALK_WINDOW_MS = 9_000;
    private static final long CHANNEL_WINDOW_MS = 13_000;
    private static final long END_WINDOW_MS = 4_000;
    private static final long SCAN_WINDOW_MS = 8_000;
    private static final long RETRY_MS = 250;
    /** 按下去之後畫面要一點時間變化；太快再看會按到舊畫面。 */
    private static final long AFTER_CLICK_MS = 700;
    /** 清單開著卻看不到要找的頻道，看幾次就放棄。 */
    private static final int MAX_MISSES = 8;

    private static final int TALK = 0;
    private static final int END = 1;
    private static final int SCAN = 2;

    private static DuetTapService on;
    /** 最近一次在 Duet 畫面上看到的按鈕名稱，給設定畫面挑選。只留在記憶體。 */
    static final Set<String> seen = new LinkedHashSet<String>();

    private static boolean armed;
    private static int goal;
    /** 開始聽之前要先切過去的頻道；null 表示留在目前的頻道。 */
    private static String channel;
    private static long until;
    private static long holdUntil;
    private static int listOpens;
    private static int misses;

    private final Handler main = new Handler(Looper.getMainLooper());

    static boolean isOn() { return on != null; }

    /** 按語音鈕。toChannel 不是 null 時先切到那個頻道。 */
    static void armTalk(String toChannel) { arm(TALK, toChannel, toChannel == null ? TALK_WINDOW_MS : CHANNEL_WINDOW_MS); }

    static void armEnd() { arm(END, null, END_WINDOW_MS); }

    /** 打開頻道清單，把看到的頻道名稱記下來。 */
    static void armScan() { arm(SCAN, null, SCAN_WINDOW_MS); }

    private static void arm(int what, String toChannel, long window) {
        armed = true;
        goal = what;
        channel = toChannel;
        until = SystemClock.elapsedRealtime() + window;
        holdUntil = 0;
        listOpens = 0;
        misses = 0;
        if (on != null) on.again(RETRY_MS);
    }

    @Override protected void onServiceConnected() { on = this; }

    @Override public boolean onUnbind(Intent intent) {
        on = null;
        main.removeCallbacksAndMessages(null);
        return super.onUnbind(intent);
    }

    @Override public void onInterrupt() {}

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { if (armed) again(50); }

    private void again(long ms) {
        long wait = Math.max(ms, holdUntil - SystemClock.elapsedRealtime());
        main.removeCallbacks(attempt);
        main.postDelayed(attempt, wait);
    }

    private final Runnable attempt = new Runnable() {
        @Override public void run() {
            if (!armed) return;
            if (SystemClock.elapsedRealtime() > until) {
                armed = false;
                Log.i(DuetCall.TAG, "找不到按鈕；看到的有：" + seen);
                if (goal == END) DuetCall.ended();
                return;
            }
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null && DuetProbe.DUET.contentEquals(String.valueOf(root.getPackageName()))) {
                if (goal == SCAN) scan(root);
                else if (goal == TALK && channel != null) toChannel(root);
                else look(root);
            }
            if (armed) again(RETRY_MS);
        }
    };

    /** 按語音鈕或結束鈕。 */
    private void look(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> buttons = new ArrayList<AccessibilityNodeInfo>();
        collect(root, buttons, 0);
        AccessibilityNodeInfo best = null;
        int bestScore = 0;
        boolean talking = false;
        boolean wantTalk = goal == TALK;
        String mine = Prefs.talkLabel(this);
        seen.clear();
        for (AccessibilityNodeInfo b : buttons) {
            String label = name(b, 0);
            if (!label.isEmpty() && label.length() <= 40) seen.add(label);
            if (label.isEmpty() && b.getText() != null) label = b.getText().toString();
            if (label.isEmpty() || label.length() > 40) continue;
            if (Channels.isCloseList(label)) return;  // 頻道清單還蓋在上面，等它收起來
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

    /** 切到指定頻道：清單沒開就先開，開了就點那個頻道。做完把 channel 清掉，下一輪去按語音鈕。 */
    private void toChannel(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> all = new ArrayList<AccessibilityNodeInfo>();
        walk(root, all, 0);
        boolean listOpen = false;
        AccessibilityNodeInfo listButton = null;
        AccessibilityNodeInfo target = null;
        for (AccessibilityNodeInfo node : all) {
            String label = desc(node);
            if (label.isEmpty()) continue;
            if (Channels.isCloseList(label)) listOpen = true;
            else if (Channels.isListButton(label)) listButton = node;
            else if (channel.equals(Channels.nameOf(label))) target = node;
        }
        if (!listOpen) {
            // 清單沒開時，畫面上方會顯示目前頻道的名稱；一樣就是已經在這個頻道了。
            if (target != null) { arrived(); return; }
            if (listOpens >= 2) { giveUp(); return; }
            if (listButton != null && click(listButton)) { listOpens++; pause(); }
            return;
        }
        if (target != null && click(target)) { arrived(); pause(); return; }
        if (++misses < MAX_MISSES) return;
        performGlobalAction(GLOBAL_ACTION_BACK);
        giveUp();
        pause();
    }

    private void arrived() {
        Log.i(DuetCall.TAG, "已切到頻道：" + channel);
        DuetCall.setNote("頻道：" + channel + "，按停止鍵結束");
        channel = null;
    }

    private void giveUp() {
        Log.i(DuetCall.TAG, "找不到頻道：" + channel + "，留在目前的頻道");
        DuetCall.setNote("找不到「" + channel + "」頻道，用目前的頻道");
        channel = null;
    }

    /** 記下頻道清單裡的名稱，再回到設定畫面。只記得到畫面上看得見的那幾個。 */
    private void scan(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> all = new ArrayList<AccessibilityNodeInfo>();
        walk(root, all, 0);
        boolean listOpen = false;
        AccessibilityNodeInfo listButton = null;
        Set<String> names = new LinkedHashSet<String>();
        for (AccessibilityNodeInfo node : all) {
            String label = desc(node);
            if (label.isEmpty()) continue;
            if (Channels.isCloseList(label)) listOpen = true;
            else if (Channels.isListButton(label)) listButton = node;
            else if (Channels.nameOf(label) != null) names.add(Channels.nameOf(label));
        }
        if (!listOpen) {
            if (listOpens < 2 && listButton != null && click(listButton)) { listOpens++; pause(); }
            return;
        }
        if (names.isEmpty()) return;  // 清單還在展開
        armed = false;
        Prefs.setChannels(this, names);
        Log.i(DuetCall.TAG, "讀到 " + names.size() + " 個頻道");
        performGlobalAction(GLOBAL_ACTION_BACK);
        main.postDelayed(new Runnable() {
            @Override public void run() {
                startActivity(new Intent(DuetTapService.this, SetupActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            }
        }, 500);
    }

    private void pause() { holdUntil = SystemClock.elapsedRealtime() + AFTER_CLICK_MS; }

    /** 說明文字常掛在按鈕裡面的小元件上；往上找到真正可以按的那一層。 */
    private static boolean click(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo at = node;
        for (int up = 0; at != null && up < 8; up++) {
            if (at.isClickable() && at.isEnabled() && !Channels.isCloseList(desc(at))) {
                return at.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
            at = at.getParent();
        }
        return false;
    }

    private static String desc(AccessibilityNodeInfo node) {
        return Channels.clean(node.getContentDescription());
    }

    private static void walk(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out, int depth) {
        if (node == null || depth > 60) return;
        if (node.isVisibleToUser()) out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) walk(node.getChild(i), out, depth + 1);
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
