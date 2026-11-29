package local.shieldbox.iptv;

import android.os.Bundle;
import android.widget.Toast;

/** Set, change or remove the 4-digit code that guards Preferences. */
public class ParentalActivity extends BasePrefs {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build("Contrôle parental");
        note.setText("Le code à 4 chiffres protège l'accès aux Préférences (comptes, filtres).");
        fill();
        list.requestFocus();
    }

    private void fill() {
        rows.clear();
        if (Parental.isSet(this)) {
            rows.add(new String[]{"Changer le code", ""});
            rows.add(new String[]{"Supprimer le code", ""});
        } else {
            rows.add(new String[]{"Définir un code", ""});
        }
        refreshRows();
    }

    private void newCode() {
        Parental.ask(this, "Nouveau code", first -> {
            if (first == null) return;
            ui.post(() -> Parental.ask(this, "Confirmer le code", again -> {
                if (again == null) return;
                if (first.equals(again)) {
                    Parental.set(this, first);
                    Toast.makeText(this, "Code enregistré", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "Les deux codes diffèrent", Toast.LENGTH_SHORT).show();
                }
                fill();
            }));
        });
    }

    @Override
    protected void onRow(int pos) {
        if (!Parental.isSet(this)) {
            newCode();
            return;
        }
        final boolean change = pos == 0;
        Parental.ask(this, "Code actuel", cur -> {
            if (cur == null) return;
            if (!Parental.check(this, cur)) {
                Toast.makeText(this, "Code incorrect", Toast.LENGTH_SHORT).show();
                return;
            }
            if (change) {
                ui.post(this::newCode);
            } else {
                Parental.clear(this);
                Toast.makeText(this, "Code supprimé", Toast.LENGTH_SHORT).show();
                fill();
            }
        });
    }
}
