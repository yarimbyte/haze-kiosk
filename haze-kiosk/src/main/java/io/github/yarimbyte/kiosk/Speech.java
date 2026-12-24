package io.github.yarimbyte.kiosk;

import android.media.AudioTimestamp;
import android.media.AudioTrack;

/**
 * The sentence that is being heard, for the face that says it: its letters, how loud it is, and how far it has come.
 * {@link VoicePlayer} sets it from the thread that plays; the screen reads it on the main thread.
 */
public final class Speech {

    /** Seconds between two values of {@link #loudness}. */
    static final float STEP = 0.01f;
    /** Seconds of silence {@link VoicePlayer} plays before a sentence a face says: lips move before their first sound. */
    static final float LEAD_IN = 0.25f;

    /** Seconds from drawing a frame to seeing it, and from the sound's own clock to hearing it: measured on a Galaxy Tab S9 FE+. */
    private static final float SEEN_AFTER = 0.055f;

    private static volatile Speech current;
    /** The view that shows the face; null when none is on the screen. */
    private static volatile Object face;

    /** Worked out before the sentence is heard: on the screen's thread it would cost its first movement. */
    final Mouth mouth;

    private final float length;
    /** {@link #LEAD_IN}, or nothing where only the voice is there: reading aloud without a face gets no pauses from it. */
    private final float leadIn = face != null ? LEAD_IN : 0;
    private final int sampleRate;
    private final AudioTimestamp stamp = new AudioTimestamp();
    private AudioTrack track;

    /** {@code letters}: {@code m7 e10 r6}, each letter and its hundredths of a second, {@code _} a pause; empty when not known. */
    Speech(String letters, byte[] pcm16, int channels, int sampleRate) {
        float[] loudness = loudness(pcm16, channels, sampleRate);
        mouth = Mouth.of(letters, loudness);
        length = loudness.length * STEP;
        this.sampleRate = sampleRate;
    }

    /** A face came on the screen: the voice then waits for its lips. {@link FaceView} says so itself. */
    public static void seenBy(Object view) {
        face = view;
    }

    /** It is gone. A screen that is made anew is there before the old one says so. */
    public static void unseenBy(Object view) {
        if (face == view) face = null;
    }

    /** Null while nothing is heard. */
    public static Speech current() {
        return current;
    }

    synchronized void begin(AudioTrack from) {
        track = from;
        current = this;
    }

    /** How loud it is, 0..1, when a frame drawn now is seen. */
    public float volume() {
        return mouth.volume(seen());
    }

    /** Where the sentence is when a frame drawn now is seen: the lips and all that moves with the voice take this moment. */
    float seen() {
        return seconds() + SEEN_AFTER;
    }

    /** Whether the lips still have something to say: the device has taken the samples before they are heard. */
    boolean unheard() {
        return leadIn > 0 && seconds() < length;
    }

    /** Before the track is released. */
    synchronized void end() {
        track = null;
        if (current == this) current = null;
    }

    /**
     * How much of the sentence has left the speaker, a Bluetooth one's delay included; negative in the lead-in, and
     * endlessly so while the device does not tell yet.
     */
    public synchronized float seconds() {
        if (track == null) return length;
        if (track.getTimestamp(stamp) && stamp.framePosition > 0) {
            return stamp.framePosition / (float) sampleRate + (System.nanoTime() - stamp.nanoTime) / 1e9f - leadIn;
        }
        // What the device has taken is not out yet, and it tells when that is only after a tenth of a second; one that never
        // tells is taken at its word.
        float taken = track.getPlaybackHeadPosition() / (float) sampleRate;
        return taken < 1.5f * LEAD_IN ? Float.NEGATIVE_INFINITY : taken - leadIn;
    }

    /** {@code pcm16} behind its silent lead-in, as it is played. */
    byte[] afterLeadIn(byte[] pcm16, int channels) {
        int lead = 2 * channels * Math.round(leadIn * sampleRate);
        byte[] out = new byte[lead + pcm16.length];
        System.arraycopy(pcm16, 0, out, lead, pcm16.length);
        return out;
    }

    /** Decibels under full scale, every {@link #STEP}. */
    static float[] loudness(byte[] pcm16, int channels, int sampleRate) {
        int step = Math.max(1, Math.round(sampleRate * STEP)) * channels;
        float[] out = new float[pcm16.length / 2 / step];
        for (int i = 0; i < out.length; i++) {
            double sum = 0;
            for (int k = i * step; k < (i + 1) * step; k++) {
                double sample = (short) ((pcm16[2 * k] & 0xff) | (pcm16[2 * k + 1] << 8)) / 32768.0;
                sum += sample * sample;
            }
            out[i] = (float) (20 * Math.log10(Math.sqrt(sum / step) + 1e-5));
        }
        return out;
    }
}
