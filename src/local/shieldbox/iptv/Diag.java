package local.shieldbox.iptv;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;

/** Step-by-step check that tells a network, server or account problem apart. */
final class Diag {
    private Diag() {}

    static void show(Activity a, Api api) {
        final Handler ui = new Handler(Looper.getMainLooper());
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.px(a, 32), Ui.px(a, 26), Ui.px(a, 32), Ui.px(a, 28));
        TextView head = new TextView(a);
        head.setText("Diagnostic");
        head.setTextSize(28);
        head.setTypeface(Ui.medium());
        head.setTextColor(Ui.INK);
        col.addView(head);
        final TextView body = new TextView(a);
        body.setTextSize(19);
        body.setTypeface(Ui.condensed());
        body.setTextColor(Ui.INK);
        body.setLineSpacing(0, 1.2f);
        body.setPadding(0, Ui.px(a, 12), 0, 0);
        col.addView(body);
        ScrollView sv = new ScrollView(a);
        sv.setFocusable(true);
        sv.addView(col);
        Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        d.setContentView(sv);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(Ui.shape(0xFF14161B, Ui.px(a, 18), Ui.px(a, 2), Ui.MOUNT_EDGE));
            boolean c = Ui.compact(a);
            w.setLayout(Math.round(a.getResources().getDisplayMetrics().widthPixels * (c ? 0.94f : 0.62f)),
                    Math.round(a.getResources().getDisplayMetrics().heightPixels * (c ? 0.70f : 0.82f)));
        }
        d.show();
        sv.requestFocus();
        new Thread(() -> run(api, line -> ui.post(() -> body.append(line + "\n")), verdict -> ui.post(() -> {
            body.append("\n");
            TextView v = new TextView(a);
            v.setText(verdict);
            v.setTextSize(21);
            v.setTypeface(Ui.medium());
            v.setTextColor(verdict.startsWith("OK") ? Ui.MARKER : Color.rgb(255, 150, 120));
            col.addView(v);
        }))).start();
    }

    interface Out {
        void line(String s);
    }

    private static void run(Api api, Out out, Out verdict) {
        String host;
        int port;
        try {
            URL u = new URL(api.base);
            host = u.getHost();
            port = u.getPort() > 0 ? u.getPort() : (u.getProtocol().equals("https") ? 443 : 80);
        } catch (Exception e) {
            out.line("✗ Adresse illisible : " + api.base);
            verdict.line("Adresse invalide : corrige-la dans le compte.");
            return;
        }
        out.line("Serveur : " + host + ":" + port);

        // 1. name resolution
        String ip;
        try {
            ip = InetAddress.getByName(host).getHostAddress();
            out.line("✓ Nom de domaine résolu (" + ip + ")");
        } catch (Exception e) {
            out.line("✗ Nom de domaine introuvable");
            try {
                InetAddress.getByName("www.google.com");
                out.line("✓ Internet fonctionne sur la Shield");
                verdict.line("Problème de SERVEUR : ce domaine n'existe plus ou est mal écrit.");
            } catch (Exception e2) {
                out.line("✗ Pas d'accès Internet");
                verdict.line("Problème de CONNEXION : la Shield n'a pas Internet (box, Wi-Fi).");
            }
            return;
        }

        // 2. TCP port
        long t0 = System.currentTimeMillis();
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(ip, port), 8000);
            out.line("✓ Port ouvert (" + (System.currentTimeMillis() - t0) + " ms)");
        } catch (Exception e) {
            out.line("✗ Le serveur ne répond pas sur ce port");
            verdict.line("Problème de SERVEUR : il est éteint, surchargé ou bloque la connexion.");
            return;
        }

        // 3. playlist (M3U account)
        if (api.isM3u()) {
            try {
                M3u.drop();
                String sum = api.check();
                out.line("✓ " + sum);
                verdict.line("OK : la liste M3U est lisible.");
            } catch (Exception e) {
                out.line("✗ " + e.getMessage());
                verdict.line("Problème de LISTE : adresse incorrecte, liste refusée ou vide.");
            }
            return;
        }

        // 3. HTTP + account
        String body;
        t0 = System.currentTimeMillis();
        try {
            String u = api.base + "/player_api.php?username=" + URLEncoder.encode(api.user, "UTF-8")
                    + "&password=" + URLEncoder.encode(api.pass, "UTF-8");
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setRequestProperty("User-Agent", "okhttp/3.12.1");
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            int code = c.getResponseCode();
            out.line((code == 200 ? "✓" : "✗") + " Réponse HTTP " + code + " (" + (System.currentTimeMillis() - t0) + " ms)");
            if (code >= 500) {
                verdict.line("Problème de SERVEUR : il répond par une erreur interne (" + code + ").");
                return;
            }
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            if (in != null) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0 && bo.size() < 200000) bo.write(buf, 0, n);
            }
            body = bo.toString("UTF-8").trim();
            c.disconnect();
        } catch (Exception e) {
            out.line("✗ Pas de réponse HTTP (" + e.getClass().getSimpleName() + ")");
            verdict.line("Problème de SERVEUR : le port est ouvert mais le service ne répond pas.");
            return;
        }
        if (!body.startsWith("{")) {
            out.line("✗ La réponse n'est pas celle d'un serveur IPTV");
            verdict.line("Mauvaise ADRESSE : ce n'est pas le serveur IPTV (page web ?).");
            return;
        }
        try {
            JSONObject o = new JSONObject(body);
            JSONObject u = o.optJSONObject("user_info");
            if (u == null || !"1".equals(u.optString("auth"))) {
                out.line("✗ Identifiant ou mot de passe refusé");
                verdict.line("Problème de COMPTE : identifiants refusés ou compte supprimé.");
                return;
            }
            out.line("✓ Identifiants acceptés");
            String status = u.optString("status", "");
            out.line((status.equalsIgnoreCase("Active") ? "✓" : "✗") + " Statut : " + status);
            String exp = u.optString("exp_date", "");
            boolean expired = false;
            if (exp.matches("\\d+")) {
                long ms = Long.parseLong(exp) * 1000L;
                expired = ms < System.currentTimeMillis();
                long days = (ms - System.currentTimeMillis()) / 86400000L;
                out.line((expired ? "✗ Expiré le " : "✓ Expire le ")
                        + new java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.FRANCE).format(new java.util.Date(ms))
                        + (expired ? "" : " (dans " + days + " j)"));
            } else {
                out.line("✓ Sans date d'expiration");
            }
            int act = u.optInt("active_cons", 0);
            int max = u.optInt("max_connections", 0);
            out.line("Connexions : " + act + " / " + max);
            if (expired || !status.equalsIgnoreCase("Active")) {
                verdict.line("Problème de COMPTE : " + (expired ? "abonnement expiré." : "compte " + status + "."));
            } else if (max > 0 && act >= max) {
                verdict.line("COMPTE occupé : toutes les connexions sont prises (le créneau se libère ~3 min après un flux).");
            } else {
                verdict.line("OK : le serveur et le compte fonctionnent. Si une chaîne échoue, c'est cette chaîne.");
            }
        } catch (Exception e) {
            out.line("✗ Réponse illisible");
            verdict.line("Problème de SERVEUR : réponse incohérente.");
        }
    }
}
