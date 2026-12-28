package com.joechiboo.cardeduet;

import android.app.Activity;
import android.app.KeyguardManager;
import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.Set;

/**
 * 手機上看不見的中繼畫面。Android 只准「有畫面的 App」開別的畫面、叫助理或取得音訊焦點，
 * 所以車機按鈕先開它，再由它交棒給 Duet。
 *
 * 手機以 PIN、圖形或指紋鎖住時不硬闖，直接在車機顯示「停車後解鎖」。
 */
public final class TriggerActivity extends Activity {
    static final String START = "start";
    static final String END = "end";

    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean ready;
    private boolean done;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved != null) { finish(); return; }
        DuetCall.checkedIn();
        if (END.equals(getIntent().getAction())) { endCall(); return; }

        KeyguardManager keyguard = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (!keyguard.isKeyguardLocked()) {
            becomeReady();
        } else if (keyguard.isDeviceLocked()) {
            fail(CallState.NEEDS_UNLOCK);
        } else {
            // 只是滑動鎖，或因信任裝置（車子藍牙）保持解鎖：這樣會直接滑開，不需輸入。
            keyguard.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { becomeReady(); }
                @Override public void onDismissCancelled() { fail(CallState.NEEDS_UNLOCK); }
                @Override public void onDismissError() { fail(CallState.NEEDS_UNLOCK); }
            });
        }
        main.postDelayed(new Runnable() {
            @Override public void run() { if (!done) fail(CallState.FAILED); }
        }, 8_000);
    }

    /** 叫助理要等畫面取得焦點；焦點遲遲不來也照試一次。 */
    private void becomeReady() {
        ready = true;
        if (hasWindowFocus()) { handOver(); return; }
        main.postDelayed(new Runnable() {
            @Override public void run() { handOver(); }
        }, 1_500);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && ready) handOver();
    }

    private void handOver() {
        if (done || isFinishing()) return;
        done = true;
        Set<Integer> before = DuetCall.recordings(this);
        String method = Prefs.method(this);
        boolean sent;
        try {
            sent = send(method);
        } catch (Exception e) {
            Log.w(DuetCall.TAG, "交棒失敗：" + method, e);
            sent = false;
        }
        Log.i(DuetCall.TAG, method + " 交棒" + (sent ? "成功" : "失敗"));
        if (!sent) { DuetCall.set(CallState.FAILED); finish(); return; }
        DuetCall.handedOver(before);
        // 助理畫面是掛在本畫面上叫出來的，太早關掉可能一起消失。
        finishIn(method.startsWith("assist:") ? 4_000 : 300);
    }

    private boolean send(String method) throws Exception {
        if (Prefs.ASSIST_SYSTEM.equals(method) || Prefs.ASSIST_SHOW.equals(method)) {
            // 預設助理不是 Duet 時不要叫，免得叫出 Gemini 卻顯示成 Duet。
            String assistant = DuetProbe.assistant(this);
            if (!assistant.isEmpty() && !assistant.startsWith(DuetProbe.DUET + "/")) return false;
            if (Prefs.ASSIST_SHOW.equals(method)) return showAssist(new Bundle());
            // 電源鍵走的同一條路；不是公開 API，有些手機可能不給用。
            Object search = getSystemService(Context.SEARCH_SERVICE);
            SearchManager.class.getMethod("launchAssist", Bundle.class).invoke(search, new Bundle());
            return true;
        }
        Intent intent;
        if (method.startsWith(Prefs.INTENT)) {
            intent = Intent.parseUri(method.substring(Prefs.INTENT.length()), Intent.URI_INTENT_SCHEME);
        } else {
            intent = getPackageManager().getLaunchIntentForPackage(DuetProbe.DUET);
            if (intent == null) return false;
            String channel = DuetCall.channel();
            if (channel != null && !DuetTapService.isOn()) DuetCall.setNote("代按服務沒開，沒有切換頻道");
            DuetTapService.armTalk(channel);
        }
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return true;
    }

    /**
     * Duet 沒有公開的「結束語音」。有開代按服務就代按結束鈕；否則短暫取得音訊焦點
     * （語音 App 通常視為該停了）再回到桌面。Duet 是否真的停下，由 DuetCall 事後檢查麥克風。
     */
    private void endCall() {
        done = true;
        if (DuetTapService.isOn()) {
            Intent duet = getPackageManager().getLaunchIntentForPackage(DuetProbe.DUET);
            if (duet != null) {
                DuetTapService.armEnd();
                startActivity(duet.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                finish();
                return;
            }
        }
        main.postDelayed(new Runnable() {
            @Override public void run() { takeFocusAndLeave(); }
        }, 300);
    }

    private void takeFocusAndLeave() {
        final AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        final AudioManager.OnAudioFocusChangeListener ignore = new AudioManager.OnAudioFocusChangeListener() {
            @Override public void onAudioFocusChange(int change) {}
        };
        audio.requestAudioFocus(ignore, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        main.postDelayed(new Runnable() {
            @Override public void run() {
                audio.abandonAudioFocus(ignore);
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                DuetCall.ended();
                finish();
            }
        }, 500);
    }

    private void fail(CallState why) {
        done = true;
        DuetCall.set(why);
        finish();
    }

    private void finishIn(long ms) {
        main.postDelayed(new Runnable() {
            @Override public void run() { finish(); }
        }, ms);
    }

    @Override protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
