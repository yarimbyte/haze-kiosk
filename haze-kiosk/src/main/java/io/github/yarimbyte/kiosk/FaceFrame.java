package io.github.yarimbyte.kiosk;

import java.util.Arrays;

/**
 * One picture of the face as lines, ready to draw: the slices of its surface sorted by brightness, and the strokes of
 * brows, eyes and mouth. Coordinates are in head halves around the middle of the head, {@code y} down. The arrays are
 * reused, so a frame allocates nothing. Pure.
 */
final class FaceFrame {

    /** How many brightness steps the slices are sorted into. */
    static final int STEPS = 10;
    static final int STROKE_POINTS = 17;
    /** Brow, upper lid and lower lid of both eyes, then the upper lip, the mouth's opening (two) and the lower lip. */
    static final int STROKES = 10;
    static final int UPPER_LID = 2;
    static final int LOWER_LID = 4;
    static final int MOUTH = 6;

    private static final int ROWS = 104;
    private static final int COLUMNS = 44;
    private static final float HALF_TURN = (float) Math.toRadians(104);
    private static final float DISTANCE = 6;

    /** Per step: x1, y1, x2, y2 of each piece of line, {@link #used} floats of it. */
    final float[][] slices = new float[STEPS][ROWS * COLUMNS * 4];
    final int[] used = new int[STEPS];
    /** x, y of each point of each stroke. */
    final float[][] strokes = new float[STROKES][STROKE_POINTS * 2];
    /** The middle of each eye. */
    final float[] eyes = new float[4];

    private static final float TOP = FaceShape.CROWN - 0.004f;
    private static final float ROW = (TOP - FaceShape.NECK) / (ROWS - 1);

    /** The surface is worked out once, with the mouth closed and open; a frame only blends and turns it. */
    private final float[] across = new float[ROWS * COLUMNS];
    private final float[] closed = new float[ROWS * COLUMNS];
    private final float[] opened = new float[ROWS * COLUMNS];
    private final float[][] grid = new float[ROWS][COLUMNS * 3];
    private final float[] point = new float[3];
    private float cosYaw;
    private float sinYaw;
    private float cosPitch;
    private float sinPitch;
    private float open;

    FaceFrame() {
        for (int r = 0; r < ROWS; r++) {
            float y = TOP - ROW * r;
            for (int c = 0; c < COLUMNS; c++) {
                float angle = HALF_TURN * (2f * c / (COLUMNS - 1) - 1);
                across[r * COLUMNS + c] = FaceShape.width(y) * (float) Math.sin(angle);
                closed[r * COLUMNS + c] = FaceShape.depth(y, angle, 0);
                opened[r * COLUMNS + c] = FaceShape.depth(y, angle, 1);
            }
        }
    }

    /**
     * Turns the head by {@code yaw} and {@code pitch} (radians), opens the mouth and the lids (0..1), looks aside by
     * {@code look}, and lights a band at the height {@code scan} with the strength {@code band}.
     */
    void set(float yaw, float pitch, float mouth, float lids, float look, float scan, float band) {
        cosYaw = (float) Math.cos(yaw);
        sinYaw = (float) Math.sin(yaw);
        cosPitch = (float) Math.cos(pitch);
        sinPitch = (float) Math.sin(pitch);
        open = mouth;
        surface(scan, band);
        for (int side = 0; side < 2; side++) eye(side, side == 0 ? -1 : 1, lids, look);
        mouth();
    }

