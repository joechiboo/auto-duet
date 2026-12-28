package com.joechiboo.cardeduet;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser.MediaItem;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import android.service.media.MediaBrowserService;
import android.util.Log;
import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * 車機上的「車上 Duet」。做成媒體 App，因為 Android Auto 只有這類 App 能在開啟
 * 「不明的來源」後側載。它不播放任何聲音：播放鍵＝和 Duet 說話，停止鍵＝結束。
 *
 * 對車機的作法（清單項目、只給停止鍵、略過連線後的自動播放、檢查呼叫者）參考
 * aa-claude-voice（MIT，見 NOTICE.md），程式另行撰寫。
 */
public final class DuetMediaService extends MediaBrowserService implements DuetCall.Listener {
    private static final String ANDROID_AUTO = "com.google.android.projection.gearhead";
    private static final String ROOT = "root";
    private static final String ROOT_FLAT = "root-flat";
    private static final String FOLDER = "folder";
    private static final String TALK = "talk";
    /** 後面接頻道名稱。 */
    private static final String CHANNEL = "channel:";
    /** 即 BrowserRoot.EXTRA_RECENT。 */
    private static final String EXTRA_RECENT = "android.service.media.extra.RECENT";
    private static final String KEY_ROOT_FLAGS = "androidx.media.MediaBrowserCompat.Extras.KEY_ROOT_CHILDREN_SUPPORTED_FLAGS";
    /** Android Auto 的「自動開始播放音樂」會在剛連上時送播放；這段時間內的第一次不算。 */
    private static final long AUTOPLAY_MS = 5_000;
    private static final long KEY_GUARD_MS = 1_500;

    private static DuetMediaService live;

    private MediaSession session;
    private Bitmap art;
    private long connectedAt = SystemClock.elapsedRealtime();
    private boolean autoplaySkipped;
    private long lastKeyAt;

    @Override public void onCreate() {
        super.onCreate();
        art = drawArt();
        session = new MediaSession(this, "CarDuet");
        session.setCallback(callback);
        session.setActive(true);
        setSessionToken(session.getSessionToken());
        DuetCall.setListener(this);
        onState(DuetCall.state());
        live = this;
    }

    /** 設定畫面改了要放上車機的頻道：請車機重新讀清單。 */
    static void refresh() {
        if (live == null) return;
        live.notifyChildrenChanged(ROOT_FLAT);
        live.notifyChildrenChanged(FOLDER);
    }

    @Override public void onDestroy() {
        live = null;
        DuetCall.setListener(null);
        session.release();
        super.onDestroy();
    }

    @Override public BrowserRoot onGetRoot(String caller, int uid, Bundle hints) {
        if (!trusted(caller, uid)) {
            Log.i(DuetCall.TAG, "拒絕連線：" + caller);
            return null;
        }
        // 系統的「繼續播放上次的媒體」會自己按播放，這裡沒有東西可以繼續。
        if (hints != null && hints.getBoolean(EXTRA_RECENT)) return null;
        if (caller.equals(ANDROID_AUTO) && DuetCall.state() == CallState.IDLE) {
            connectedAt = SystemClock.elapsedRealtime();
            autoplaySkipped = false;
        }
        int flags = hints == null ? 0 : hints.getInt(KEY_ROOT_FLAGS, 0);
        return new BrowserRoot((flags & MediaItem.FLAG_PLAYABLE) != 0 ? ROOT_FLAT : ROOT, null);
    }

    @Override public void onLoadChildren(String parent, Result<List<MediaItem>> result) {
        List<MediaItem> items = new ArrayList<MediaItem>();
        if (ROOT.equals(parent)) items.add(item(FOLDER, "Duet", null, MediaItem.FLAG_BROWSABLE));
        if (ROOT_FLAT.equals(parent) || FOLDER.equals(parent)) {
            items.add(item(TALK, "和 Duet 說話", "點一下就開始", MediaItem.FLAG_PLAYABLE));
            for (String name : Prefs.carChannels(this)) {
                items.add(item(CHANNEL + name, name, "切到這個頻道再開始", MediaItem.FLAG_PLAYABLE));
            }
        }
        result.sendResult(items);
    }

    private MediaItem item(String id, String title, String subtitle, int flag) {
        return new MediaItem(new MediaDescription.Builder()
            .setMediaId(id).setTitle(title).setSubtitle(subtitle).setIconBitmap(art).build(), flag);
    }

