package com.joechiboo.cardeduet;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.AudioRecordingConfiguration;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import java.util.HashSet;
import java.util.Set;

/**
 * 開始與結束一次對話，並把狀態告訴車機畫面。都在主執行緒上執行。
 * 流程：車機按鈕 → {@link TriggerActivity}（手機上看不見的畫面）→ Duet。
 */
final class DuetCall {
    static final String TAG = "CarDuet";

    interface Listener { void onState(CallState state); }

    /** Android 擋下背景開畫面時不會回報錯誤，只能等不到中繼畫面報到就當作被擋。 */
    private static final long CHECK_IN_MS = 3_000;
    private static final long POLL_MS = 500;
    private static final long DEBOUNCE_MS = 2_000;
    /** 失敗訊息停留多久後回到待機。 */
    private static final long MESSAGE_MS = 12_000;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static CallState state = CallState.IDLE;
    private static Listener listener;
    private static MicTracker tracker;
    private static Context app;
    private static long lastStart = -DEBOUNCE_MS;
    private static long startedAt;
    /** 這次要先切過去的頻道；null 表示留在目前的頻道。 */
    private static String channel;
    /** 正在聽的時候，車機第二行要顯示的補充說明（切到哪個頻道、或沒切成）。 */
    private static String note;

    private DuetCall() {}

    static CallState state() { return state; }

    /** 剛開始的幾秒內，車機自己送來的停止不算數。 */
    static boolean justStarted() { return SystemClock.elapsedRealtime() - startedAt < 3_000; }

    static void setListener(Listener l) { listener = l; }

    static String channel() { return channel; }

    static String note() { return note; }

    static void setNote(String text) { note = text; }

    static void set(CallState next) {
        if (state == next) return;
        Log.i(TAG, state + " → " + next);
        state = next;
        main.removeCallbacks(backToIdle);
        if (next.showsPlay() && next != CallState.IDLE) main.postDelayed(backToIdle, MESSAGE_MS);
        if (listener != null) listener.onState(next);
    }

    static void start(Context context) { start(context, null); }

    /** toChannel 不是 null 時，先切到那個頻道再開始聽（要開代按服務）。 */
    static void start(Context context, String toChannel) {
        long now = SystemClock.elapsedRealtime();
        if (now - lastStart < DEBOUNCE_MS) return;
        lastStart = now;
        startedAt = now;
        app = context.getApplicationContext();
        stopTimers();
        tracker = null;
        channel = toChannel;
        note = null;
        set(CallState.STARTING);
        open(TriggerActivity.START);
    }

    static void end(Context context) {
        app = context.getApplicationContext();
        stopTimers();
        set(CallState.ENDING);
        open(TriggerActivity.END);
    }

    private static void open(String what) {
        Intent intent = new Intent(app, TriggerActivity.class).setAction(what)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try {
            // 指定開在手機自己的螢幕，避免落到 Android Auto 的虛擬螢幕。
            app.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
            main.postDelayed(notCheckedIn, CHECK_IN_MS);
        } catch (RuntimeException e) {
            Log.w(TAG, "開不了中繼畫面", e);
            set(CallState.FAILED);
        }
    }

    /** 中繼畫面真的開起來了。 */
    static void checkedIn() { main.removeCallbacks(notCheckedIn); }

    /** 已經把話筒交給 Duet，開始觀察麥克風。before 是交棒前就在收音的錄音。 */
    static void handedOver(Set<Integer> before) {
        tracker = new MicTracker(before, SystemClock.elapsedRealtime());
        main.removeCallbacks(poll);
        main.post(poll);
    }

    /** 結束動作做完了，看看麥克風是否真的停了。 */
    static void ended() {
        final MicTracker was = tracker;
        tracker = null;
        main.postDelayed(new Runnable() {
            @Override public void run() {
                if (state != CallState.ENDING) return;  // 又開始了新的對話
                boolean live = was != null && was.hasNew(recordings(app));
                set(live ? CallState.MAYBE_STILL_LISTENING : CallState.IDLE);
                // 還在聽就繼續觀察，等它停下來。
                if (live) { tracker = was; main.postDelayed(watchLeftover, POLL_MS); }
            }
        }, 1_500);
    }

    /** 正在收音的錄音編號（Android 不透露是哪個 App）。被系統靜音的不算。 */
    static Set<Integer> recordings(Context c) {
        Set<Integer> ids = new HashSet<Integer>();
        AudioManager audio = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        for (AudioRecordingConfiguration r : audio.getActiveRecordingConfigurations()) {
            if (!r.isClientSilenced()) ids.add(r.getClientAudioSessionId());
        }
        return ids;
    }

    private static final Runnable poll = new Runnable() {
        @Override public void run() {
            if (tracker == null) return;
            AudioManager audio = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            CallState now = tracker.update(recordings(app), audio.isMusicActive(), SystemClock.elapsedRealtime());
            set(now);
            if (now.showsStop()) main.postDelayed(this, POLL_MS); else tracker = null;
        }
    };

    private static final Runnable watchLeftover = new Runnable() {
        @Override public void run() {
            if (tracker == null || state != CallState.MAYBE_STILL_LISTENING) return;
            if (tracker.hasNew(recordings(app))) { main.postDelayed(this, POLL_MS); return; }
            tracker = null;
            set(CallState.IDLE);
        }
    };

    private static final Runnable notCheckedIn = new Runnable() {
        @Override public void run() {
            set(Settings.canDrawOverlays(app) ? CallState.FAILED : CallState.BLOCKED);
        }
    };

    private static final Runnable backToIdle = new Runnable() {
        @Override public void run() { set(CallState.IDLE); }
    };

    private static void stopTimers() {
        main.removeCallbacks(poll);
        main.removeCallbacks(watchLeftover);
        main.removeCallbacks(notCheckedIn);
        main.removeCallbacks(backToIdle);
    }
}
