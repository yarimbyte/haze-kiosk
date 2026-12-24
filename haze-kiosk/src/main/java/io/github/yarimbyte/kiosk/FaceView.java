package io.github.yarimbyte.kiosk;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;
import java.io.IOException;

/**
 * The backdrop of a home screen, drawn by sums alone: a face of light inside slowly turning rings, and a line that moves
 * with a voice. It shows what your app is doing: {@link State} says what,
 * {@link #setLevel} how loud the voice is. It listens, thinks and says nothing by itself. It draws only while it is on
 * the screen, and stands still when animations are off in the system settings. {@link #setHologram} puts a speaking
 * hologram in the face's place. A sentence played by {@link VoicePlayer} moves the mouth by itself.
 */
public final class FaceView extends View {

    public enum State { IDLE, LISTENING, THINKING, SPEAKING }

    private static final int ICE = 0xFF7FD0F7;
    private static final int PALE = 0xFFC4F0FF;
    private static final int NIGHT = 0xFF050B13;
    private static final int GLOW = 0xFF0C2236;
    /** Everything is placed on a screen this high and scaled to the real one. */
    private static final float HEIGHT = 720;
    private static final float NARROWEST = 560;
    private static final float CENTRE = 252;
    private static final float HEAD_Y = 238;
    private static final float HEAD = 196;
    private static final float VOICE_LINE = 584;
    /** The hologram is this wide; its face sits this far down the screen. */
    private static final float HOLOGRAM = 474;
    private static final float HOLOGRAM_Y = -48;
    /** The loop for thinking, where the hologram has one. */
    private static final String THINK = "think";
    private static final long CALM_FRAME_MS = 33;
    private static final float[] STROKE_WIDTH = { 3, 3, 2.4f, 2.4f, 1.2f, 1.2f, 1.8f, 1.6f, 1.6f, 1.8f };
    private static final float[] STROKE_LIGHT = { 0.55f, 0.55f, 0.95f, 0.95f, 0.6f, 0.6f, 0.7f, 0.8f, 0.8f, 0.7f };

    private final FaceFrame frame = new FaceFrame();
    private final Paint background = new Paint(Paint.DITHER_FLAG);
    private final Paint scrim = new Paint(Paint.DITHER_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iris = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float[] ticks = new float[72 * 4];
    private final RectF box = new RectF();
    private State state = State.IDLE;
    private float level = -1;
    private long lastFrame;
    private float seconds;
    private float spin;
    private float thinking;
    private float speaking;
    private float listening;
    private float mouth;
    private float wave;
    private float unit;
    private float voiceLine = -1;
    /** Where the hologram lies in the assets; null for the face drawn by code. */
    private String folder;
    /** Open only while the view is in a window. */
    private Hologram hologram;
    /** The expression asked for before the hologram was open. */
    private String asked;

    public FaceView(Context context) {
        this(context, null);
    }

    public FaceView(Context context, AttributeSet attrs) {
        super(context, attrs);
        line.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 72; i++) {
            double angle = Math.toRadians(5 * i);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            float end = i % 6 == 0 ? 255 : 250;
            ticks[4 * i] = 246 * cos;
            ticks[4 * i + 1] = 246 * sin;
            ticks[4 * i + 2] = end * cos;
            ticks[4 * i + 3] = end * sin;
        }
        iris.setShader(new RadialGradient(0, 0, 0.07f, new int[] { Color.WHITE, 0xFFC0F2FF, 0xCC59BFFF, 0x004DB3FF },
            new float[] { 0, 0.22f, 0.55f, 1 }, Shader.TileMode.CLAMP));
    }

    /** What the app is doing now. */
    public void setState(State now) {
        if (state == now) return;
        state = now;
        level = -1;
        invalidate();
    }

    /** How loud the voice is, 0..1, while listening or speaking. A sentence played by
     * {@link VoicePlayer} needs no telling. Never told, the face of lines moves its mouth in
     * a rhythm of its own and the hologram keeps it shut. */
    public void setLevel(float now) {
        level = FaceShape.clamp(now);
    }

