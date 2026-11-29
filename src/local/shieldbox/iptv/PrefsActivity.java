package local.shieldbox.iptv;

import android.content.Intent;
import android.os.Bundle;

import java.util.List;

/** Preferences hub. Asks for the parental code first when one is set. */
public class PrefsActivity extends BasePrefs {
    private boolean opened;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Parental.isSet(this)) {
            show();
            return;
        }
        android.widget.FrameLayout blank = new android.widget.FrameLayout(this);
        blank.setBackground(Ui.room());
        setContentView(blank);
        Parental.gate(this, this::show, this::finish);
    }

    private void show() {
        opened = true;
        build("Préférences");
        note.setText("");
        fill();
        list.requestFocus();
    }

    private void fill() {
        rows.clear();
        List<Accounts.Acc> accs = Accounts.list(this);
        int act = Accounts.active(this);
        String acc = accs.isEmpty() ? "aucun compte"
                : accs.get(Math.min(act, accs.size() - 1)).label() + (accs.size() > 1 ? " (" + accs.size() + " comptes)" : "");
        rows.add(new String[]{"Comptes", acc});
        rows.add(new String[]{"Filtrage des chaînes, films et séries", Filters.langs(this).size() + " langue(s)"
                + (Filters.adultOn(this) ? " + adulte" : "")});
        rows.add(new String[]{"Contrôle parental", Parental.isSet(this) ? "code actif" : "aucun code"});
        refreshRows();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (opened) fill();
    }

    @Override
    protected void onRow(int pos) {
        Class<?> c = pos == 0 ? AccountsActivity.class : pos == 1 ? FiltersActivity.class : ParentalActivity.class;
        startActivity(new Intent(this, c));
    }
}
