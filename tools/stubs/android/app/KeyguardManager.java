package android.app;
public class KeyguardManager {
    KeyguardManager() {}
    public boolean isKeyguardLocked() { throw new RuntimeException(); }
    public boolean isDeviceLocked() { throw new RuntimeException(); }
    public void requestDismissKeyguard(Activity a, KeyguardDismissCallback c) { throw new RuntimeException(); }
    public abstract static class KeyguardDismissCallback {
        public KeyguardDismissCallback() {}
        public void onDismissError() {}
        public void onDismissSucceeded() {}
        public void onDismissCancelled() {}
    }
}
