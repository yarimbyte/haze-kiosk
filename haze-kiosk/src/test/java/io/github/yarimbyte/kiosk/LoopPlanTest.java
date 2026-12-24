package io.github.yarimbyte.kiosk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** Which picture of the hologram stands there, and that none on the screen is ever written over. */
public class LoopPlanTest {

    private static final String IDLE = Hologram.IDLE, TALK = Hologram.TALK;
    private static final float FRAME = 1 / 60f;
    private final LoopPlan<String> plan = new LoopPlan<>(List.of("a", "b", "c", "d"), 24, loop -> loop.equals(IDLE) ? 5 : 8);

    /** One frame of the screen; the picture asked for is there at once. */
    private void frame(String loop) {
        LoopPlan.Picture<String> wanted = plan.step(loop, FRAME);
        if (wanted == null) return;
        assertNotSame(plan.shown(), wanted);
        assertNotSame(plan.leaving(), wanted);
        plan.opened(wanted, true);
    }

    @Test
    public void theLoopGoesOnPictureByPictureInItsOwnTime() {
        frame(IDLE);
        frame(IDLE);
        int before = plan.shown().index;
        int changes = 0;
        for (int i = 0; i < 120; i++) {
            frame(IDLE);
            if (plan.shown().index == before) continue;
            assertEquals((before + 1) % 5, plan.shown().index);
            before = plan.shown().index;
            changes++;
        }
        assertEquals(48, changes, 1);
    }

    @Test
    public void anotherLoopFadesInFromItsFirstPicture() {
        for (int i = 0; i < 30; i++) frame(IDLE);
        LoopPlan.Picture<String> last = plan.shown();
        while (plan.shown().loop.equals(IDLE)) {
            last = plan.shown();
            frame(TALK);
        }
        assertSame(last, plan.leaving());
        assertEquals(0, plan.shown().index);
        float fade = plan.fade();
        for (int i = 0; i < 20; i++) {
            frame(TALK);
            assertTrue(plan.fade() >= fade);
            fade = plan.fade();
        }
        assertEquals(1, fade, 0);
        assertNull(plan.leaving());
    }

    @Test
    public void changingItsMindInAFadeWritesOverNothingShown() {
        for (int i = 0; i < 600; i++) frame(i / 7 % 2 == 0 ? IDLE : TALK);
        for (int i = 0; i < 60; i++) frame(IDLE);
        assertTrue(plan.rests());
    }

    @Test
    public void aPictureThatCannotBeReadIsAskedForAgain() {
        LoopPlan.Picture<String> wanted = plan.step(IDLE, FRAME);
        assertNull(plan.step(IDLE, FRAME));
        plan.opened(wanted, false);
        assertNull(plan.shown());
        assertEquals(0, plan.step(IDLE, FRAME).index);
    }
}
