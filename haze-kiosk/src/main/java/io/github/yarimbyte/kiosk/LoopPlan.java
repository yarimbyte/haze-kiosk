package io.github.yarimbyte.kiosk;

import java.util.ArrayDeque;

/**
 * Which picture of the hologram's loops stands on the screen, over a few bitmaps used over and over. A picture
 * that is late is waited for; the loop never jumps to catch up. When the loop changes, the last picture of the one before
 * stays to fade from. Pure; {@code B} is what holds a picture.
 */
final class LoopPlan<B> {

    static final class Picture<B> {
        final B bitmap;
        String loop;
        /** Its place in the loop. */
        int index;
        /** Another one for every picture opened, from 1. */
        long serial;

        private Picture(B bitmap) {
            this.bitmap = bitmap;
        }
    }

    interface Lengths {
        int of(String loop);
    }

    static final float FADE_SECONDS = 0.25f;
    /** Shown, fading out, waiting to be shown, and one the screen may still be reading. */
    static final int PICTURES = 4;

    private final Lengths lengths;
    private final float due;
    private final ArrayDeque<Picture<B>> free = new ArrayDeque<>();
    private Picture<B> shown;
    private Picture<B> leaving;
    private Picture<B> next;
    private boolean opening;
    private long opened;
    private float shownFor;
    private float fade = 1;

    LoopPlan(Iterable<B> bitmaps, int fps, Lengths lengths) {
        this.lengths = lengths;
        due = 1f / fps;
        for (B bitmap : bitmaps) free.add(new Picture<>(bitmap));
    }

    /** Moves on by {@code dt} seconds toward {@code loop}. Returns the picture to open now, or null; then {@link #opened}. */
    Picture<B> step(String loop, float dt) {
        shownFor += dt;
        if (fade < 1) {
            fade = Math.min(1, fade + dt / FADE_SECONDS);
            if (fade == 1) {
                free.add(leaving);
                leaving = null;
            }
        }
        if (next != null && !next.loop.equals(loop)) {
            free.add(next);
            next = null;
        }
        if (next != null && (shown == null || shownFor >= due) && (next.loop.equals(loopShown()) || leaving == null)) {
            if (shown != null && !shown.loop.equals(next.loop)) {
                leaving = shown;
                fade = 0;
            } else if (shown != null) {
                free.add(shown);
            }
            shown = next;
            next = null;
            // What is over the picture's time belongs to the next one, or a 60 Hz screen would slow the loop.
            shownFor = shownFor < 2 * due ? shownFor - due : 0;
        }
        if (next != null || opening || free.isEmpty()) return null;
        opening = true;
        Picture<B> into = free.poll();
        into.index = loop.equals(loopShown()) ? (shown.index + 1) % lengths.of(loop) : 0;
        into.loop = loop;
        return into;
    }

    /** The picture {@link #step} asked for is in its bitmap, or could not be read. */
    void opened(Picture<B> picture, boolean read) {
        opening = false;
        if (!read) {
            free.add(picture);
            return;
        }
        picture.serial = ++opened;
        next = picture;
    }

    private String loopShown() {
        return shown == null ? null : shown.loop;
    }

    /** Whether a waiting picture stands there and nothing fades: what is left when animations are off. */
    boolean rests() {
        return Hologram.IDLE.equals(loopShown()) && leaving == null;
    }

    /** Null until the first picture is open. */
    Picture<B> shown() {
        return shown;
    }

    /** The picture {@link #shown} fades in over; null when nothing fades. */
    Picture<B> leaving() {
        return leaving;
    }

    float fade() {
        return fade;
    }
}
