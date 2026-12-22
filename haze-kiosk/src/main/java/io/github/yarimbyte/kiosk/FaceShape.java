package io.github.yarimbyte.kiosk;

/**
 * The surface of a face, made of sums only: it is nobody's likeness and needs no picture. {@code x} runs right,
 * {@code y} up and {@code z} toward the viewer; the head is about 2 high. Pure.
 */
final class FaceShape {

    static final float CROWN = 1f;
    static final float CHIN = -1f;
    static final float NECK = -1.5f;
    static final float EYE_X = 0.27f;
    static final float EYE_Y = 0.07f;
    static final float MOUTH_Y = -0.47f;

    private FaceShape() {}

    /** Half the head's width at height {@code y}. */
    static float width(float y) {
        if (y >= 0) return 0.66f * root(1 - pow(y, 2.5f), 2.1f);
        float jaw = y < CHIN ? 0 : 0.66f * root(1 - pow(-y, 3.1f), 1.7f) * (1 + 0.2f * y);
        return Math.max(jaw, y < -0.7f ? 0.31f + 0.22f * pow(Math.max(0, -y - 1.15f) / 0.35f, 2) : 0);
    }

    /** The surface at {@code angle} around the head (0 is the middle of the face); {@code open} is the mouth, 0..1. */
    static float depth(float y, float angle, float open) {
        float w = width(y);
        float x = w * (float) Math.sin(angle);
        boolean neck = y < -0.93f;
        float base = (neck ? 0.32f : 0.86f * root(1 - pow(Math.abs(y), y > 0 ? 2.6f : 4.2f), 2.2f)) * (float) Math.cos(angle);
        if (neck) return base;
        float z = base;
        // Forehead, brows and the hollows of the eyes.
        z += 0.05f * bump(Math.abs(x) - 0.25f, 0.2f, y - 0.24f, 0.07f);
        z -= 0.13f * bump(Math.abs(x) - EYE_X, 0.15f, y - EYE_Y, 0.09f);
        z += 0.05f * bump(Math.abs(x) - EYE_X, 0.09f, y - EYE_Y, 0.05f);
        // The nose grows toward its tip and ends quickly under it.
        float along = clamp((0.2f - y) / 0.42f);
        float under = clamp((y + 0.31f) / 0.09f);
        z += 0.25f * along * under * bell(x / (0.055f + 0.045f * along));
        z += 0.07f * bump(Math.abs(x) - 0.095f, 0.045f, y + 0.2f, 0.05f);
        // Cheekbones, lips and chin.
        z += 0.06f * bump(Math.abs(x) - 0.4f, 0.15f, y + 0.1f, 0.13f);
        float gap = 0.075f * open;
        z += 0.07f * bump(x, 0.15f, y - MOUTH_Y - 0.045f, 0.04f);
        z += 0.08f * bump(x, 0.13f, y - MOUTH_Y + 0.05f + gap, 0.045f);
        z -= (0.045f + 0.14f * open) * bump(x, 0.16f, y - MOUTH_Y + gap / 2, 0.014f + gap / 2);
        z += 0.07f * bump(x, 0.17f, y + 0.8f, 0.12f);
        return z;
    }

    private static float bump(float x, float wide, float y, float high) {
        return bell(x / wide) * bell(y / high);
    }

    private static float bell(float v) {
        return (float) Math.exp(-v * v);
    }

    private static float root(float v, float n) {
        return v <= 0 ? 0 : (float) Math.pow(v, 1 / n);
    }

    private static float pow(float v, float n) {
        return (float) Math.pow(v, n);
    }

    static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }
}
