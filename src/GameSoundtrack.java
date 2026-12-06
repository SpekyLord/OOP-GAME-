import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;

final class GameSoundtrack {

    private final Path audioDirectory;
    private final ExecutorService audioWorker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "game-soundtrack");
        thread.setDaemon(true);
        return thread;
    });

    // The Swing thread selects a track. The worker owns the playback device.
    private String track;
    private boolean loops;
    private boolean muted;
    private int volume = 100;
    private Clip clip;

    GameSoundtrack(Path audioDirectory) {
        this.audioDirectory = audioDirectory;
    }

    void play(String track, boolean loops) {
        if (track.equals(this.track) && loops == this.loops) {
            return;
        }
        this.track = track;
        this.loops = loops;
        if (!muted) {
            queuePlayback();
        }
    }

    void setMuted(boolean muted) {
        if (this.muted != muted) {
            this.muted = muted;
            queuePlayback();
        }
    }

    boolean isMuted() { return muted; }

    int volume() { return volume; }

    void setVolume(int value) {
        int previous = volume;
        volume = Math.max(0, Math.min(100, value));
        if (volume == previous || muted || audioWorker.isShutdown()) return;
        if (previous == 0 || volume == 0) {
            queuePlayback();
        } else {
            int nextVolume = volume;
            audioWorker.execute(() -> applyGain(nextVolume));
        }
    }

    private void queuePlayback() {
        if (audioDirectory == null || audioWorker.isShutdown()) {
            return;
        }
        String nextTrack = muted || volume == 0 ? null : track;
        boolean nextLoops = loops;
        int nextVolume = volume;
        audioWorker.execute(() -> switchTrack(nextTrack, nextLoops, nextVolume));
    }

    private void switchTrack(String nextTrack, boolean nextLoops, int nextVolume) {
        stopClip();
        if (nextTrack == null) {
            return;
        }

        Path audioFile = audioDirectory.resolve(nextTrack + ".wav");
        try (AudioInputStream stream = AudioSystem.getAudioInputStream(audioFile.toFile())) {
            clip = AudioSystem.getClip();
            clip.open(stream);
            applyGain(nextVolume);
            if (nextLoops) {
                clip.loop(Clip.LOOP_CONTINUOUSLY);
            } else {
                clip.start();
            }
        } catch (IOException | UnsupportedAudioFileException | LineUnavailableException | IllegalArgumentException error) {
            stopClip();
            System.err.println("Couldn't play " + audioFile + ": " + error.getMessage());
        }
    }

    private void applyGain(int level) {
        if (clip != null && clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            float decibels = -12 + (float) (20 * Math.log10(level / 100.0));
            gain.setValue(Math.max(gain.getMinimum(), Math.min(decibels, gain.getMaximum())));
        }
    }

    private void stopClip() {
        if (clip != null) {
            clip.stop();
            clip.close();
            clip = null;
        }
    }

    void close() {
        if (!audioWorker.isShutdown()) {
            audioWorker.execute(this::stopClip);
            audioWorker.shutdown();
        }
    }
}
