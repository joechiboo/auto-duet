package android.media.session;
import android.os.Bundle;
public final class MediaSession {
    public MediaSession(android.content.Context c, String tag) {}
    public void setCallback(Callback c) {}
    public void setActive(boolean a) {}
    public Token getSessionToken() { throw new RuntimeException(); }
    public void setMetadata(android.media.MediaMetadata m) {}
    public void setPlaybackState(PlaybackState s) {}
    public void release() {}
    public MediaSessionManager.RemoteUserInfo getCurrentControllerInfo() { throw new RuntimeException(); }
    public static final class Token {}
    public abstract static class Callback {
        public Callback() {}
        public boolean onMediaButtonEvent(android.content.Intent i) { return false; }
        public void onPlay() {}
        public void onPause() {}
        public void onStop() {}
        public void onPlayFromMediaId(String id, Bundle e) {}
        public void onPlayFromSearch(String q, Bundle e) {}
    }
}
