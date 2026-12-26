package com.gathin.tvhome;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.URL;

/** The TV's Wi-Fi or cable, for the questions to the box. */
final class HomeWay implements GoOn.Way {
    private final ConnectivityManager networks;

    HomeWay(Context context) {
        networks = context.getSystemService(ConnectivityManager.class);
    }

    @Override
    @SuppressWarnings("deprecation")
    public Object network() {
        if (networks == null) return null;
        Network now = networks.getActiveNetwork();
        if (atHome(now)) return now;
        for (Network one : networks.getAllNetworks()) if (atHome(one)) return one;     // with a VPN up that one is the active network
        return null;
    }

    private boolean atHome(Network one) {
        NetworkCapabilities can = one == null ? null : networks.getNetworkCapabilities(one);
        return can != null && !can.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                && (can.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || can.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
    }

    @Override
    public InetAddress find(Object network, String host) throws IOException {
        InetAddress[] found = ((Network) network).getAllByName(host);
        for (InetAddress one : found) if (one instanceof Inet4Address) return one;
        return found[0];
    }

    @Override
    public HttpURLConnection open(Object network, URL url) throws IOException {
        return (HttpURLConnection) ((Network) network).openConnection(url, Proxy.NO_PROXY);
    }

    @Override
    public long now() {
        return SystemClock.elapsedRealtime();
    }
}
