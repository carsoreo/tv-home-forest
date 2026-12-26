package com.carsoreo.forestsaver;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.util.Locale;
import java.util.regex.Pattern;

/** The address of the server and what is found there. */
final class Address {

    /** 10/8, 172.16/12, 192.168/16, and the addresses devices give themselves. */
    private static final Pattern HOME_V4 = Pattern.compile("(?:127|10)(?:\\.\\d{1,3}){3}|(?:192\\.168|169\\.254|172\\.(?:1[6-9]|2\\d|3[01]))(?:\\.\\d{1,3}){2}");
    private static final Pattern HOME_V6 = Pattern.compile("\\[(?:::1|f[cd][0-9a-f]{2}:[0-9a-f:]+|fe[89ab][0-9a-f]:[0-9a-f:]+)]");
    /** A name without a dot, or one of the endings that routers give. */
    private static final Pattern HOME_NAME = Pattern.compile("[a-z0-9_-]*[a-z_-][a-z0-9_-]*|.+\\.(?:local|lan|home|internal|home\\.arpa)");

    private Address() { }

    /** The address as typed, made whole: no spaces, no slash at the end, http:// when nothing is said. Null when it is none. */
    static String clean(String typed) {
        if (typed == null) return null;
        String text = typed.trim();
        if (!text.contains("://")) text = "http://" + text;
        while (text.endsWith("/")) text = text.substring(0, text.length() - 1);
        try {
            URI uri = new URI(text);
            boolean web = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
            return web && uri.getHost() != null && uri.getQuery() == null && uri.getFragment() == null ? text : null;
        } catch (URISyntaxException e) {
            return null;
        }
    }

    static boolean isPlainHttp(String address) {
        return address.regionMatches(true, 0, "http://", 0, 7);
    }

    /** Plain HTTP can be read along the way, so it is for the home network only. Takes what {@link #clean} gave. */
    static boolean isAtHome(String address) {
        String host = URI.create(address).getHost().toLowerCase(Locale.ROOT);
        return HOME_V4.matcher(host).matches() || HOME_V6.matcher(host).matches() || HOME_NAME.matcher(host).matches();
    }

    static String today(String address) {
        return address + "/today.json";
    }

    static String photo(String address, String name) {
        try {
            return address + "/photos/" + URLEncoder.encode(name, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);     // UTF-8 is always there
        }
    }
}
