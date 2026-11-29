package local.shieldbox.iptv;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

/** All playback goes through VLC (better buffering, seek, subtitles, audio tracks); built-in player is a fallback. */
final class Launch {
    private Launch() {}

    /** Live TV: in-app player so UP/DOWN can zap through {@code channels} (VLC cannot be driven from here). */
    static void playLive(Activity a, java.util.List<MainActivity.Card> channels, int index, String url, String title) {
        PlayerActivity.zapList = new java.util.ArrayList<>(channels);
        Intent it = new Intent(a, PlayerActivity.class);
        it.putExtra("url", url);
        it.putExtra("title", title);
        it.putExtra("index", index);
        a.startActivity(it);
    }

    static void play(Activity a, String url, String title) {
        Intent it = new Intent(Intent.ACTION_VIEW);
        it.setDataAndType(Uri.parse(url), "video/*");
        it.setPackage("org.videolan.vlc");
        it.putExtra("title", title);
        try {
            a.startActivity(it);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(a, "VLC introuvable, lecteur intégré utilisé", Toast.LENGTH_LONG).show();
            Intent fb = new Intent(a, PlayerActivity.class);
            fb.putExtra("url", url);
            fb.putExtra("title", title);
            a.startActivity(fb);
        }
    }
}
