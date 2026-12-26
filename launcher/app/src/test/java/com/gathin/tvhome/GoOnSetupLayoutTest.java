package com.gathin.tvhome;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertTrue;

/** A box gives codes of six digits or of eight. A field that is too short cuts the code off without a word, and the box says it is wrong. */
public class GoOnSetupLayoutTest {
    @Test public void theFieldTakesAWholeCode() throws Exception {
        Path file = Paths.get("src/main/res/layout/activity_go_on_setup.xml");
        String layout = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        String field = layout.substring(layout.indexOf("@+id/goOnCode\""), layout.indexOf("/>", layout.indexOf("@+id/goOnCode\"")));
        Matcher most = Pattern.compile("android:maxLength=\"(\\d+)\"").matcher(field);
        assertTrue("at least eight", !most.find() || Integer.parseInt(most.group(1)) >= 8);
    }
}
