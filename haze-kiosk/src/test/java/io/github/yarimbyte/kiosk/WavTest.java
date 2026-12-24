package io.github.yarimbyte.kiosk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

/** The files voices write: other depths, other headers, sizes left open. */
public class WavTest {

    private static final int PCM = 1, FLOAT = 3;

    @Test
    public void aFloatVoiceBecomesSixteenBitSamples() {
        byte[] samples = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putFloat(0).putFloat(1).putFloat(-1).array();
        byte[] wav = wav(FLOAT, 32, 1, samples, false);
        Wav.Pcm pcm = Wav.decode(wav);
        assertTrue(pcm.floating);
        ByteBuffer out = shorts(Wav.pcm16(wav, pcm));
        assertEquals(0, out.getShort());
        assertEquals(32767, out.getShort());
        assertEquals(-32767, out.getShort());
        assertFalse(out.hasRemaining());
    }

    @Test
    public void deeperIntegersKeepTheirTopSixteenBits() {
        byte[] wav24 = wav(PCM, 24, 1, new byte[] { 0x11, 0x22, 0x33, 0x00, 0x00, (byte) 0x80 }, false);
        ByteBuffer out = shorts(Wav.pcm16(wav24, Wav.decode(wav24)));
        assertEquals(0x3322, out.getShort());
        assertEquals((short) 0x8000, out.getShort());
        byte[] wav32 = wav(PCM, 32, 1, new byte[] { 0x00, 0x11, 0x22, 0x33 }, false);
        assertEquals(0x3322, shorts(Wav.pcm16(wav32, Wav.decode(wav32))).getShort());
    }

    @Test
    public void anExtensibleHeaderIsReadByItsSubFormat() {
        Wav.Pcm pcm = Wav.decode(wav(PCM, 16, 2, new byte[400], true));
        assertFalse(pcm.floating);
        assertEquals(24_000, pcm.sampleRate);
        assertEquals(2, pcm.channels);
        assertEquals(400, pcm.length);
        assertTrue(Wav.decode(wav(FLOAT, 32, 1, new byte[400], true)).floating);
    }

    @Test
    public void anOpenSizeOrAnExtraChunkIsStillRead() {
        byte[] open = wav(PCM, 16, 1, new byte[800], false);
        for (int i = 40; i < 44; i++) open[i] = (byte) 0xff;
        assertEquals(800, Wav.decode(open).length);

        byte[] wav = wav(PCM, 16, 1, new byte[800], false);
        byte[] more = ByteBuffer.allocate(wav.length + 12).order(ByteOrder.LITTLE_ENDIAN).put(wav, 0, 36)
            .put("LIST".getBytes(StandardCharsets.US_ASCII)).putInt(4).putInt(0).put(wav, 36, wav.length - 36).array();
        assertEquals(56, Wav.decode(more).offset);
        assertEquals(800, Wav.decode(more).length);
    }

    @Test
    public void whatIsNotAPcmFileIsRefused() {
        assertNull(Wav.decode(null));
        assertNull(Wav.decode(new byte[10]));
        assertNull(Wav.decode("RIFF0000WAVEjunkjunkjunk".getBytes(StandardCharsets.US_ASCII)));
        assertNull(Wav.decode(wav(PCM, 16, 1, new byte[0], false)));
        assertNull(Wav.decode(wav(PCM, 8, 1, new byte[40], false)));
        assertNull(Wav.decode(wav(2, 4, 1, new byte[40], false)));
        assertNull(Wav.decode(wav(PCM, 16, 6, new byte[48], false)));
        assertNull(Wav.decode(wav(FLOAT, 64, 1, new byte[40], false)));
    }

    private static ByteBuffer shorts(byte[] from) {
        return ByteBuffer.wrap(from).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static byte[] wav(int format, int bits, int channels, byte[] samples, boolean extensible) {
        int head = extensible ? 40 : 16;
        ByteBuffer out = ByteBuffer.allocate(28 + head + samples.length).order(ByteOrder.LITTLE_ENDIAN);
        out.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(20 + head + samples.length);
        out.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(head);
        out.putShort((short) (extensible ? 0xFFFE : format)).putShort((short) channels).putInt(24_000);
        out.putInt(24_000 * channels * bits / 8).putShort((short) (channels * bits / 8)).putShort((short) bits);
        // The first two bytes of the sub-format name the real format.
        if (extensible) out.putShort((short) 22).putShort((short) bits).putInt(0).putShort((short) format).put(new byte[14]);
        return out.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(samples.length).put(samples).array();
    }
}
