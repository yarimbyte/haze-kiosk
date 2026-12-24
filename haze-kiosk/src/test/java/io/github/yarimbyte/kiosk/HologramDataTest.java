package io.github.yarimbyte.kiosk;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

/** The numbers of a hologram as the script writes them, cut to a few pictures a loop. */
public class HologramDataTest {

    @Test
    public void everyPictureHasAPlaceAndABrightness() throws Exception {
        HologramData data = data();
        for (String loop : data.loops()) {
            for (int i = 0; i < data.length(loop); i++) {
                assertEquals(6, data.pose(loop, i).length);
                assertTrue(data.gain(loop, i) > 0.5f);
            }
        }
        assertEquals("idle/003.webp", data.picture(Hologram.IDLE, 3));
    }

    @Test
    public void theTalkGoesBackTheWayItCame() throws Exception {
        HologramData data = data();
        int length = data.length(Hologram.TALK);
        assertEquals(data.picture(Hologram.TALK, 1), data.picture(Hologram.TALK, length - 1));
        assertArrayEquals(data.pose(Hologram.TALK, 3), data.pose(Hologram.TALK, length - 3), 0);
        assertEquals(data.length(Hologram.IDLE) * data.bendColumns, data.bend(Hologram.TALK, 0));
    }

    @Test
    public void anExpressionKeepsItsOwnMouth() throws Exception {
        HologramData data = data();
        assertTrue(data.moved(Hologram.IDLE) && data.moved(Hologram.TALK));
        for (String expression : new String[] { "think", "smile", "surprise" }) assertFalse(data.moved(expression));
    }

    @Test
    public void aHologramWithoutATalkIsRefused() throws Exception {
        String json = json().replace("\"name\":\"talk\"", "\"name\":\"other\"");
        assertThrows(JSONException.class, () -> new HologramData(json));
    }

    @Test
    public void brokenNumbersAreRefusedBeforeTheScreenNeedsThem() throws Exception {
        assertThrows(JSONException.class, () -> new HologramData(new JSONObject(json()).put("width", 0).toString()));
        for (String part : new String[] { "poses", "gains" }) {
            JSONObject json = new JSONObject(json());
            json.getJSONArray("loops").getJSONObject(0).getJSONArray(part).remove(0);
            assertThrows(JSONException.class, () -> new HologramData(json.toString()));
        }
        JSONObject json = new JSONObject(json());
        json.getJSONArray("loops").getJSONObject(1).getJSONArray("poses").getJSONArray(2).remove(5);
        assertThrows(JSONException.class, () -> new HologramData(json.toString()));
    }

    @Test
    public void anExpressionMayBeOneStillPicture() throws Exception {
        JSONObject json = new JSONObject(json());
        for (int i = 0; i < json.getJSONArray("loops").length(); i++) {
            JSONObject loop = json.getJSONArray("loops").getJSONObject(i);
            if (!loop.getString("name").equals("smile")) continue;
            loop.put("poses", new JSONArray().put(loop.getJSONArray("poses").get(0)));
            loop.put("gains", new JSONArray().put(1));
        }
        HologramData data = new HologramData(json.toString());
        assertEquals(1, data.length("smile"));
        assertEquals("smile/000.webp", data.picture("smile", 0));
    }

    private static HologramData data() throws Exception {
        return new HologramData(json());
    }

    private static String json() throws Exception {
        return new String(Files.readAllBytes(Paths.get("src/test/resources/hologram.json")), StandardCharsets.UTF_8);
    }
}
