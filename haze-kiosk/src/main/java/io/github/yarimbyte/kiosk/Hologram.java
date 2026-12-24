package io.github.yarimbyte.kiosk;

import android.annotation.TargetApi;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.json.JSONException;

/**
 * A speaking hologram made by {@code scripts/make-hologram.py} from one clip of a face. {@link FaceView#setHologram} shows
 * one; use this class to draw it in a view of your own: per frame {@link #step}, then {@link #draw}, and {@link #close} at
 * the end. Tell {@link Speech#seenBy} when your view comes on the screen and {@link Speech#unseenBy} when it goes, or the
 * voice does not wait for the lips. The mouth follows the {@link Speech} that is heard. Before Android 13 the figure moves and blinks with its mouth
 * shut. Main thread only.
 */
public final class Hologram {

    /** The loops every hologram has. */
    public static final String IDLE = "idle", TALK = "talk";

    private static final String TAG = "Hologram";
    private static final String SHADER = "haze-kiosk/hologram.agsl";
    /** Seconds from drawing a frame to seeing it, and from the sound's own clock to hearing it: measured on a Galaxy Tab S9 FE+. */
    private static final float SEEN_AFTER = 0.055f;
    /** The mouth leaves its rest within this many seconds. */
    private static final float BEGINS_IN = 0.08f;

    private final HologramData data;
    private final HologramReel reel;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Lit lit;
    private final float[] mouth = new float[Mouth.VALUES];
    private final float[] shut = new float[Mouth.VALUES];
    /** How far the mouth has left its rest for the sentence, 0..1. */
    private float begun;
    /** The expression that is played once; null when none is. */
    private final Expression expression = new Expression();

    /** {@code folder}: where the hologram lies in the assets of your app. */
    public Hologram(AssetManager assets, String folder) throws IOException {
        String from = folder + "/";
        try {
            data = new HologramData(new String(read(assets, from + "hologram.json"), StandardCharsets.UTF_8));
        } catch (JSONException e) {
            throw new IOException("hologram.json: " + e.getMessage(), e);
        }
        for (String loop : data.loops()) {
            List<String> there = Arrays.asList(assets.list(from + loop));
            for (int i = 0; i < data.pictures(loop); i++) {
                String picture = data.picture(loop, i);
                if (!there.contains(picture.substring(loop.length() + 1))) throw new IOException("missing: " + picture);
            }
        }
        lit = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ? lit(assets, from, data) : null;
        reel = new HologramReel(assets, from, data);
        Mouth.closed(shut);
        Mouth.closed(mouth);
    }

    /** Null where the device refuses the shader: this may be the screen a device starts into, it must stand. */
    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    private static Lit lit(AssetManager assets, String folder, HologramData data) throws IOException {
        try {
            return new Lit(assets, folder, data);
        } catch (IllegalArgumentException e) {
            Log.e(TAG, "no shader: " + e.getMessage());
            return null;
        }
    }

    public int width() {
        return data.width;
    }

    public int height() {
        return data.height;
    }

    /** Whether the hologram has this loop, an expression for example. */
    public boolean has(String loop) {
        return data.has(loop);
    }

    /** Shows an expression once, as soon as {@link #IDLE} is asked for; one it does not have is left out. */
    public void play(String name) {
        expression.ask(data.has(name) ? name : null);
    }

    /**
     * Moves on by {@code dt} seconds toward {@code loop}. In {@link #TALK} the mouth follows {@link Speech#current}; while
     * there is none it opens by {@code loud}, 0..1.
     */
    public void step(String loop, float loud, float dt) {
        boolean talks = loop.equals(TALK);
        LoopPlan.Picture<Bitmap> now = reel.plan.shown();
        String shown = now == null ? null : now.loop;
        String over = expression.over(loop, shown, now != null && now.index == data.length(shown) - 1);
        reel.step(data.has(over) ? over : IDLE, dt);
        Speech speech = talks ? Speech.current() : null;
        if (speech == null) {
            begun = 0;
            if (talks) Mouth.open(loud, mouth);
            else Mouth.closed(mouth);
            return;
        }
        float seconds = speech.seconds() + SEEN_AFTER;
        speech.mouth.at(seconds, mouth);
        begun = seconds < -Speech.LEAD_IN ? 0 : Math.min(1, begun + dt / BEGINS_IN);
        for (int i = 0; i < mouth.length; i++) mouth[i] = shut[i] + begun * (mouth[i] - shut[i]);
    }

    /** Whether a waiting picture stands there and nothing fades: what is left when animations are off. */
    public boolean rests() {
        return reel.plan.rests();
    }

    /** Draws the figure into {@code box}. {@code light}: 0..1; {@code band}: how far down it the band of light is, 0..1. */
    public void draw(Canvas canvas, RectF box, float light, float band) {
        // The first picture is opened on another thread.
        if (reel.plan.shown() == null) return;
        light = Math.max(0, Math.min(1, light));
        canvas.save();
        canvas.translate(box.left, box.top);
        canvas.scale(box.width() / data.width, box.height() / data.height);
        if (lit != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            lit.set(reel.plan, light, band * data.height, mouth);
            paint.setShader(lit.shader);
            canvas.drawRect(0, 0, data.width, data.height, paint);
        } else {
            paint.setAlpha(Math.round(255 * light));
            canvas.drawBitmap(reel.plan.shown().bitmap, 0, 0, paint);
        }
        canvas.restore();
    }

