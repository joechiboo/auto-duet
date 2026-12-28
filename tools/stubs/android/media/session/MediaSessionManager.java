package android.media.session;
public final class MediaSessionManager {
    MediaSessionManager() {}
    public static final class RemoteUserInfo {
        RemoteUserInfo() {}
        public String getPackageName() { throw new RuntimeException(); }
        public int getUid() { throw new RuntimeException(); }
    }
}
