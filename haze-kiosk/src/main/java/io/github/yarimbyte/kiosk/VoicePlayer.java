package io.github.yarimbyte.kiosk;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.SystemClock;
import java.io.IOException;

/**
 * Plays sentences for the face that says them. A sentence is a WAV file; when it carries a chunk named {@code ltrs}, or you
 * hand over the letters beside it, the lips follow them, and otherwise the loudness. It takes no audio focus: that is your
 * app's decision.
 */
public final class VoicePlayer {

    /** The longest a face goes on after the device has taken the last sample: a Bluetooth speaker's delay. */
    private static final long TAIL_MS = 500;

    private final AudioAttributes attributes;
    private volatile boolean stopped;
    private volatile AudioTrack current;

    /** Speech, at the volume of media. */
    public VoicePlayer() {
        this(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setLegacyStreamType(AudioManager.STREAM_MUSIC)
            .build());
    }

    public VoicePlayer(AudioAttributes attributes) {
        this.attributes = attributes;
    }

    /** Plays the sentence and returns when it is over; never call it on the main thread. */
    public void play(byte[] wav) throws IOException {
        play(wav, null);
    }

    /**
     * {@code letters}: every letter of the sentence and how long it is heard, in hundredths of a second, {@code _} for a
     * pause: {@code m7 e10 r6 _12}. Small letters are read as Turkish; a capital names the shape of the mouth itself, for
     * any language: {@code A E I O U}, {@code M} shut lips, {@code F} the lower lip at the teeth, {@code N} another
     * consonant. Null takes them from the file.
     */
    public void play(byte[] wav, String letters) throws IOException {
        if (stopped) return;
        Wav.Pcm pcm = Wav.decode(wav);
        if (pcm == null) throw new IOException("not a PCM WAV file");
        byte[] samples = Wav.pcm16(wav, pcm);
        Speech speech = new Speech(letters != null ? letters : Wav.letters(wav, pcm), samples, pcm.channels, pcm.sampleRate);
        // One piece: every write to a static track begins at its start again.
        byte[] heard = speech.afterLeadIn(samples, pcm.channels);
        AudioTrack track = track(pcm, heard.length);
        try {
            current = track;
            if (stopped) return;
            int written = track.write(heard, 0, heard.length);
            if (written < heard.length) throw new IOException("the device took " + written + " of " + heard.length);
            int frames = heard.length / (2 * pcm.channels);
            long give = SystemClock.elapsedRealtime() + frames * 1000L / pcm.sampleRate + 3000L;
            track.play();
            speech.begin(track);
            while (!stopped && track.getPlaybackHeadPosition() < frames && SystemClock.elapsedRealtime() < give) Thread.sleep(20);
            long tail = SystemClock.elapsedRealtime() + TAIL_MS;
            while (!stopped && speech.unheard() && SystemClock.elapsedRealtime() < tail) Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IllegalStateException e) {
            // stop() may come between any two steps above.
            if (!stopped) throw new IOException("unplayable", e);
        } finally {
            current = null;
            speech.end();
            try {
                track.stop();
            } catch (IllegalStateException ignored) {
                // Never started.
            }
            track.release();
        }
    }

    private AudioTrack track(Wav.Pcm pcm, int bytes) throws IOException {
        int mask = pcm.channels == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
        try {
            return new AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(pcm.sampleRate).setChannelMask(mask).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(bytes)
                .build();
        } catch (UnsupportedOperationException | IllegalArgumentException e) {
            throw new IOException("unplayable", e);
        }
    }

    /** Ends the sentence, from any thread. This player says nothing more; the next answer takes a new one. */
    public void stop() {
        stopped = true;
        AudioTrack track = current;
        if (track == null) return;
        try {
            track.pause();
            track.flush();
        } catch (IllegalStateException ignored) {
            // Already released by the playing thread.
        }
    }
}