    /** Ends the thread that opens the pictures; nothing is drawn after it. */
    public void close() {
        reel.close();
    }

    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    private static final class Lit {

        final RuntimeShader shader;
        private final HologramData data;
        private final float[] pose = new float[6];
        /** Which pictures the shader reads. */
        private long shown;
        private long leaving;

        Lit(AssetManager assets, String folder, HologramData data) throws IOException {
            this.data = data;
            shader = new RuntimeShader(new String(read(assets, SHADER), StandardCharsets.UTF_8));
            input("bends", open(assets, folder + "bends.png"));
            input("shut", open(assets, folder + "mouth/closed.webp"));
            input("wide", open(assets, folder + "mouth/open.webp"));
            input("parts", open(assets, folder + "mouth/parts.png"));
            input("mask", open(assets, folder + "mouth/mask.png"));
            for (int i = 0; i < HologramData.FACE.length; i++) {
                String name = HologramData.FACE[i];
                input("face" + Character.toUpperCase(name.charAt(0)) + name.substring(1), open(assets, folder + "face/" + name + ".png"));
                shader.setFloatUniform(name + "Scale", data.faceScales[i]);
            }
            shader.setFloatUniform("bendGrid", data.bendColumns, (float) Math.ceil(data.height / data.bendStep) + 1);
            shader.setFloatUniform("bendScale", data.bendScale);
            shader.setFloatUniform("bendStep", data.bendStep);
            shader.setFloatUniform("mouthSize", data.mouthSize);
            shader.setFloatUniform("corners", data.corners);
            shader.setFloatUniform("gums", data.gums);
            shader.setFloatUniform("seam", data.seam);
            shader.setFloatUniform("openJaw", data.openJaw);
            shader.setFloatUniform("faceBox", data.faceBox);
            shader.setFloatUniform("faceStep", data.faceStep);
        }

        void set(LoopPlan<Bitmap> plan, float light, float band, float[] mouth) {
            LoopPlan.Picture<Bitmap> now = plan.shown();
            LoopPlan.Picture<Bitmap> before = plan.leaving() == null ? now : plan.leaving();
            // The bitmaps are used over and over: the same one holds another picture later.
            if (now.serial != shown) input("shown", now.bitmap);
            if (before.serial != leaving) input("leaving", before.bitmap);
            shown = now.serial;
            leaving = before.serial;
            float fade = plan.fade();
            shader.setFloatUniform("fade", fade);
            shader.setFloatUniform("light", light);
            shader.setFloatUniform("band", band);
            shader.setFloatUniform("bendAt", data.bend(now.loop, now.index), data.bend(before.loop, before.index));
            float[] a = data.pose(now.loop, now.index);
            float[] b = data.pose(before.loop, before.index);
            for (int i = 0; i < pose.length; i++) pose[i] = b[i] + fade * (a[i] - b[i]);
            // From the picture back to the cut-out.
            float area = pose[0] * pose[4] - pose[1] * pose[3];
            shader.setFloatUniform("toMouthX", pose[4] / area, -pose[1] / area, (pose[1] * pose[5] - pose[2] * pose[4]) / area);
            shader.setFloatUniform("toMouthY", -pose[3] / area, pose[0] / area, (pose[2] * pose[3] - pose[0] * pose[5]) / area);
            float gain = data.gain(before.loop, before.index);
            shader.setFloatUniform("gain", gain + fade * (data.gain(now.loop, now.index) - gain));
            float was = data.moved(before.loop) ? 1 : 0;
            float laid = was + fade * ((data.moved(now.loop) ? 1 : 0) - was);
            shader.setFloatUniform("laid", laid);
            shader.setFloatUniform("width", mouth[Mouth.WIDTH]);
            shader.setFloatUniform("up", mouth[Mouth.UP]);
            shader.setFloatUniform("down", mouth[Mouth.DOWN]);
            shader.setFloatUniform("jaw", mouth[Mouth.JAW]);
            shader.setFloatUniform("share", mouth[Mouth.SHARE]);
            shader.setFloatUniform("roll", mouth[Mouth.ROLL]);
            // A clip hardly shows lips as round as a u: beyond what was measured the face follows only a little.
            float wider = 2 * mouth[Mouth.WIDTH];
            if (wider < 0) wider = 0.1f * Math.max(wider, -27);
            shader.setFloatUniform("face", laid * (mouth[Mouth.UP] + mouth[Mouth.DOWN]), laid * wider, laid * mouth[Mouth.JAW],
                laid * mouth[Mouth.STRESS]);
        }

        private void input(String name, Bitmap picture) {
            BitmapShader from = new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            from.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
            shader.setInputBuffer(name, from);
        }
    }

    private static Bitmap open(AssetManager assets, String path) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        try (InputStream in = assets.open(path)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
            if (bitmap == null) throw new IOException("unreadable: " + path);
            return bitmap;
        }
    }

    private static byte[] read(AssetManager assets, String path) throws IOException {
        try (InputStream in = assets.open(path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return out.toByteArray();
        }
    }
}
