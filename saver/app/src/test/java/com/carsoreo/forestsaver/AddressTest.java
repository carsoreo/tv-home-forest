package com.carsoreo.forestsaver;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AddressTest {

    @Test
    public void typedAddressesAreMadeWhole() {
        assertEquals("http://192.168.1.20:8095", Address.clean("http://192.168.1.20:8095"));
        assertEquals("http://192.168.1.20:8095", Address.clean(" 192.168.1.20:8095/ "));
        assertEquals("https://box.example/tv", Address.clean("https://box.example/tv//"));
    }

    @Test
    public void whatIsNoAddress() {
        for (String typed : new String[]{null, "", "http://", "ftp://192.168.1.20", "file:///sdcard", "two words", "http://a?b=c"}) {
            assertNull(typed, Address.clean(typed));
        }
    }

    @Test
    public void namesAreEncodedAsAPartOfThePath() {
        assertEquals("http://b/photos/Coast_02%20-%20Morning%20Fog.jpg",
                Address.photo("http://b", "Coast_02 - Morning Fog.jpg"));
        assertEquals("http://b/photos/50%25%2Bmore%23%3F%C3%A9.jpg", Address.photo("http://b", "50%+more#?é.jpg"));
        assertEquals("http://b/today.json", Address.today("http://b"));
    }

    @Test
    public void plainHttpOnlyAtHome() {
        assertTrue(Address.isPlainHttp("HTTP://b"));
        assertFalse(Address.isPlainHttp("https://b"));
        for (String home : new String[]{"192.168.1.20:8095", "10.0.0.2", "172.16.0.1", "172.31.0.1", "127.0.0.1", "server", "NAS:80", "my-pi2",
                "server.local", "a.b.lan", "x.home.arpa", "[fd00::1]:8095", "[fe80::1]", "[::1]"}) {
            assertTrue(home, Address.isAtHome(Address.clean(home)));
        }
        for (String away : new String[]{"8.8.8.8", "172.32.0.1", "172.15.0.1", "192.169.1.1", "example.com", "192.168.1.20.example.com",
                "10.0.0.2.example.com", "local.example.com", "fd00.example.com", "[2001:db8::1]"}) {
            assertFalse(away, Address.isAtHome(Address.clean(away)));
        }
    }
}