    private final MediaSession.Callback callback = new MediaSession.Callback() {
        @Override public void onPlayFromMediaId(String id, Bundle extras) {
            if (TALK.equals(id)) { start(null); return; }
            if (id == null || !id.startsWith(CHANNEL)) return;
            String name = id.substring(CHANNEL.length());
            // 只接受設定畫面勾選過的頻道。
            if (Prefs.carChannels(DuetMediaService.this).contains(name)) start(name);
        }
        @Override public void onPlayFromSearch(String query, Bundle extras) { start(null); }
        @Override public void onPlay() { play(); }
        @Override public void onPause() { stop(); }
        @Override public void onStop() { stop(); }

        /** 方向盤按鍵：同一顆鍵輪流開始與結束；太快的連按只算一次。 */
        @Override public boolean onMediaButtonEvent(Intent intent) {
            KeyEvent key = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
            if (key == null) return super.onMediaButtonEvent(intent);
            int code = key.getKeyCode();
            boolean toggle = code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || code == KeyEvent.KEYCODE_HEADSETHOOK;
            boolean on = code == KeyEvent.KEYCODE_MEDIA_PLAY;
            boolean off = code == KeyEvent.KEYCODE_MEDIA_PAUSE || code == KeyEvent.KEYCODE_MEDIA_STOP;
            if (!toggle && !on && !off) return super.onMediaButtonEvent(intent);
            if (key.getAction() != KeyEvent.ACTION_DOWN || key.getRepeatCount() != 0) return true;
            long now = SystemClock.elapsedRealtime();
            if (now - lastKeyAt < KEY_GUARD_MS) return true;
            lastKeyAt = now;
            if (off || (toggle && DuetCall.state().showsStop())) stop(); else play();
            return true;
        }
    };

    private void play() {
        if (!DuetCall.state().showsPlay()) return;
        if (!autoplaySkipped && SystemClock.elapsedRealtime() - connectedAt < AUTOPLAY_MS) {
            autoplaySkipped = true;
            Log.i(DuetCall.TAG, "剛連上車機，略過可能是自動送出的播放");
            DuetCall.set(CallState.PRESS_AGAIN);
            return;
        }
        start(null);
    }

    private void start(String channel) {
        if (callerTrusted()) DuetCall.start(this, channel);
    }

    private void stop() {
        // Duet 開始出聲時，車機可能自己暫停目前的媒體 App；剛開始的幾秒不理會。
        if (DuetCall.state().showsStop() && !DuetCall.justStarted() && callerTrusted()) DuetCall.end(this);
    }

    /** 有通知存取權的 App 也拿得到媒體控制權，所以每次下令都再查一次是誰。 */
    private boolean callerTrusted() {
        try {
            MediaSessionManager.RemoteUserInfo who = session.getCurrentControllerInfo();
            return trusted(who.getPackageName(), who.getUid());
        } catch (IllegalStateException e) {
            return false;
        }
    }

    /** 只接受自己、系統、Android Auto 與其他預載的 App。名稱先跟 uid 核對過，不能冒用。 */
    private boolean trusted(String name, int uid) {
        if (uid == Process.myUid() || uid == Process.SYSTEM_UID) return true;
        String[] owners = getPackageManager().getPackagesForUid(uid);
        if (name == null || owners == null || !java.util.Arrays.asList(owners).contains(name)) return false;
        if (ANDROID_AUTO.equals(name)) return true;
        try {
            int flags = getPackageManager().getApplicationInfo(name, 0).flags;
            return (flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @Override public void onState(CallState state) {
        // 正在聽的時候，第二行改說切到了哪個頻道（或沒切成）。
        String detail = state == CallState.LISTENING && DuetCall.note() != null ? DuetCall.note() : state.detail;
        session.setMetadata(new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, TALK)
            .putString(MediaMetadata.METADATA_KEY_TITLE, state.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, detail)
            .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
            .build());
        long actions = PlaybackState.ACTION_PLAY_FROM_MEDIA_ID | PlaybackState.ACTION_PLAY_FROM_SEARCH;
        if (state.showsPlay()) actions |= PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PLAY_PAUSE;
        // 播放中只給「停止」、不給「暫停」，車機的主按鈕才會變成停止鍵。
        if (state.showsStop()) actions |= PlaybackState.ACTION_STOP;
        int shown = state == CallState.STARTING || state == CallState.ENDING ? PlaybackState.STATE_CONNECTING
            : state.showsStop() ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED;
        session.setPlaybackState(new PlaybackState.Builder().setActions(actions)
            .setState(shown, PlaybackState.PLAYBACK_POSITION_UNKNOWN, shown == PlaybackState.STATE_PLAYING ? 1f : 0f)
            .build());
    }

    private Bitmap drawArt() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(getResources().getColor(R.color.icon_background));
        Drawable voice = getDrawable(R.drawable.ic_voice);
        voice.setBounds(0, 0, size, size);
        voice.draw(canvas);
        return bitmap;
    }
}
