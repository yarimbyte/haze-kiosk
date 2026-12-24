package io.github.yarimbyte.kiosk;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

/** The letters beside the samples and the loudness. */
public class SpeechTest {

    private static byte[] wav(byte[] samples, String letters, int claimed) {
        byte[] told = letters == null ? new byte[0] : letters.getBytes(StandardCharsets.UTF_8);
        ByteBuffer out = ByteBuffer.allocate(44 + samples.length + (letters == null ? 0 : 8 + told.length + told.length % 2));
        out.order(ByteOrder.LITTLE_ENDIAN);
        out.put("RIFF".getBytes()).putInt(out.capacity() - 8).put("WAVEfmt ".getBytes()).putInt(16);
        out.putShort((short) 1).putShort((short) 1).putInt(48000).putInt(96000).putShort((short) 2).putShort((short) 16);
        out.put("data".getBytes()).putInt(samples.length).put(samples);
        if (letters != null) out.put("ltrs".getBytes()).putInt(claimed < 0 ? told.length : claimed).put(told);
        return out.array();
    }

    @Test
    public void theLettersAreReadAndTheSamplesStayTheSame() {
        byte[] samples = {1, 2, 3, 4};
        byte[] file = wav(samples, "ğ10 _3", -1);
        Wav.Pcm pcm = Wav.decode(file);
        assertEquals("ğ10 _3", Wav.letters(file, pcm));
        assertArrayEquals(samples, Wav.pcm16(file, pcm));
    }

    @Test
    public void aFileWithoutLettersOrWithABrokenChunkSaysNothing() {
        byte[] plain = wav(new byte[4], null, -1);
        assertEquals("", Wav.letters(plain, Wav.decode(plain)));
        for (int size : new int[] {500, 0x7ffffff0}) {
            byte[] broken = wav(new byte[4], "a10", size);
            assertEquals("", Wav.letters(broken, Wav.decode(broken)));
        }
    }

    @Test
    public void aSampleRateNoVoiceHasIsRefused() {
        for (int rate : new int[] {0, 1, 0x7fffffff}) {
            byte[] file = wav(new byte[4], null, -1);
            ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN).putInt(24, rate);
            assertNull(Wav.decode(file));
        }
    }

    @Test
    public void aSentenceAFaceSaysIsHeardBehindItsLeadIn() {
        byte[] samples = {7, 8, 9, 10};
        assertArrayEquals(samples, new Speech("", samples, 2, 48000).afterLeadIn(samples, 2));
        Object old = new Object();
        Object face = new Object();
        Speech.seenBy(old);
        Speech.seenBy(face);
        Speech.unseenBy(old);
        byte[] out = new Speech("", samples, 2, 48000).afterLeadIn(samples, 2);
        Speech.unseenBy(face);
        assertArrayEquals(samples, new Speech("", samples, 2, 48000).afterLeadIn(samples, 2));
        int lead = 4 * Math.round(Speech.LEAD_IN * 48000);
        assertEquals(lead + 4, out.length);
        assertEquals(0, out[lead - 1]);
        assertEquals(7, out[lead]);
    }

    @Test
    public void loudnessIsToldEveryHundredthOfASecond() {
        ByteBuffer samples = ByteBuffer.allocate(2 * 960).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < 960; i++) samples.putShort((short) (i < 480 ? 0 : 16384));
        float[] loudness = Speech.loudness(samples.array(), 1, 48000);
        assertEquals(2, loudness.length);
        assertTrue(loudness[0] < -90);
        assertEquals(-6, loudness[1], 0.1);
    }
}
