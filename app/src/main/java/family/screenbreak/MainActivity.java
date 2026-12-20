package family.screenbreak;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;

public final class MainActivity extends Activity {
    private Panel panel;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        panel = new Panel(this, null);
        setContentView(panel);
    }

    @Override protected void onResume() {
        super.onResume();
        panel.reset();
        panel.requestFocus();
        Monitor.sync(this);
    }

    @Override protected void onPause() {
        panel.reset();
        super.onPause();
    }

    void requestPermission() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } catch (android.content.ActivityNotFoundException e) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            } catch (android.content.ActivityNotFoundException ignored) {
                panel.message = "请通过 ADB 开启悬浮窗权限";
                panel.invalidate();
            }
        }
    }
}
