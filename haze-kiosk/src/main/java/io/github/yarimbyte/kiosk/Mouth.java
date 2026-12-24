package io.github.yarimbyte.kiosk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * How the mouth moves with one sentence. Turkish is read as it is written, so a small letter is a mouth: closed for m, b
 * and p, open for a, round for o. Another language names the mouth itself with a capital: {@code A E I O U}, {@code M} shut
 * lips, {@code F} the lower lip at the teeth, {@code N} any other consonant. Every letter pulls the lips toward its shape
 * around the moment it is heard and the pulls overlap, which makes one flow; on top of it the lips and the tongue shut
 * briefly and surely, or a short m between two vowels would be swallowed. A voice that does not tell its letters opens the
 * mouth as loud as it is. The whole sentence is worked out once. Pure.
 */
final class Mouth {

    /** What the lips and the chin do, in pixels of the picture; {@link #SHARE} of the mouth's width opens. */
    static final int WIDTH = 0, UP = 1, DOWN = 2, JAW = 3, SHARE = 4, ROLL = 5;
    /** How much the voice stresses this moment, 0..1. */
    static final int STRESS = 6;
    static final int VALUES = 7;

    /** The lips are at a sound before it is heard. */
    static final float AHEAD = 0.095f;

    private static final String SHAPES = "AEIOUFMN_";
    private static final int OPEN = 0, RESTING = 7, SHUT = 8;
    /** Per shape, in the order of the values above: half of the width, the upper lip, the lower one, chin, share, roll. */
    private static final float[][] LIPS = {
        { 1, 6.5f, 13, 8.5f, 0.86f, 0 },
        { 3, 6.5f, 9.5f, 6, 0.88f, 0 },
        { 4.5f, 6, 7.5f, 3, 0.9f, 0 },
        { -8, 3.5f, 13, 8.5f, 0.74f, 0.14f },
        { -13.5f, 2, 8.5f, 5, 0.62f, 0.24f },
        { 0, 5, 0.5f, 1, 0.85f, -0.1f },
        { -1, -2, -3.5f, -0.5f, 0.85f, -0.12f },
        { 1, 3, 4, 2, 0.86f, 0 },
        { 0, 0, 0, 0, 0.85f, 0 },
    };

    private static final float STEP = Speech.STEP;
    /** Lips have weight: the flow is smoothed over about this many steps. */
    private static final float SOFT = 2.2f;
    private static final float LOUDNESS_RANGE = 22;
    /** From a pause this long on the face breathes in before it goes on. */
    private static final float BREATH_AFTER = 0.15f;
    /** The mouth leaves its rest within this time when the voice's lead-in starts. */
    private static final float EASE = 0.08f;

    private static final class Pull {
        int shape;
        /** How far toward the shape, 0..1; the rest of the way is the resting mouth. */
        float amount;
        float strength;
        float centre;
        float reach;
        /** The way to a sound is longer than the way from it. */
        float before = 1;
        float after = 1;
    }

    /** A moment the mouth is shut, or nearly: {@code depth} of its opening is taken away. */
    private record Closure(float centre, float depth, float reach) {}

    private final List<Pull> pulls = new ArrayList<>();
    private final List<Closure> closures = new ArrayList<>();
    private final float[] loudness;
    private final float loudest;
    /** The values every {@link #STEP}, from the lead-in's start on. */
    private final float[][] curve;

    private Mouth(String letters, float[] loudness) {
        this.loudness = loudness;
        float[] sorted = loudness.clone();
        Arrays.sort(sorted);
        loudest = sorted.length == 0 ? 0 : sorted[(int) (0.92f * (sorted.length - 1))];
        float at = 0;
        List<Float> breaths = new ArrayList<>(List.of(0f));
        if (!letters.isEmpty()) {
            for (String part : letters.split(" ")) {
                char letter = part.charAt(0);
                int hundredths = Integer.parseInt(part.substring(1));
                if (hundredths < 0) throw new NumberFormatException("negative");
                float length = hundredths / 100f;
                pulls.add(pull(letter, at, length));
                close(letter, at, length);
                if (letter == '_' && length >= BREATH_AFTER && at > 0) breaths.add(at + length);
                at += length;
            }
        }
        for (float breath : breaths) {
            if (pulls.isEmpty() || breath >= at - 0.05f) continue;
            Pull pull = pull(RESTING, 0.55f, 2.6f, breath - 0.12f, 0.045f);
            pull.before = 1.5f;
            pulls.add(pull);
        }
        curve = curve(at);
    }