    /**
     * Shows the hologram in this folder of your assets instead of the face drawn by code; null brings that one back. The
     * folder is made by {@code scripts/make-hologram.py}.
     */
    public void setHologram(String assets) {
        folder = assets;
        closeHologram();
        if (isAttachedToWindow()) openHologram();
        invalidate();
    }

    /** Shows an expression of the hologram once, such as {@code smile}, as soon as nobody speaks or thinks. */
    public void show(String expression) {
        if (hologram == null) asked = folder == null ? null : expression;
        else if (ValueAnimator.areAnimatorsEnabled()) hologram.play(expression);
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        openHologram();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        closeHologram();
    }

    private void openHologram() {
        if (folder == null || hologram != null) return;
        try {
            hologram = new Hologram(getContext().getAssets(), folder);
            if (asked != null) show(asked);
            asked = null;
        } catch (IOException e) {
            // A home screen must stand: the face drawn by code does.
            Log.e("FaceView", "no hologram: " + e.getMessage());
        }
    }

    private void closeHologram() {
        if (hologram != null) hologram.close();
        hologram = null;
    }

    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        if (isVisible) Speech.seenBy(this);
        else Speech.unseenBy(this);
    }

    /** Where the voice line runs, in pixels from the top: just above your buttons, for example. */
    public void setVoiceLine(float y) {
        voiceLine = y;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        unit = Math.min(h / HEIGHT, w / NARROWEST);
        background.setShader(new RadialGradient(w / 2f, top() + CENTRE * unit, Math.max(w, h) * 0.55f,
            new int[] { GLOW, 0xFF060D16, NIGHT }, new float[] { 0, 0.7f, 1 }, Shader.TileMode.CLAMP));
        float from = top() + 400 * unit;
        scrim.setShader(new LinearGradient(0, from, 0, from + 170 * unit, NIGHT & 0xFFFFFF, NIGHT, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        boolean animated = ValueAnimator.areAnimatorsEnabled();
        long now = System.nanoTime();
        // A gap (the screen was away) is not caught up in one jump.
        float passed = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1e9f);
        float dt = animated ? passed : 0;
        lastFrame = now;
        step(dt, animated);

        canvas.drawRect(0, 0, getWidth(), getHeight(), background);
        canvas.save();
        canvas.translate(getWidth() / 2f, top());
        canvas.scale(unit, unit);
        rings(canvas);
        // With animations off it still has to come to rest.
        if (hologram != null) hologram(canvas, passed, animated);
        voiceRings(canvas);
        if (hologram == null) face(canvas);
        canvas.restore();
        canvas.drawRect(0, top() + 400 * unit, getWidth(), getHeight(), scrim);
        voiceLine(canvas, voiceLine >= 0 ? voiceLine : top() + VOICE_LINE * unit);

        if (!animated) {
            // The still picture is opened on another thread: look again until it is there.
            if (hologram != null && !hologram.rests()) postInvalidateDelayed(CALM_FRAME_MS);
            return;
        }
        if (state == State.IDLE && thinking + speaking + listening + wave < 0.03f) postInvalidateDelayed(CALM_FRAME_MS);
        else postInvalidateOnAnimation();
    }

    private void hologram(Canvas canvas, float dt, boolean animated) {
        String loop = !animated ? Hologram.IDLE : state == State.SPEAKING ? Hologram.TALK : state == State.THINKING ? THINK : Hologram.IDLE;
        if (animated || !hologram.rests()) hologram.step(loop, mouth, dt);
        float height = HOLOGRAM * hologram.height() / hologram.width();
        float top = HOLOGRAM_Y + 3 * wave(0.14f) - 3 * mouth;
        box.set(-HOLOGRAM / 2, top, HOLOGRAM / 2, top + height);
        float light = 0.82f + 0.18f * mouth + 0.06f * listening + 0.05f * thinking * wave(0.7f);
        hologram.draw(canvas, box, light, seconds * 0.12f % 1);
    }

    private void face(Canvas canvas) {
        float yaw = 0.1f * wave(0.07f) + thinking * 0.24f * wave(0.11f) + speaking * 0.06f * wave(0.4f);
        float pitch = 0.05f + 0.02f * wave(0.13f) - 0.13f * thinking + speaking * 0.025f * wave(0.9f);
        float scan = 0.9f - 2.2f * ((seconds * 0.45f) % 1f);
        frame.set(yaw, pitch, mouth, lids(), thinking * wave(0.11f), scan, thinking);

        canvas.translate(0, HEAD_Y + 3 * wave(0.14f));
        canvas.scale(HEAD, HEAD);
        slices(canvas);
        eyes(canvas);
        opening(canvas);
        line.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < FaceFrame.STROKES; i++) {
            trace(frame.strokes[i]);
            line.setStrokeWidth(STROKE_WIDTH[i] / 240);
            line.setColor(alpha(PALE, STROKE_LIGHT[i]));
            canvas.drawPath(path, line);
        }
    }

    /** A tall screen has room above the face. */
    private float top() {
        return Math.max(0, (getHeight() - HEIGHT * unit) * 0.25f);
    }

    private void step(float dt, boolean animated) {
        seconds += dt;
        float soft = animated ? 1 - (float) Math.exp(-4 * dt) : 1;
        thinking += ((state == State.THINKING ? 1 : 0) - thinking) * soft;
        speaking += ((state == State.SPEAKING ? 1 : 0) - speaking) * soft;
        listening += ((state == State.LISTENING ? 1 : 0) - listening) * soft;
        spin = (spin + dt * (4 + 66 * thinking + 10 * speaking)) % 360;
        Speech speech = Speech.current();
        // Two unrelated rhythms read as syllables. A hologram's lips are too real for it: they wait for the voice.
        float rhythm = hologram != null ? 0 : Math.abs(wave(2.3f)) * (0.45f + 0.55f * Math.abs(wave(0.83f)));
        float target = state != State.SPEAKING ? 0 : speech != null ? speech.volume() : level >= 0 ? level : rhythm;
        wave += (loudness() - wave) * (animated ? 1 - (float) Math.exp(-10 * dt) : 1);
        mouth += (target - mouth) * (animated ? 1 - (float) Math.exp(-18 * dt) : 1);
    }

    /** A voice moves the line: the one that is heard, or the one that speaks. */
    private float loudness() {
        if (state == State.SPEAKING) return 0.3f + 0.6f * mouth;
        if (state == State.LISTENING) return level >= 0 ? 0.15f + 0.85f * level : 0.3f + 0.2f * wave(0.6f);
        return 0;
    }

    private float lids() {
        float since = seconds % 4.3f;
        float blink = since < 0.16f ? Math.abs(since / 0.08f - 1) : 1;
        return blink * (1 - 0.45f * thinking) * (1 + 0.12f * listening);
    }

    private void slices(Canvas canvas) {
        line.setStrokeCap(Paint.Cap.BUTT);
        line.setStrokeWidth(1.5f / 240);
        for (int i = 0; i < FaceFrame.STEPS; i++) {
            float light = (i + 0.6f) / FaceFrame.STEPS;
            line.setColor(Color.argb(Math.round(255 * light), Math.round(107 + 89 * light), Math.round(199 + 38 * light), 255));
            canvas.drawLines(frame.slices[i], 0, frame.used[i], line);
        }
    }

    private void eyes(Canvas canvas) {
        for (int side = 0; side < 2; side++) {
            trace(frame.strokes[FaceFrame.UPPER_LID + side]);
            back(frame.strokes[FaceFrame.LOWER_LID + side]);
            fill.setColor(0xE6040E18);
            canvas.drawPath(path, fill);
            canvas.save();
            canvas.clipPath(path);
            canvas.translate(frame.eyes[2 * side], frame.eyes[2 * side + 1]);
            canvas.drawCircle(0, 0, 0.07f, iris);
            canvas.restore();
        }
    }

    private void opening(Canvas canvas) {
        trace(frame.strokes[FaceFrame.MOUTH + 1]);
        back(frame.strokes[FaceFrame.MOUTH + 2]);
        fill.setColor(0xEB030910);
        canvas.drawPath(path, fill);
    }

    private void rings(Canvas canvas) {
        float a = 0.8f + 0.2f * Math.max(thinking, speaking);
        line.setStrokeCap(Paint.Cap.ROUND);
        canvas.save();
        canvas.translate(0, CENTRE);
        arc(canvas, 262, spin + 168, 37, 3, 0.75f * a);
        arc(canvas, 262, spin - 24, 36, 3, 0.75f * a);
        arc(canvas, 322, spin + 140, 92, 1.2f, 0.18f * a);
        arc(canvas, 322, spin - 52, 92, 1.2f, 0.18f * a);
        arc(canvas, 232, 150 - 2 * spin, 100, 1.5f, 0.5f * a);
        arc(canvas, 232, 292 - 2 * spin, 100, 1.5f, 0.5f * a);
        arc(canvas, 420, 150 - 2 * spin, 64, 1, 0.09f * a);
        arc(canvas, 420, -34 - 2 * spin, 64, 1, 0.09f * a);
        line.setStrokeWidth(1);
        line.setColor(alpha(ICE, 0.32f * a));
        canvas.drawLines(ticks, line);
        canvas.restore();
    }

    /** A voice leaves the face on both sides, or comes in while it listens. */
    private void voiceRings(Canvas canvas) {
        float voice = Math.max(speaking, listening);
        if (voice < 0.02f) return;
        canvas.save();
        canvas.translate(0, CENTRE + 20);
        for (int i = 0; i < 3; i++) {
            float age = (seconds * 0.7f + i / 3f) % 1f;
            float out = speaking > listening ? age : 1 - age;
            float radius = 165 + 150 * out;
            float a = voice * (1 - out) * Math.min(1, out * 6) * (0.45f + 0.4f * wave);
            arc(canvas, radius, -24, 48, 2.5f, a);
            arc(canvas, radius, 156, 48, 2.5f, a);
        }
        canvas.restore();
    }

    private void arc(Canvas canvas, float radius, float from, float sweep, float width, float a) {
        line.setStrokeWidth(width);
        line.setColor(alpha(ICE, a));
        box.set(-radius, -radius, radius, radius);
        canvas.drawArc(box, from, sweep, false, line);
    }

    private void voiceLine(Canvas canvas, float y) {
        int w = getWidth();
        float half = w / 2f;
        for (int k = 0; k < 4; k++) {
            line.setStrokeWidth((1.3f + 0.9f * wave) * unit);
            line.setColor(alpha(ICE, 0.5f + 0.45f * wave - k * 0.13f));
            if (wave < 0.01f) {
                canvas.drawLine(0, y, w, y, line);
                return;
            }
            float height = wave * (50 - k * 9) * unit;
            float drift = seconds * (4 - k * 0.7f);
            path.rewind();
            path.moveTo(0, y);
            for (float x = 6 * unit; x <= w; x += 6 * unit) {
                float u = (x - half) / half;
                // Strong beside the button in the middle, quiet behind it and at the edges.
                double room = Math.exp(-u * u * 5) * (1 - Math.exp(-u * u * 90));
                double swing = Math.sin(x / unit / (17 + k * 6) - Math.signum(u) * drift + k * 1.7) * Math.cos(x / unit / 53 + k);
                path.lineTo(x, y + (float) (height * room * swing));
            }
            canvas.drawPath(path, line);
        }
    }

    private void trace(float[] points) {
        path.rewind();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
    }

    private void back(float[] points) {
        for (int i = points.length - 2; i >= 0; i -= 2) path.lineTo(points[i], points[i + 1]);
        path.close();
    }

    private float wave(float hz) {
        return (float) Math.sin(2 * Math.PI * hz * seconds);
    }

    private static int alpha(int color, float a) {
        return (color & 0xFFFFFF) | Math.round(255 * FaceShape.clamp(a)) << 24;
    }
}