    private void surface(float scan, float band) {
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLUMNS; c++) {
                int i = r * COLUMNS + c;
                turn(across[i], TOP - ROW * r, closed[i] + open * (opened[i] - closed[i]));
                System.arraycopy(point, 0, grid[r], c * 3, 3);
            }
        }
        Arrays.fill(used, 0);
        for (int r = 0; r < ROWS - 1; r++) {
            float y = TOP - ROW * r;
            float fade = FaceShape.clamp((y - FaceShape.NECK) / 0.6f);
            float near = (y - scan) / 0.08f;
            float glow = band * (float) Math.exp(-near * near);
            for (int c = 0; c < COLUMNS - 1; c++) piece(grid[r], grid[r + 1], c * 3, fade, glow);
        }
    }

    private void piece(float[] row, float[] below, int at, float fade, float glow) {
        float ax = row[at + 3] - row[at];
        float ay = row[at + 4] - row[at + 1];
        float az = row[at + 5] - row[at + 2];
        float bx = below[at] - row[at];
        float by = below[at + 1] - row[at + 1];
        float bz = below[at + 2] - row[at + 2];
        float nx = by * az - bz * ay;
        float ny = bz * ax - bx * az;
        float nz = bx * ay - by * ax;
        float size = (float) Math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-6f;
        nx /= size;
        ny /= size;
        nz /= size;
        // The far side of the head.
        if (nz < 0.02f) return;
        float lit = Math.max(0, -0.45f * nx + 0.45f * ny + 0.77f * nz);
        float rim = (1 - nz) * (1 - nz) * (1 - nz);
        float light = fade * Math.min(1, 0.08f + 0.75f * lit * lit * lit + 0.45f * rim + 0.5f * glow);
        int into = Math.min(STEPS - 1, (int) (light * STEPS));
        float[] out = slices[into];
        int n = used[into];
        put(out, n, row, at);
        put(out, n + 2, row, at + 3);
        used[into] = n + 4;
    }

    private void eye(int side, int sign, float lids, float look) {
        for (int i = 0; i < STROKE_POINTS; i++) {
            float u = 2f * i / (STROKE_POINTS - 1) - 1;
            float arch = 1 - u * u;
            float x = sign * FaceShape.EYE_X + u * 0.12f;
            float outward = u * sign;
            onFace(side, i, x * 1.02f, FaceShape.EYE_Y + 0.155f + 0.03f * arch + 0.012f * outward);
            float lower = FaceShape.EYE_Y - 0.032f * arch + 0.012f * outward;
            onFace(LOWER_LID + side, i, x, lower);
            onFace(UPPER_LID + side, i, x, lower + 0.088f * lids * arch);
        }
        int middle = STROKE_POINTS / 2;
        float[] upper = strokes[UPPER_LID + side];
        float[] lower = strokes[LOWER_LID + side];
        eyes[2 * side] = (upper[2 * middle] + lower[2 * middle]) / 2 + look * 0.035f;
        eyes[2 * side + 1] = lower[2 * middle + 1] - 0.043f;
    }

    private void mouth() {
        for (int i = 0; i < STROKE_POINTS; i++) {
            float u = 2f * i / (STROKE_POINTS - 1) - 1;
            float arch = 1 - u * u;
            float x = u * (0.185f - 0.03f * open);
            float corner = FaceShape.MOUTH_Y + 0.012f * u * u;
            // The upper lip dips in the middle.
            float bow = 0.05f * (float) Math.sqrt(arch) - 0.014f * (float) Math.exp(-u * u * 40);
            onFace(MOUTH, i, x, corner + bow);
            onFace(MOUTH + 1, i, x, corner + 0.008f * open * arch);
            onFace(MOUTH + 2, i, x, corner - 0.1f * open * arch);
            onFace(MOUTH + 3, i, x, corner - (0.06f + 0.1f * open) * (float) Math.sqrt(arch));
        }
    }

    private void onFace(int stroke, int i, float x, float y) {
        float angle = (float) Math.asin(Math.max(-1, Math.min(1, x / FaceShape.width(y))));
        turn(x, y, FaceShape.depth(y, angle, 0) + 0.01f);
        put(strokes[stroke], 2 * i, point, 0);
    }

    private void turn(float x, float y, float z) {
        float aside = x * cosYaw + z * sinYaw;
        float toward = z * cosYaw - x * sinYaw;
        point[0] = aside;
        point[1] = y * cosPitch - toward * sinPitch;
        point[2] = y * sinPitch + toward * cosPitch;
    }

    private static void put(float[] out, int to, float[] from, int at) {
        float near = DISTANCE / (DISTANCE - from[at + 2]);
        out[to] = from[at] * near;
        out[to + 1] = -from[at + 1] * near;
    }
}