    static Mouth of(String letters, float[] loudness) {
        try {
            return new Mouth(letters, loudness);
        } catch (NumberFormatException | StringIndexOutOfBoundsException e) {
            return new Mouth("", loudness);
        }
    }

    private Pull pull(char letter, float from, float length) {
        switch (letter) {
            case 'a':
            case 'A': return vowel('A', 0.95f, 4.5f, from, length);
            case 'e':
            case 'E': return vowel('E', 0.95f, 4, from, length);
            case 'ı': return vowel('I', 0.7f, 4.8f, from, length);
            case 'i':
            case 'I': return vowel('I', 0.95f, 4.8f, from, length);
            case 'o':
            case 'O': return vowel('O', 0.9f, 5, from, length);
            case 'ö': return vowel('O', 0.85f, 5.6f, from, length);
            case 'u':
            case 'U':
            case 'ü': return vowel('U', 1, 8, from, length);
            case 'm':
            case 'M':
            case 'b':
            case 'p': return letter('M', 1, 10, from + 0.45f * length, clamp(0.3f * length, 0.012f, 0.03f));
            case 'f':
            case 'F': return letter('F', 0.9f, 2, from + length / 2, clamp(length / 2, 0.025f, 0.07f));
            case 'v': return letter('F', 0.8f, 1.6f, from + length / 2, clamp(length / 2, 0.025f, 0.07f));
            case '_': return letter('_', 1, 2.2f, from + length / 2, Math.max(0.045f, 0.33f * length));
            case 's':
            case 'z': return consonant('I', 0.35f, 3.4f, from, length);
            case 'ş':
            case 'ç':
            case 'c':
            case 'j': return consonant('U', 0.8f, 2.2f, from, length);
            case 't':
            case 'd':
            case 'n':
            case 'l': return consonant('N', 1, 3, from, length);
            case 'r':
            case 'y': return consonant('N', 1, 1.2f, from, length);
            default: return consonant('N', 1, 0.35f, from, length);
        }
    }

    /** A short vowel pulls harder, or its neighbours would leave nothing of it; a loud one opens wider. */
    private Pull vowel(char shape, float amount, float strength, float from, float length) {
        float open = shape == 'I' || shape == 'U' ? 1 : clamp(1.08f + (level(from, from + length) - loudest) / LOUDNESS_RANGE, 0.45f, 1.08f);
        float harder = 1 + 1.5f * Math.max(0, 1 - length / 0.09f);
        Pull pull = letter(shape, Math.min(1, amount * open), strength * harder, from + 0.42f * length, clamp(0.55f * length, 0.04f, 0.13f));
        pull.before = 1.2f;
        pull.after = 0.9f;
        return pull;
    }

    private static Pull consonant(char shape, float amount, float strength, float from, float length) {
        return letter(shape, amount, strength, from + length / 2, clamp(0.35f * length, 0.02f, 0.06f));
    }

    private static Pull letter(char shape, float amount, float strength, float centre, float reach) {
        return pull(SHAPES.indexOf(shape), amount, strength, centre, (float) Math.hypot(reach, 0.015f));
    }

    private static Pull pull(int shape, float amount, float strength, float centre, float reach) {
        Pull pull = new Pull();
        pull.shape = shape;
        pull.amount = amount;
        pull.strength = strength;
        pull.centre = centre;
        pull.reach = reach;
        return pull;
    }

