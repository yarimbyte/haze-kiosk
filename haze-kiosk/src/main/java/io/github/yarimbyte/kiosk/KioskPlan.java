package io.github.yarimbyte.kiosk;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** Which apps the locked device may open. Pure. */
final class KioskPlan {

    private KioskPlan() {}

    /** The app itself, then what is wanted and installed. A null in {@code wanted} (no such app here) is left out. */
    static Set<String> allowed(String self, Collection<String> wanted, Collection<String> installed) {
        Set<String> allowed = new LinkedHashSet<>();
        allowed.add(self);
        for (String name : wanted) {
            if (name != null && installed.contains(name)) allowed.add(name);
        }
        return allowed;
    }
}
