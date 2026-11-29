package local.shieldbox.iptv;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.security.MessageDigest;

/** 4-digit parental code guarding the Preferences screen; entered with the remote (Up/Down = digit, OK = next). */
final class Parental {
    interface Result {
        void done(String code); // null when cancelled
    }

    private Parental() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("parental", Context.MODE_PRIVATE);
    }

    static boolean isSet(Context c) {
        return prefs(c).contains("hash");
    }

    private static String hash(String code) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(("shieldbox:" + code).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return code;
        }
    }

    static boolean check(Context c, String code) {
        return hash(code).equals(prefs(c).getString("hash", ""));
    }

    static void set(Context c, String code) {
        prefs(c).edit().putString("hash", hash(code)).apply();
    }

    static void clear(Context c) {
        prefs(c).edit().remove("hash").apply();
    }

    /** Asks for the code if one is set; calls ok when it is right (or when there is none). */
    static void gate(Activity a, Runnable ok, Runnable cancel) {
        if (!isSet(a)) {
            ok.run();
            return;
        }
        ask(a, "Code parental", code -> {
            if (code == null) {
                cancel.run();
            } else if (check(a, code)) {
                ok.run();
            } else {
                Toast.makeText(a, "Code incorrect", Toast.LENGTH_SHORT).show();
                cancel.run();
            }
        });
    }

    /** Four digit pickers in a dialog. */
    static void ask(Activity a, String title, Result r) {
        if (Ui.compact(a)) { // phone: numeric keyboard instead of the remote pickers
            final boolean[] done = {false};
            final android.widget.EditText et = new android.widget.EditText(a);
            et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            et.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
            et.setTextSize(28);
            et.setGravity(Gravity.CENTER);
            android.app.AlertDialog dlg = new android.app.AlertDialog.Builder(a).setTitle(title + " (4 chiffres)").setView(et)
                    .setPositiveButton("OK", (d, w) -> {
                        String s = et.getText().toString();
                        if (s.length() == 4) {
                            done[0] = true;
                            r.done(s);
                        } else {
                            Toast.makeText(a, "4 chiffres", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Annuler", null)
                    .create();
            dlg.setOnDismissListener(x -> {
                if (!done[0]) r.done(null);
            });
            dlg.show();
            return;
        }
        final int[] digits = new int[4];
        final int[] pos = {0};
        final TextView[] cells = new TextView[4];
        final boolean[] answered = {false};

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(Ui.px(a, 44), Ui.px(a, 30), Ui.px(a, 44), Ui.px(a, 30));
        TextView head = new TextView(a);
        head.setText(title);
        head.setTextSize(26);
        head.setTypeface(Ui.medium());
        head.setTextColor(Ui.INK);
        col.addView(head);
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, Ui.px(a, 22), 0, Ui.px(a, 14));
        for (int i = 0; i < 4; i++) {
            TextView t = new TextView(a);
            t.setTextSize(44);
            t.setTypeface(Ui.medium());
            t.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(a, 64), Ui.px(a, 84));
            lp.setMargins(Ui.px(a, 8), 0, Ui.px(a, 8), 0);
            row.addView(t, lp);
            cells[i] = t;
        }
        col.addView(row);
        TextView hint = new TextView(a);
        hint.setText("Haut / Bas : chiffre   Gauche / Droite : case   OK : valider");
        hint.setTextSize(15);
        hint.setTypeface(Ui.condensed());
        hint.setTextColor(Ui.INK_DIM);
        col.addView(hint);

        final Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        d.setContentView(col);
        Window w = d.getWindow();
        if (w != null) w.setBackgroundDrawable(Ui.shape(0xFF14161B, Ui.px(a, 18), Ui.px(a, 2), Ui.MOUNT_EDGE));

        final Runnable paint = () -> {
            for (int i = 0; i < 4; i++) {
                cells[i].setText(String.valueOf(digits[i]));
                boolean on = i == pos[0];
                cells[i].setTextColor(on ? Ui.MARKER_INK : Ui.INK);
                cells[i].setBackground(Ui.shape(on ? Ui.MARKER : 0x14FFFFFF, Ui.px(a, 12), 0, 0));
            }
        };
        paint.run();

        d.setOnKeyListener((dlg, keyCode, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_UP:
                    digits[pos[0]] = (digits[pos[0]] + 1) % 10;
                    break;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    digits[pos[0]] = (digits[pos[0]] + 9) % 10;
                    break;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    pos[0] = Math.max(0, pos[0] - 1);
                    break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    pos[0] = Math.min(3, pos[0] + 1);
                    break;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (pos[0] < 3) {
                        pos[0]++;
                    } else {
                        answered[0] = true;
                        d.dismiss();
                        r.done("" + digits[0] + digits[1] + digits[2] + digits[3]);
                        return true;
                    }
                    break;
                default:
                    if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
                        digits[pos[0]] = keyCode - KeyEvent.KEYCODE_0;
                        pos[0] = Math.min(3, pos[0] + 1);
                        break;
                    }
                    return false;
            }
            paint.run();
            return true;
        });
        d.setOnDismissListener(x -> {
            if (!answered[0]) r.done(null);
        });
        d.show();
    }
}
