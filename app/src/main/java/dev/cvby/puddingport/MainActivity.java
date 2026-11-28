package dev.cvby.puddingport;
import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
public final class MainActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView view = new TextView(this);
        view.setText("PuddingPods Port\n\nDevelopment scaffold only. Hardware transport and Settings hooks are not enabled.");
        view.setTextSize(18); view.setPadding(32,48,32,32); setContentView(view);
    }
}
