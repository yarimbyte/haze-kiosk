package io.github.yarimbyte.kiosk;

/** The expression that was asked for: it waits until the figure is idle, is shown once, and ends early when something begins. */
final class Expression {

    private String asked;

    /** Null takes back the one that waits. */
    void ask(String name) {
        asked = name;
    }

    /** What to show while {@code loop} is wanted. {@code last}: whether the loop {@code shown} now stands at its last picture. */
    String over(String loop, String shown, boolean last) {
        boolean idle = loop.equals(Hologram.IDLE);
        if (asked != null && asked.equals(shown) && (last || !idle)) asked = null;
        return idle && asked != null ? asked : loop;
    }
}
