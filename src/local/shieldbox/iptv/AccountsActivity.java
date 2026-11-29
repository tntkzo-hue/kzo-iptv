package local.shieldbox.iptv;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import java.util.List;

/** Account list: activate, edit, diagnose or delete; "+" adds one. */
public class AccountsActivity extends BasePrefs {
    private List<Accounts.Acc> accs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build("Comptes");
        note.setText("OK sur un compte : activer, modifier, diagnostic, supprimer.");
        list.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        fill();
    }

    private void fill() {
        accs = Accounts.list(this);
        int act = Accounts.active(this);
        rows.clear();
        for (int i = 0; i < accs.size(); i++) {
            Accounts.Acc a = accs.get(i);
            rows.add(new String[]{(i == act ? "● " : "○ ") + a.label(), i == act ? "actif" : ""});
        }
        rows.add(new String[]{"+  Ajouter un compte", ""});
        refreshRows();
    }

    @Override
    protected void onRow(int pos) {
        if (pos >= accs.size()) {
            startActivity(new Intent(this, SettingsActivity.class).putExtra("index", -1));
            return;
        }
        final int i = pos;
        final Accounts.Acc a = accs.get(i);
        String[] items = {"Activer", "Modifier", "Diagnostic", "Supprimer"};
        new AlertDialog.Builder(this).setTitle(a.label()).setItems(items, (d, which) -> {
            switch (which) {
                case 0:
                    try {
                        Accounts.activate(this, i);
                        Toast.makeText(this, "Compte activé", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Écriture impossible : " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                    fill();
                    break;
                case 1:
                    startActivity(new Intent(this, SettingsActivity.class).putExtra("index", i));
                    break;
                case 2:
                    Diag.show(this, a.api(this));
                    break;
                default:
                    confirmDelete(i, a);
                    break;
            }
        }).show();
    }

    private void confirmDelete(int i, Accounts.Acc a) {
        new AlertDialog.Builder(this).setTitle("Supprimer " + a.label() + " ?")
                .setPositiveButton("Supprimer", (d, w) -> {
                    int act = Accounts.active(this);
                    accs.remove(i);
                    int next = i == act ? 0 : (i < act ? act - 1 : act);
                    Accounts.save(this, accs, next);
                    try {
                        if (accs.isEmpty()) {
                            Api.configFile(this).delete(); // main screen then asks for an account
                        } else if (i == act) {
                            Accounts.activate(this, 0);
                        }
                    } catch (Exception ignored) {
                    }
                    fill();
                })
                .setNegativeButton("Annuler", null).show();
    }
}
