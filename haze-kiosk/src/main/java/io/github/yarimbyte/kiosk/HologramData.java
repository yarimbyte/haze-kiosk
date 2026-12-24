package io.github.yarimbyte.kiosk;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** {@code hologram.json}, which {@code scripts/make-hologram.py} writes beside the pictures. */
final class HologramData {

    /** The movements of the face that go with the mouth, in the order the shader takes their amounts. */
    static final String[] FACE = { "gap", "width", "jaw", "brow" };

    private static final class Played {
        /** After the last picture the loop goes back the way it came; if not, it starts over. */
        boolean returns;
        /** The library moves the mouth of its pictures; an expression has its own. */
        boolean moved;
        float[][] poses;
        float[] gains;
        /** Where the loop's first picture stands in {@code bends.png}. */
        int first;
    }

    final int width;
    final int height;
    final int fps;
    final float bendStep;
    final int bendColumns;
    final float[] bendScale;
    final float[] mouthSize;
    final float[] corners;
    final float[] gums;
    final float[] seam;
    final float openJaw;
    final float[] faceBox;
    final float faceStep;
    /** Per movement of {@link #FACE}: what a full channel of its picture stands for. */
    final float[][] faceScales = new float[FACE.length][];
    private final Map<String, Played> loops = new LinkedHashMap<>();

    HologramData(String json) throws JSONException {
        JSONObject data = new JSONObject(json);
        width = data.getInt("width");
        height = data.getInt("height");
        fps = data.getInt("fps");
        if (width < 1 || height < 1 || fps < 1) throw new JSONException("no size or no fps");
        JSONObject bends = data.getJSONObject("bends");
        bendStep = (float) bends.getDouble("step");
        bendColumns = bends.getInt("columns");
        bendScale = floats(bends.getJSONArray("scale"));
        JSONObject mouth = data.getJSONObject("mouth");
        mouthSize = floats(mouth.getJSONArray("size"));
        corners = floats(mouth.getJSONArray("corners"));
        gums = floats(mouth.getJSONArray("gums"));
        seam = floats(mouth.getJSONArray("seam"));
        openJaw = (float) mouth.getDouble("openJaw");
        JSONObject face = data.getJSONObject("face");
        faceBox = floats(face.getJSONArray("box"));
        faceStep = (float) face.getDouble("step");
        for (int i = 0; i < FACE.length; i++) faceScales[i] = floats(face.getJSONObject("scales").getJSONArray(FACE[i]));
        JSONArray told = data.getJSONArray("loops");
        int first = 0;
        for (int n = 0; n < told.length(); n++) {
            JSONObject from = told.getJSONObject(n);
            Played played = new Played();
            played.returns = from.getBoolean("returns");
            played.moved = from.getBoolean("moved");
            JSONArray poses = from.getJSONArray("poses");
            played.poses = new float[poses.length()][];
            for (int i = 0; i < played.poses.length; i++) played.poses[i] = floats(poses.getJSONArray(i));
            played.gains = floats(from.getJSONArray("gains"));
            boolean whole = played.poses.length > 0 && played.gains.length == played.poses.length;
            for (float[] pose : played.poses) whole &= pose.length == 6;
            if (!whole) throw new JSONException("a loop's poses and gains do not fit");
            played.first = first;
            first += played.poses.length;
            loops.put(from.getString("name"), played);
        }
        if (!has(Hologram.IDLE) || !has(Hologram.TALK)) throw new JSONException("no idle or talk loop");
    }

    boolean has(String loop) {
        return loops.containsKey(loop);
    }

    /** In the order of {@code bends.png}. */
    List<String> loops() {
        return new ArrayList<>(loops.keySet());
    }

    /** How many pictures are shown until the loop is where it began. */
    int length(String loop) {
        Played played = loops.get(loop);
        return played.returns ? Math.max(1, 2 * played.poses.length - 2) : played.poses.length;
    }

    boolean moved(String loop) {
        return loops.get(loop).moved;
    }

    /** Which picture stands at this place of the loop. */
    private int number(String loop, int place) {
        int pictures = loops.get(loop).poses.length;
        return place < pictures ? place : 2 * pictures - 2 - place;
    }

    /** The picture's path in the hologram's folder. */
    String picture(String loop, int place) {
        return String.format(Locale.ROOT, "%s/%03d.webp", loop, number(loop, place));
    }

    /** How many pictures of the loop lie in its folder. */
    int pictures(String loop) {
        return loops.get(loop).poses.length;
    }

    /** From the mouth's cut-out to the picture: the first two rows of a matrix. */
    float[] pose(String loop, int place) {
        return loops.get(loop).poses[number(loop, place)];
    }

    /** How bright the mouth is there. */
    float gain(String loop, int place) {
        return loops.get(loop).gains[number(loop, place)];
    }

    /** The column of {@code bends.png} where the picture's own grid begins. */
    int bend(String loop, int place) {
        return bendColumns * (loops.get(loop).first + number(loop, place));
    }

    private static float[] floats(JSONArray from) throws JSONException {
        float[] out = new float[from.length()];
        for (int i = 0; i < out.length; i++) out[i] = (float) from.getDouble(i);
        return out;
    }
}