    private void close(char letter, float from, float length) {
        boolean lips = "mbpM".indexOf(letter) >= 0;
        float depth = lips ? 1.15f : "fvF".indexOf(letter) >= 0 ? 0.5f : "tdnszlşçcjN".indexOf(letter) >= 0 ? 0.33f : 0;
        if (depth > 0) closures.add(new Closure(from + (lips ? 0.45f : 0.5f) * length, depth, clamp(0.35f * length, 0.02f, 0.04f)));
    }

    private float level(float from, float to) {
        int first = Math.min(loudness.length, Math.round(from / STEP));
        int last = Math.min(loudness.length, Math.max(first + 1, Math.round(to / STEP)));
        if (first >= last) return loudest;
        float sum = 0;
        for (int i = first; i < last; i++) sum += loudness[i];
        return sum / (last - first);
    }

    /** How loud the voice is at this moment, 0..1. */
    float volume(float seconds) {
        return volume((int) Math.floor(seconds / STEP));
    }

    private float volume(int i) {
        return i < 0 || i >= loudness.length ? 0 : clamp(1 + (loudness[i] - loudest) / LOUDNESS_RANGE, 0, 1);
    }

    /** Where everything is at this moment of the voice; the shut mouth before its lead-in and after its end. */
    void at(float seconds, float[] values) {
        float place = (seconds + Speech.LEAD_IN) / STEP;
        if (place < 0 || place >= curve.length - 1) {
            closed(values);
            return;
        }
        int i = (int) place;
        for (int k = 0; k < VALUES; k++) values[k] = curve[i][k] + (place - i) * (curve[i + 1][k] - curve[i][k]);
    }

    /** The mouth of a voice of which only the loudness is known, 0..1. */
    static void open(float loud, float[] values) {
        for (int k = 0; k < LIPS[SHUT].length; k++) values[k] = LIPS[SHUT][k] + 0.6f * loud * loud * (LIPS[OPEN][k] - LIPS[SHUT][k]);
        values[STRESS] = 0;
    }

    /** The mouth between two sentences. */
    static void closed(float[] values) {
        System.arraycopy(LIPS[SHUT], 0, values, 0, LIPS[SHUT].length);
        values[STRESS] = 0;
    }

    private float[][] curve(float end) {
        int lead = Math.round(Speech.LEAD_IN / STEP);
        int past = Math.round(3 * SOFT);
        float[][] flow = new float[lead + loudness.length + 2 * past][];
        float[][] weights = weights(flow.length, lead, end);
        for (int i = 0; i < flow.length; i++) flow[i] = lips(weights[i]);
        flow = softened(flow, SOFT);
        float[] stress = stress();
        float[] shut = shut(flow.length, lead);
        float[][] out = new float[flow.length][VALUES];
        for (int i = 0; i < out.length; i++) {
            float[] lips = flow[i];
            // Pressed lips are shut, not more.
            boolean pressed = lips[UP] + lips[DOWN] < 0;
            lips[UP] = pressed ? 0 : Math.max(0, lips[UP]) * (1 - shut[i]);
            lips[DOWN] = pressed ? 0 : Math.max(0, lips[DOWN]) * (1 - shut[i]);
            lips[JAW] *= 1 - 0.5f * shut[i];
            // Nothing jumps where the sentence begins and ends.
            float in = Math.min(1, Math.min(i, out.length - 1 - i) * STEP / EASE);
            for (int k = 0; k < lips.length; k++) out[i][k] = LIPS[SHUT][k] + in * (lips[k] - LIPS[SHUT][k]);
            out[i][STRESS] = i < lead || i - lead >= stress.length ? 0 : stress[i - lead];
        }
        return out;
    }

    /** How far the lips or the tongue have the mouth shut, 0..1, at every step. */
    private float[] shut(int steps, int lead) {
        float[] out = new float[steps];
        for (Closure closure : closures) {
            int last = Math.min(steps - 1, step(closure.centre + 4 * closure.reach, lead));
            for (int i = Math.max(0, step(closure.centre - 4 * closure.reach, lead)); i <= last; i++) {
                float away = (seconds(i, lead) - closure.centre) / closure.reach;
                out[i] = Math.min(1, Math.max(out[i], closure.depth * (float) Math.exp(-0.5f * away * away)));
            }
        }
        return out;
    }

