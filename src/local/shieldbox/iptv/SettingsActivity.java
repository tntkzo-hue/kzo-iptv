package local.shieldbox.iptv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** IPTV account: server address, login, password (+ optional TMDB token). Test asks the provider before saving. */
public class SettingsActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private EditText name, m3u, server, user, pass, tmdb;
    private int index = -1;
    private TextView result;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        index = getIntent().getIntExtra("index", -1);
        String n0 = "", s0 = "", u0 = "", p0 = "", m0 = "";
        String t0 = Accounts.tmdb(this);
        java.util.List<Accounts.Acc> all = Accounts.list(this);
        if (index >= 0 && index < all.size()) {
            Accounts.Acc a = all.get(index);
            n0 = a.name;
            s0 = a.server;
            u0 = a.user;
            p0 = a.pass;
            m0 = a.m3u;
        } else {
            index = -1;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.room());
        if (Ui.compact(this)) root.setPadding(Ui.px(this, 18), Ui.px(this, 18), Ui.px(this, 18), Ui.px(this, 20));
        else root.setPadding(Ui.px(this, 56), Ui.px(this, 30), Ui.px(this, 56), Ui.px(this, 20));

        TextView title = new TextView(this);
        title.setText(index < 0 ? "Nouveau compte IPTV" : "Modifier le compte");
        title.setTextSize(26);
        title.setTypeface(Ui.light());
        title.setTextColor(Ui.INK);
        root.addView(title);

        name = field(root, "Nom (facultatif)", "Ex. Salon", n0, InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        m3u = field(root, "Adresse M3U (liste de lecture ; laisse vide pour un compte Xtream ci-dessous)",
                "http://exemple.com/liste.m3u", m0, InputType.TYPE_TEXT_VARIATION_URI);
        server =field(root, "Adresse du serveur Xtream", "http://exemple.com", s0, InputType.TYPE_TEXT_VARIATION_URI);
        user = field(root, "Identifiant", "", u0, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        pass = field(root, "Mot de passe", "", p0, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        tmdb = field(root, "Jeton TMDB (facultatif, commun à tous les comptes : dates de sortie et synopsis)", "", t0,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);

        result = new TextView(this);
        result.setTextSize(16);
        result.setTextColor(Ui.INK_DIM);
        result.setPadding(0, Ui.px(this, 14), 0, Ui.px(this, 6));
        root.addView(result);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.START);
        TextView test = Ui.pill(this, "Tester", 16);
        test.setId(android.view.View.generateViewId());
        tmdb.setNextFocusDownId(test.getId()); // geometry would pick the nearest button, not the first
        test.setOnClickListener(v -> test());
        TextView diag = Ui.pill(this, "Diagnostic", 16);
        diag.setOnClickListener(v -> {
            Api a = typed();
            if (incomplete(a)) {
                say(MISSING, false);
            } else {
                Diag.show(this, a);
            }
        });
        TextView save = Ui.pill(this, "Enregistrer", 16);
        save.setOnClickListener(v -> save());
        TextView cancel = Ui.pill(this, "Annuler", 16);
        cancel.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Ui.px(this, 12);
        // two rows so everything fits a narrow phone screen as well as the TV
        row.addView(test, lp);
        row.addView(diag, lp);
        root.addView(row);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, Ui.px(this, 10), 0, 0);
        row2.addView(save, lp);
        row2.addView(cancel, lp);
        root.addView(row2);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(root);
        setContentView(sv);
        name.requestFocus();
    }

    private EditText field(LinearLayout root, String label, String hint, String value, int variation) {
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(15);
        l.setTypeface(Ui.condensed());
        l.setTextColor(Ui.INK_DIM);
        l.setPadding(0, Ui.px(this, 16), 0, Ui.px(this, 2));
        root.addView(l);
        EditText e = new EditText(this);
        e.setSingleLine();
        e.setTextSize(22);
        e.setTextColor(Ui.INK);
        e.setHintTextColor(Ui.alpha(Ui.INK, 0.3f));
        e.setHint(hint);
        e.setText(value);
        e.setInputType(InputType.TYPE_CLASS_TEXT | variation);
        e.setBackground(Ui.shape(0x14FFFFFF, Ui.px(this, 10), 0, 0));
        e.setPadding(Ui.px(this, 14), Ui.px(this, 8), Ui.px(this, 14), Ui.px(this, 8));
        e.setHighlightColor(Ui.alpha(Ui.MARKER, 0.4f));
        root.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    private static final String MISSING = "Remplis l'adresse M3U, ou l'adresse du serveur + identifiant + mot de passe.";

    private static boolean incomplete(Api a) {
        return !a.isM3u() && (a.base.isEmpty() || a.user.isEmpty() || a.pass.isEmpty());
    }

    private Api typed() {
        if (!m3u.getText().toString().trim().isEmpty()) return Api.ofM3u(m3u.getText().toString(), tmdb.getText().toString());
        return Api.of(server.getText().toString(), user.getText().toString(), pass.getText().toString(),
                tmdb.getText().toString());
    }

    private void say(String s, boolean ok) {
        result.setTextColor(ok ? Ui.MARKER : Color.rgb(255, 120, 110));
        result.setText(s);
    }

    private void test() {
        final Api a = typed();
        if (incomplete(a)) {
            say(MISSING, false);
            return;
        }
        result.setTextColor(Ui.INK_DIM);
        result.setText("Test en cours…");
        new Thread(() -> {
            String msg;
            boolean ok = false;
            try {
                msg = a.check();
                ok = true;
            } catch (Exception e) {
                msg = e instanceof org.json.JSONException ? "Réponse inattendue : adresse incorrecte ?"
                        : String.valueOf(e.getMessage());
            }
            final String m = msg;
            final boolean good = ok;
            ui.post(() -> say(good ? "OK : " + m : "Échec : " + m, good));
        }).start();
    }

    private void save() {
        final Api a = typed();
        if (incomplete(a)) {
            say(MISSING, false);
            return;
        }
        try {
            java.util.List<Accounts.Acc> l = Accounts.list(this);
            Accounts.Acc k = a.isM3u() ? Accounts.Acc.playlist(name.getText().toString().trim(), a.m3u)
                    : new Accounts.Acc(name.getText().toString().trim(), a.base, a.user, a.pass);
            boolean tmdbChanged = !a.tmdbToken.equals(Accounts.tmdb(this));
            Accounts.setTmdb(this, a.tmdbToken);
            int idx = index;
            if (idx >= 0 && idx < l.size()) {
                l.set(idx, k);
            } else {
                l.add(k);
                idx = l.size() - 1;
            }
            int active = l.size() == 1 ? 0 : Math.min(Accounts.active(this), l.size() - 1);
            Accounts.save(this, l, active);
            if (idx == active || tmdbChanged) Accounts.activate(this, active);
            if (idx != active) Toast.makeText(this, "Compte ajouté : active-le depuis la liste", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            say("Écriture impossible : " + e.getMessage(), false);
            return;
        }
        // first run (no main screen behind us): open it; otherwise the main screen reloads on resume
        if (isTaskRoot()) startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
