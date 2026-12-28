package android.media;
public class AudioManager {
    public static final int STREAM_MUSIC = 3;
    public static final int AUDIOFOCUS_GAIN = 1;
    AudioManager() {}
    public interface OnAudioFocusChangeListener { void onAudioFocusChange(int focusChange); }
    public java.util.List<AudioRecordingConfiguration> getActiveRecordingConfigurations() { throw new RuntimeException(); }
    public boolean isMusicActive() { throw new RuntimeException(); }
    public int requestAudioFocus(OnAudioFocusChangeListener l, int stream, int hint) { throw new RuntimeException(); }
    public int abandonAudioFocus(OnAudioFocusChangeListener l) { throw new RuntimeException(); }
}