    /** The moment of the voice the lips are at in this step. */
    private static float seconds(int step, int lead) {
        return (step - lead) * STEP + AHEAD;
    }

    private static int step(float seconds, int lead) {
        return Math.round((seconds - AHEAD) / STEP) + lead;
    }

    /** How much of each shape the mouth is made of at every step; they add up to one. */
    private float[][] weights(int steps, int lead, float end) {
        float[][] out = new float[steps][SHAPES.length()];
        for (int i = 0; i < steps; i++) {
            boolean speaking = seconds(i, lead) >= 0 && seconds(i, lead) <= end;
            // What the mouth falls back to where no letter pulls.
            out[i][RESTING] = speaking ? 0.02f : 0;
            out[i][SHUT] = speaking ? 0.004f : 0.3f;
        }
        for (Pull pull : pulls) {
            int last = Math.min(steps - 1, step(pull.centre + 4 * pull.reach * pull.after, lead));
            for (int i = Math.max(0, step(pull.centre - 4 * pull.reach * pull.before, lead)); i <= last; i++) {
                float away = (seconds(i, lead) - pull.centre) / pull.reach;
                away /= away < 0 ? pull.before : pull.after;
                float strength = pull.strength * (float) Math.exp(-0.5f * away * away);
                out[i][pull.shape] += strength * pull.amount;
                out[i][RESTING] += strength * (1 - pull.amount);
            }
        }
        for (int i = 0; i < steps; i++) {
            float[] weights = out[i];
            if (pulls.isEmpty() || i - lead > loudness.length) {
                float open = i - lead > loudness.length ? 0 : volume(seconds(i, lead));
                Arrays.fill(weights, 0);
                weights[OPEN] = 0.6f * open * open;
                weights[SHUT] = 1 - weights[OPEN];
            }
            float sum = 0;
            for (float weight : weights) sum += weight;
            for (int k = 0; k < weights.length; k++) weights[k] /= sum;
        }
        return out;
    }

    private static float[] lips(float[] weights) {
        float[] out = new float[LIPS[0].length];
        for (int s = 0; s < weights.length; s++) {
            for (int k = 0; k < out.length; k++) out[k] += weights[s] * LIPS[s][k];
        }
        return out;
    }

    /** Louder than the words around it: where the brows go up. */
    private float[] stress() {
        float[][] heard = new float[loudness.length][1];
        for (int i = 0; i < heard.length; i++) heard[i][0] = (float) Math.pow(10, (loudness[i] - loudest) / 20);
        float[][] near = softened(heard, 9);
        float[][] around = softened(heard, 45);
        for (int i = 0; i < near.length; i++) near[i][0] = Math.max(0, near[i][0] - around[i][0]) * 7;
        near = softened(near, 5);
        float[] out = new float[near.length];
        for (int i = 0; i < out.length; i++) out[i] = Math.min(1, near[i][0]);
        return out;
    }

    private static float[][] softened(float[][] rows, float sigma) {
        int reach = Math.round(3 * sigma);
        float[] near = new float[2 * reach + 1];
        float sum = 0;
        for (int k = -reach; k <= reach; k++) sum += near[k + reach] = (float) Math.exp(-0.5 * k * k / (sigma * sigma));
        float[][] out = new float[rows.length][];
        for (int i = 0; i < rows.length; i++) {
            out[i] = new float[rows[i].length];
            for (int k = -reach; k <= reach; k++) {
                // Past an end the same values come back, or the silence there would count twice.
                int at = Math.floorMod(i + k, 2 * rows.length);
                float[] row = rows[at < rows.length ? at : 2 * rows.length - 1 - at];
                for (int v = 0; v < row.length; v++) out[i][v] += near[k + reach] / sum * row[v];
            }
        }
        return out;
    }

    private static float clamp(float value, float low, float high) {
        return Math.max(low, Math.min(high, value));
    }
}
