package io.github.yarimbyte.kiosk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ExpressionTest {

    private final Expression expression = new Expression();

    @Test
    public void waitsUntilNobodySpeaks() {
        expression.ask("smile");
        assertEquals("talk", expression.over("talk", "talk", true));
        assertEquals("smile", expression.over("idle", "talk", false));
    }

    @Test
    public void isShownOnce() {
        expression.ask("smile");
        assertEquals("smile", expression.over("idle", "smile", false));
        assertEquals("idle", expression.over("idle", "smile", true));
        assertEquals("idle", expression.over("idle", "idle", false));
    }

    @Test
    public void isNotRepeatedAfterSpeechCutItShort() {
        expression.ask("smile");
        assertEquals("talk", expression.over("talk", "smile", false));
        assertEquals("idle", expression.over("idle", "talk", false));
    }
}
