package io.github.yarimbyte.kiosk;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Plays the hologram's loops: {@link LoopPlan} says which picture is next, and it is opened here on a thread of
 * its own while another is shown. Main thread only, apart from the opening.
 */
final class HologramReel {

    private static final String TAG = "Hologram";

    final LoopPlan<Bitmap> plan;
    private final AssetManager assets;
    private final String folder;
    private final HologramData data;
    private final HandlerThread thread = new HandlerThread("hologram");
    private final Handler opener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean closed;

    HologramReel(AssetManager assets, String folder, HologramData data) {
        this.assets = assets;
        this.folder = folder;
        this.data = data;
        List<Bitmap> bitmaps = new ArrayList<>();
        for (int i = 0; i < LoopPlan.PICTURES; i++) bitmaps.add(Bitmap.createBitmap(data.width, data.height, Bitmap.Config.ARGB_8888));
        plan = new LoopPlan<>(bitmaps, data.fps, data::length);
        thread.start();
        opener = new Handler(thread.getLooper());
    }

    /** Moves on by {@code dt} seconds toward {@code loop}. */
    void step(String loop, float dt) {
        LoopPlan.Picture<Bitmap> wanted = plan.step(loop, dt);
        if (wanted == null) return;
        String path = folder + data.picture(wanted.loop, wanted.index);
        opener.post(() -> {
            boolean read = read(wanted.bitmap, path);
            main.post(() -> {
                if (!closed) plan.opened(wanted, read);
            });
        });
    }

    private boolean read(Bitmap into, String path) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inBitmap = into;
        options.inMutable = true;
        options.inScaled = false;
        try (InputStream in = assets.open(path)) {
            return BitmapFactory.decodeStream(in, null, options) == into;
        } catch (IOException | IllegalArgumentException e) {
            Log.w(TAG, "picture not opened: " + e.getClass().getSimpleName());
            return false;
        }
    }

    void close() {
        closed = true;
        thread.quitSafely();
    }
}
