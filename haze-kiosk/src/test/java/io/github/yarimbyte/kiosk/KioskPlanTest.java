package io.github.yarimbyte.kiosk;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import org.junit.Test;

public class KioskPlanTest {

    private static final List<String> INSTALLED = Arrays.asList("self", "browser", "camera", "game");

    @Test
    public void onlyWhatIsWantedOpens() {
        assertEquals(new LinkedHashSet<>(Arrays.asList("self", "browser", "camera")),
            KioskPlan.allowed("self", Arrays.asList("browser", "camera"), INSTALLED));
    }

    @Test
    public void whatIsMissingIsLeftOut() {
        assertEquals(new LinkedHashSet<>(Arrays.asList("self", "game")),
            KioskPlan.allowed("self", Arrays.asList(null, "", "gone", "game"), INSTALLED));
    }

    @Test
    public void theAppItselfAlwaysOpens() {
        assertEquals(Collections.singleton("self"),
            KioskPlan.allowed("self", Collections.<String>emptyList(), Collections.<String>emptyList()));
    }
}
