package local.shieldbox.iptv;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URL;

/**
 * HTTP connections over IPv4. Some providers answer 403 over IPv6 while IPv4 works, and Android picks
 * IPv6 first, so plain-http requests go to the IPv4 address with the real name in Host.
 * https is left alone: swapping the name for an address would break the certificate check.
 */
final class Net {
    private Net() {}

    /** Connection with User-Agent and timeouts set; redirects are followed here so each hop stays on IPv4. */
    static HttpURLConnection open(String address, int connectMs, int readMs) throws IOException {
        URL url = new URL(address);
        for (int hop = 0; ; hop++) {
            HttpURLConnection c = connection(url);
            c.setRequestProperty("User-Agent", "okhttp/3.12.1");
            c.setConnectTimeout(connectMs);
            c.setReadTimeout(readMs);
            c.setInstanceFollowRedirects(false);
            int code = c.getResponseCode();
            String next = c.getHeaderField("Location");
            boolean redirect = code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
            if (!redirect || next == null || hop >= 5) return c;
            url = new URL(url, next); // relative to the named URL, not to the IP one
            c.disconnect();
        }
    }

    private static HttpURLConnection connection(URL url) throws IOException {
        if ("http".equals(url.getProtocol())) {
            for (InetAddress a : InetAddress.getAllByName(url.getHost())) {
                if (!(a instanceof Inet4Address)) continue;
                URL byIp = new URL("http", a.getHostAddress(), url.getPort(), url.getFile());
                HttpURLConnection c = (HttpURLConnection) byIp.openConnection();
                c.setRequestProperty("Host", url.getPort() < 0 ? url.getHost() : url.getHost() + ":" + url.getPort());
                return c;
            }
        }
        return (HttpURLConnection) url.openConnection();
    }

    /** Error text without the account: provider URLs carry the login and password. */
    static String safe(String message) {
        if (message == null) return "erreur inconnue";
        return message.replaceAll("(username|password)=[^&\\s]*", "$1=***")
                .replaceAll("/(live|movie|series)/[^/\\s]+/[^/\\s]+/", "/$1/***/***/");
    }
}
