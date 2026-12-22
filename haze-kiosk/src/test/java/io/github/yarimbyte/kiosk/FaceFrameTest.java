package io.github.yarimbyte.kiosk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FaceFrameTest {

    private static float lowest(float[] stroke) {
        return stroke[2 * (FaceFrame.STROKE_POINTS / 2) + 1];
    }

    @Test
    public void everyPieceIsARealPlaceOnTheScreen() {
        FaceFrame frame = new FaceFrame();
        for (float turn = -0.5f; turn <= 0.5f; turn += 0.25f) {
            frame.set(turn, turn / 2, 1, 1, 1, 0, 1);
            int pieces = 0;
            for (int i = 0; i < FaceFrame.STEPS; i++) {
                pieces += frame.used[i] / 4;
                for (int k = 0; k < frame.used[i]; k++) assertTrue(Math.abs(frame.slices[i][k]) < 2.5f);
            }
            assertTrue(pieces > 2000);
        }
    }

    @Test
    public void theMouthOpensAndTheLidsClose() {
        FaceFrame frame = new FaceFrame();
        frame.set(0, 0, 0, 1, 0, 0, 0);
        assertEquals(lowest(frame.strokes[FaceFrame.MOUTH + 1]), lowest(frame.strokes[FaceFrame.MOUTH + 2]), 0.001f);
        float lip = lowest(frame.strokes[FaceFrame.MOUTH + 3]);
        frame.set(0, 0, 1, 0, 0, 0, 0);
        assertTrue(lowest(frame.strokes[FaceFrame.MOUTH + 3]) > lip + 0.05f);
        assertEquals(lowest(frame.strokes[FaceFrame.UPPER_LID]), lowest(frame.strokes[FaceFrame.LOWER_LID]), 0.001f);
    }
}
