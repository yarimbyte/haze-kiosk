package io.github.yarimbyte.kiosk;

import java.nio.charset.StandardCharsets;

/**
 * Reads the samples of a WAV file: 16, 24 or 32-bit integers or 32-bit float (the common output of neural voices), also
 * when declared through the extensible header.
 */
final class Wav {

    private Wav() {}

    private static final int FORMAT_PCM = 1;
    private static final int FORMAT_FLOAT = 3;
    private static final int FORMAT_EXTENSIBLE = 0xFFFE;

    /** Where the samples of a PCM WAV are and how they are stored. */
    static final class Pcm {
        final int sampleRate;
        final int channels;
        final int offset;
        final int length;
        /** Bits per sample: 16, 24 or 32. */
        final int bits;
        /** 32-bit IEEE float samples rather than integers. */
        final boolean floating;

        Pcm(int sampleRate, int channels, int offset, int length, int bits, boolean floating) {
            this.sampleRate = sampleRate;
            this.channels = channels;
            this.offset = offset;
            this.length = length;
            this.bits = bits;
            this.floating = floating;
        }

        /** Whether the samples are already what the player takes (16-bit integers). */
        boolean isPcm16() {
            return bits == 16 && !floating;
        }
    }

    /**
     * Reads the header of a PCM WAV: walks the chunks, so extra ones before {@code data} are fine. A
     * {@code data} size that is zero, unset or longer than the file means "the rest". Integer PCM of 16, 24
     * and 32 bits and 32-bit float are read, the extensible header too; null for anything else (another
     * encoding, a truncated or foreign file).
     */
    static Pcm decode(byte[] wav) {
        if (wav == null || wav.length < 12 || !tag(wav, 0, "RIFF") || !tag(wav, 8, "WAVE")) return null;
        int rate = 0;
        int channels = 0;
        int bits = 0;
        boolean floating = false;
        boolean known = false;
        int at = 12;
        while (at + 8 <= wav.length) {
            long size = u32(wav, at + 4);
            int body = at + 8;
            if (tag(wav, at, "fmt ") && size >= 16 && body + 16 <= wav.length) {
                int format = u16(wav, body);
                bits = u16(wav, body + 14);
                // The extensible header names the real format in its sub-format GUID.
                if (format == FORMAT_EXTENSIBLE && size >= 40 && body + 26 <= wav.length) format = u16(wav, body + 24);
                floating = format == FORMAT_FLOAT;
                known = (format == FORMAT_PCM && (bits == 16 || bits == 24 || bits == 32)) || (floating && bits == 32);
                channels = u16(wav, body + 2);
                rate = (int) u32(wav, body + 4);
            } else if (tag(wav, at, "data")) {
                int remaining = wav.length - body;
                int length = size == 0 || size > remaining ? remaining : (int) size;
                if (!known || rate < 4000 || rate > 192000 || (channels != 1 && channels != 2)) return null;
                length -= length % ((bits / 8) * channels);
                if (length <= 0) return null;
                return new Pcm(rate, channels, body, length, bits, floating);
            }
            long next = body + size + (size & 1);
            if (next > wav.length) return null;
            at = (int) next;
        }
        return null;
    }

    /**
     * When each letter of the sentence is heard, in a chunk named {@code ltrs} after the samples: {@code m7 e10 r6}; empty
     * when the file does not say.
     */
    static String letters(byte[] wav, Pcm pcm) {
        long at = (long) pcm.offset + pcm.length + (pcm.length & 1);
        while (at + 8 <= wav.length) {
            int here = (int) at;
            long size = u32(wav, here + 4);
            if (at + 8 + size > wav.length) return "";
            if (tag(wav, here, "ltrs")) return new String(wav, here + 8, (int) size, StandardCharsets.UTF_8);
            at += 8 + size + (size & 1);
        }
        return "";
    }

    /** The samples of {@code wav} as 16-bit little-endian integers, converted when they are stored otherwise. */
    static byte[] pcm16(byte[] wav, Pcm pcm) {
        if (pcm.isPcm16()) {
            byte[] same = new byte[pcm.length];
            System.arraycopy(wav, pcm.offset, same, 0, pcm.length);
            return same;
        }
        int width = pcm.bits / 8;
        int count = pcm.length / width;
        byte[] out = new byte[count * 2];
        for (int i = 0; i < count; i++) {
            int from = pcm.offset + i * width;
            int sample;
            if (pcm.floating) {
                float value = Float.intBitsToFloat(u16(wav, from) | (u16(wav, from + 2) << 16));
                if (Float.isNaN(value)) value = 0f;
                sample = Math.round(Math.max(-1f, Math.min(1f, value)) * 32767f);
            } else {
                // 24 and 32-bit integers keep their top sixteen bits.
                sample = (wav[from + width - 1] << 8) | (wav[from + width - 2] & 0xff);
            }
            out[i * 2] = (byte) sample;
            out[i * 2 + 1] = (byte) (sample >> 8);
        }
        return out;
    }

    private static boolean tag(byte[] in, int at, String tag) {
        if (at + tag.length() > in.length) return false;
        for (int i = 0; i < tag.length(); i++) {
            if (in[at + i] != (byte) tag.charAt(i)) return false;
        }
        return true;
    }

    private static int u16(byte[] in, int at) {
        return (in[at] & 0xff) | ((in[at + 1] & 0xff) << 8);
    }

    private static long u32(byte[] in, int at) {
        return (u16(in, at) | ((long) u16(in, at + 2) << 16)) & 0xffffffffL;
    }
}
