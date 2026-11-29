package local.shieldbox.iptv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * In-app player (VideoView). Live channels: UP = previous channel, DOWN = next (zapping).
 * MENU or a playback error hands the stream to VLC.
 */
public class PlayerActivity extends Activity {
    /** Channel list for zapping, set by the caller just before starting the activity. */
    static List<MainActivity.Card> zapList;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private VideoView video;
    private TextView status, banner;
    private String url, title;
    private boolean handedOff;
    private Api api;
    private int index = -1;
    private boolean zap;
    private final Runnable hideBanner = () -> banner.setVisibility(TextView.GONE);
    private final Runnable startPending = this::startStream;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Ui.compact(this)) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        url = getIntent().getStringExtra("url");
        title = getIntent().getStringExtra("title");
        index = getIntent().getIntExtra("index", -1);
        zap = zapList != null && index >= 0 && index < zapList.size();
        if (zap) {
            try {
                api = Api.load(this);
            } catch (Exception e) {
                zap = false;
            }
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        video = new VideoView(this);
        FrameLayout.LayoutParams vlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
        root.addView(video, vlp);

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(24);
        root.addView(status, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        banner = new TextView(this);
        banner.setTextColor(Color.WHITE);
        banner.setTextSize(28);
        banner.setBackgroundColor(0xAA000000);
        banner.setPadding(Ui.px(this, 24), Ui.px(this, 12), Ui.px(this, 24), Ui.px(this, 12));
        banner.setVisibility(TextView.GONE);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        blp.setMargins(Ui.px(this, 48), Ui.px(this, 36), 0, 0);
        root.addView(banner, blp);

        setContentView(root);

        if (!zap) {
            MediaController mc = new MediaController(this);
            mc.setAnchorView(video);
            video.setMediaController(mc);
        }
        video.setOnPreparedListener(mp -> {
            ui.removeCallbacks(timeout);
            status.setVisibility(TextView.GONE);
        });
        video.setOnErrorListener((mp, what, extra) -> {
            ui.removeCallbacks(timeout);
            if (zap) { // stay here so the user can keep zapping
                unavailable("Chaîne indisponible");
                return true;
            }
            Toast.makeText(this, "Erreur de lecture (" + what + "/" + extra + "), essai avec VLC", Toast.LENGTH_LONG).show();
            openInVlc();
            return true;
        });
        startStream();
        if (zap) showBanner();
    }

    private final Runnable timeout = () -> {
        video.stopPlayback();
        unavailable("Pas de réponse");
    };

    private void unavailable(String why) {
        status.setText(why + " : " + title + "\nHaut / Bas : changer de chaîne   MENU : VLC");
        status.setVisibility(TextView.VISIBLE);
    }

    private void startStream() {
        status.setText("Chargement : " + title);
        status.setVisibility(TextView.VISIBLE);
        ui.removeCallbacks(timeout);
        if (zap) ui.postDelayed(timeout, 15000);
        Map<String, String> headers = new HashMap<>();
        headers.put("User-Agent", "okhttp/3.12.1");
        video.setVideoURI(Uri.parse(url), headers);
        video.start();
    }

    private void showBanner() {
        banner.setText((index + 1) + " / " + zapList.size() + "   " + title);
        banner.setVisibility(TextView.VISIBLE);
        ui.removeCallbacks(hideBanner);
        ui.postDelayed(hideBanner, 3500);
    }

    /** step = +1 next channel, -1 previous; the stream only restarts once the user stops pressing. */
    private void zap(int step) {
        int next = index + step;
        if (next < 0 || next >= zapList.size()) { // ends of the list: stay put
            showBanner();
            return;
        }
        index = next;
        MainActivity.Card c = zapList.get(index);
        title = MainActivity.cleanTitle(c.title);
        url = api.liveUrl(c.id);
        if (!c.adult) History.add(this, c);
        ui.removeCallbacks(timeout);
        video.stopPlayback();
        status.setText("Chargement : " + title);
        status.setVisibility(TextView.VISIBLE);
        showBanner();
        ui.removeCallbacks(startPending);
        ui.postDelayed(startPending, 450);
    }

    private void openInVlc() {
        if (handedOff) return;
        handedOff = true;
        try {
            Intent it = new Intent(Intent.ACTION_VIEW);
            it.setDataAndType(Uri.parse(url), "video/*");
            it.setPackage("org.videolan.vlc");
            it.putExtra("title", title);
            startActivity(it);
        } catch (Exception e) {
            Toast.makeText(this, "VLC indisponible : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
        finish();
    }

    /** Touch: swipe up = next channel, swipe down = previous, tap = banner, long press = VLC. */
    private android.view.GestureDetector gestures;

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (zap) {
            if (gestures == null) {
                gestures = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(android.view.MotionEvent e) {
                        return true;
                    }

                    @Override
                    public boolean onFling(android.view.MotionEvent a, android.view.MotionEvent b, float vx, float vy) {
                        if (Math.abs(vy) > Math.abs(vx) && Math.abs(vy) > 500) {
                            zap(vy < 0 ? 1 : -1);
                            return true;
                        }
                        return false;
                    }

                    @Override
                    public boolean onSingleTapConfirmed(android.view.MotionEvent e) {
                        showBanner();
                        return true;
                    }

                    @Override
                    public void onLongPress(android.view.MotionEvent e) {
                        openInVlc();
                    }
                });
            }
            gestures.onTouchEvent(ev);
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent e) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            openInVlc();
            return true;
        }
        if (zap) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_CHANNEL_UP:
                    zap(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                case KeyEvent.KEYCODE_CHANNEL_DOWN:
                    zap(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    showBanner();
                    return true;
                default:
                    break;
            }
        }
        return super.onKeyDown(keyCode, e);
    }

    @Override
    protected void onStop() {
        super.onStop();
        ui.removeCallbacksAndMessages(null);
        video.stopPlayback();
        if (!handedOff) finish();
    }
}
