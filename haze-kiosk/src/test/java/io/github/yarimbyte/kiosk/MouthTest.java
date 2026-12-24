package io.github.yarimbyte.kiosk;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

/** The mouth of a sentence. */
public class MouthTest {

    private static final String MERHABA = "m7 e10 r6 h4 a12 b6 a12 _20 b5 i4 r6 _20 u14 _10";

    private static float[] loud(int length, float decibels) {
        float[] out = new float[length];
        Arrays.fill(out, decibels);
        return out;
    }

    private static float[] at(Mouth mouth, float seconds) {
        float[] values = new float[Mouth.VALUES];
        mouth.at(seconds, values);
        return values;
    }

    private static float gap(Mouth mouth, float seconds) {
        float[] values = at(mouth, seconds);
        return values[Mouth.UP] + values[Mouth.DOWN];
    }

    /** The widest and the narrowest the lips stand open around a sound, when they are at it. */
    private static float[] gaps(Mouth mouth, float from, float to) {
        float[] out = { 99, 0 };
        for (float t = from; t <= to; t += 0.005f) {
            float gap = gap(mouth, t - Mouth.AHEAD);
            out[0] = Math.min(out[0], gap);
            out[1] = Math.max(out[1], gap);
        }
        return out;
    }

    @Test
    public void theLipsShutForEveryMAndBHoweverShort() {
        Mouth mouth = Mouth.of(MERHABA, loud(136, -15));
        for (float[] sound : new float[][] { { 0, 0.07f }, { 0.39f, 0.45f }, { 0.77f, 0.82f } }) {
            assertEquals(0, gaps(mouth, sound[0], sound[1])[0], 0.05);
        }
    }

    @Test
    public void aShortVowelBetweenConsonantsIsStillSeen() {
        assertTrue(gaps(Mouth.of(MERHABA, loud(136, -15)), 0.82f, 0.86f)[1] > 3);
    }

    @Test
    public void anAOpensAndAUIsRound() {
        Mouth mouth = Mouth.of(MERHABA, loud(136, -15));
        assertTrue(gaps(mouth, 0.45f, 0.57f)[1] > 12);
        assertTrue(at(mouth, 1.19f - Mouth.AHEAD)[Mouth.WIDTH] < -9);
    }

    @Test
    public void theLipsPartBeforeTheFirstSoundAndRestAfterTheLast() {
        Mouth mouth = Mouth.of(MERHABA, loud(136, -15));
        assertEquals(0, gap(mouth, -Speech.LEAD_IN), 0.01);
        assertTrue(gaps(mouth, -0.1f + Mouth.AHEAD, Mouth.AHEAD)[1] > 1);
        assertEquals(0, gap(mouth, 1.36f), 1);
        assertEquals(0, gap(mouth, 5), 0);
    }

    @Test
    public void nothingJumps() {
        for (String letters : new String[] { MERHABA, "" }) {
            Mouth mouth = Mouth.of(letters, loud(136, -15));
            float[] before = at(mouth, -0.3f);
            for (float t = -0.3f; t < 1.7f; t += 1 / 60f) {
                float[] now = at(mouth, t);
                for (int k : new int[] { Mouth.WIDTH, Mouth.UP, Mouth.DOWN, Mouth.JAW }) {
                    assertTrue(letters + " " + t, Math.abs(now[k] - before[k]) < 6);
                }
                before = now;
            }
        }
    }

    @Test
    public void aQuietVowelOpensLessThanALoudOne() {
        float[] loudness = loud(60, -12);
        for (int i = 40; i < 60; i++) loudness[i] = -30;
        Mouth mouth = Mouth.of("a20 _20 a20", loudness);
        assertTrue(gaps(mouth, 0, 0.2f)[1] > gaps(mouth, 0.45f, 0.6f)[1] + 3);
    }

    @Test
    public void aVoiceWithoutReadableLettersOpensTheMouthAsLoudAsItIs() {
        float[] loudness = loud(100, -12);
        for (int i = 50; i < 100; i++) loudness[i] = -60;
        for (String letters : new String[] { "", "a", "a1 bx", "m-5 e10" }) {
            Mouth mouth = Mouth.of(letters, loudness);
            assertTrue(gap(mouth, 0.25f) > 5);
            assertEquals(0, gap(mouth, 0.8f), 0.1);
        }
        assertEquals(0, gap(Mouth.of("", new float[0]), 0), 0.1);
    }

    @Test
    public void aCapitalNamesTheShapeForAnyLanguage() {
        Mouth mouth = Mouth.of("M8 A14 F8 U14 _10", loud(54, -15));
        assertEquals(0, gaps(mouth, 0, 0.08f)[0], 0.05);
        assertTrue(gaps(mouth, 0.08f, 0.22f)[1] > 12);
        assertTrue(at(mouth, 0.37f - Mouth.AHEAD)[Mouth.WIDTH] < -9);
    }

    @Test
    public void aVoiceOfWhichOnlyTheLoudnessIsKnownOpensWithIt() {
        float[] quiet = new float[Mouth.VALUES];
        float[] loud = new float[Mouth.VALUES];
        float[] shut = new float[Mouth.VALUES];
        Mouth.open(0, quiet);
        Mouth.open(1, loud);
        Mouth.closed(shut);
        assertArrayEquals(shut, quiet, 0);
        assertTrue(loud[Mouth.UP] + loud[Mouth.DOWN] > 8);
    }
}
