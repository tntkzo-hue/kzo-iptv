package local.shieldbox.iptv;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** A titled screen with a list of rows {label, detail, "1"/"0" optional state}; subclasses fill and handle them. */
abstract class BasePrefs extends Activity {
    protected final Handler ui = new Handler(Looper.getMainLooper());
    protected final List<String[]> rows = new ArrayList<>();
    protected LinearLayout root, bar;
    protected TextView note;
    protected ListView list;
    private BaseAdapter adapter;

    protected abstract void onRow(int pos);

    protected void onRowLong(int pos) {}

    protected void build(String titleText) {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.room());
        final boolean compact = Ui.compact(this);
        if (compact) root.setPadding(Ui.px(this, 14), Ui.px(this, 14), Ui.px(this, 14), Ui.px(this, 8));
        else root.setPadding(Ui.px(this, 64), Ui.px(this, 34), Ui.px(this, 64), Ui.px(this, 20));

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextSize(compact ? 22 : 28);
        title.setTypeface(Ui.light());
        title.setTextColor(Ui.INK);
        root.addView(title);

        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(0, Ui.px(this, 10), 0, 0);
        bar.setVisibility(View.GONE);
        root.addView(bar);

        note = new TextView(this);
        note.setTextSize(16);
        note.setTypeface(Ui.condensed());
        note.setTextColor(Ui.INK_DIM);
        note.setPadding(0, Ui.px(this, 8), 0, Ui.px(this, 8));
        root.addView(note);

        list = new ListView(this);
        list.setSelector(new ColorDrawable(Ui.alpha(Ui.MARKER, 0.22f)));
        list.setDivider(null);
        list.setVerticalScrollBarEnabled(false);
        adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return rows.size();
            }

            @Override
            public Object getItem(int i) {
                return rows.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View v, ViewGroup p) {
                TextView t = v instanceof TextView ? (TextView) v : new TextView(BasePrefs.this);
                String[] r = rows.get(i);
                boolean off = r.length > 2 && r[2].equals("0");
                t.setTextSize(Ui.compact(BasePrefs.this) ? 16 : 22);
                t.setTypeface(Ui.condensed());
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setPadding(Ui.px(BasePrefs.this, 16), Ui.px(BasePrefs.this, 12), Ui.px(BasePrefs.this, 16), Ui.px(BasePrefs.this, 12));
                String mark = r.length > 2 ? (off ? "☐  " : "☑  ") : "";
                String s = mark + r[0] + (r[1] == null || r[1].isEmpty() ? "" : "     " + r[1]);
                android.text.SpannableString sp = new android.text.SpannableString(s);
                int cut = mark.length() + r[0].length();
                sp.setSpan(new android.text.style.ForegroundColorSpan(off ? Ui.INK_DIM : Ui.INK), 0, cut, 0);
                sp.setSpan(new android.text.style.ForegroundColorSpan(Ui.INK_DIM), cut, s.length(), 0);
                t.setText(sp);
                t.setTextColor(Color.WHITE);
                return t;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> onRow(pos));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            onRowLong(pos);
            return true;
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    protected void refreshRows() {
        ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
    }
}
