package io.github.yarimbyte.kiosk.sample;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.ArrayAdapter;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.TextView;
import io.github.yarimbyte.kiosk.FaceView;
import io.github.yarimbyte.kiosk.Kiosk;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * A home screen that needs no server and no account. The button in the middle makes the face look at the clock and the
 * battery and say what it read, with Android's own voice; the apps that may open are beside it.
 */
public final class HomeActivity extends Activity {

    /** Time to read each step. */
    private static final long STEP_MS = 1100;

    private final Handler main = new Handler(Looper.getMainLooper());
    private FaceView face;
    private TextView steps;
    private TextView answer;
    private ImageButton ask;
    private GridView grid;
    private TextToSpeech voice;
    private boolean voiceReady;
    private boolean busy;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.home);
        face = findViewById(R.id.face);
        steps = findViewById(R.id.steps);
        answer = findViewById(R.id.answer);
        ask = findViewById(R.id.ask);
        grid = findViewById(R.id.grid);
        ask.setOnClickListener(view -> {
            if (busy) finishAnswer();
            else think();
        });
        open(R.id.browser, new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).setPackage(Kiosk.browser(this)));
        open(R.id.camera, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
        open(R.id.settings, new Intent(Settings.ACTION_SETTINGS));
        findViewById(R.id.apps).setOnClickListener(view -> showApps());
        View controls = findViewById(R.id.controls);
        controls.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            int[] place = new int[2];
            controls.getLocationInWindow(place);
            face.setVoiceLine(place[1]);
        });

        voice = new TextToSpeech(this, status ->
            // It speaks the language of the words on the screen, or stays silent.
            voiceReady = status == TextToSpeech.SUCCESS
                && voice.setLanguage(getResources().getConfiguration().getLocales().get(0)) >= TextToSpeech.LANG_AVAILABLE);
        voice.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {
                main.post(() -> {
                    if (busy) face.setState(FaceView.State.SPEAKING);
                });
            }

            @Override
            public void onDone(String id) {
                main.post(HomeActivity.this::finishAnswer);
            }

            @Override
            public void onError(String id) {
                onDone(id);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        Kiosk.enter(this);
        hideBars();
    }

    @Override
    protected void onStop() {
        super.onStop();
        finishAnswer();
        grid.setVisibility(View.GONE);
    }

    @Override
    protected void onDestroy() {
        voice.shutdown();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // There is nothing behind a home screen.
        grid.setVisibility(View.GONE);
    }

    // Your app would ask its own assistant here.
    private void think() {
        busy = true;
        String time = DateFormat.getTimeFormat(this).format(new Date());
        int charge = getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        String battery = NumberFormat.getPercentInstance().format(charge / 100.0);
        face.setState(FaceView.State.THINKING);
        ask.setImageResource(R.drawable.ic_stop);
        ask.setContentDescription(getString(R.string.stop));
        answer.setText("");
        steps.setText(R.string.step_question);
        steps.setVisibility(View.VISIBLE);
        main.postDelayed(() -> steps.append("\n" + getString(R.string.step_clock, time)), STEP_MS);
        main.postDelayed(() -> steps.append("\n" + getString(R.string.step_battery, battery)), 2 * STEP_MS);
        main.postDelayed(() -> say(getString(R.string.answer, time, battery)), 3 * STEP_MS);
    }

    private void say(String words) {
        answer.setText(words);
        // Without a voice on the device the words are only shown.
        if (!voiceReady || voice.speak(words, TextToSpeech.QUEUE_FLUSH, null, "answer") != TextToSpeech.SUCCESS) {
            finishAnswer();
        }
    }

    private void finishAnswer() {
        if (!busy) return;
        busy = false;
        main.removeCallbacksAndMessages(null);
        voice.stop();
        face.setState(FaceView.State.IDLE);
        ask.setImageResource(R.drawable.ic_ask);
        ask.setContentDescription(getString(R.string.ask));
    }

    private void open(int button, Intent intent) {
        View view = findViewById(button);
        view.setVisibility(intent.resolveActivity(getPackageManager()) == null ? View.GONE : View.VISIBLE);
        view.setOnClickListener(tapped -> startActivity(intent));
    }

    private void showApps() {
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = new ArrayList<>();
        for (ResolveInfo app : getPackageManager().queryIntentActivities(launcher, 0)) {
            String name = app.activityInfo.packageName;
            if (!name.equals(getPackageName()) && Kiosk.allows(this, name)) apps.add(app);
        }
        grid.setAdapter(new ArrayAdapter<ResolveInfo>(this, 0, apps) {
            @Override
            public View getView(int at, View old, ViewGroup parent) {
                TextView view = old == null ? new TextView(HomeActivity.this) : (TextView) old;
                Drawable icon = getItem(at).loadIcon(getPackageManager());
                icon.setBounds(0, 0, dp(56), dp(56));
                view.setCompoundDrawables(null, icon, null, null);
                view.setCompoundDrawablePadding(dp(8));
                view.setGravity(Gravity.CENTER_HORIZONTAL);
                view.setMaxLines(1);
                view.setTextColor(getColor(R.color.text));
                view.setText(getItem(at).loadLabel(getPackageManager()));
                return view;
            }
        });
        grid.setOnItemClickListener((parent, view, at, id) ->
            startActivity(getPackageManager().getLaunchIntentForPackage(apps.get(at).activityInfo.packageName)));
        grid.setVisibility(View.VISIBLE);
    }

    private void hideBars() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
            return;
        }
        WindowInsetsController bars = getWindow().getInsetsController();
        bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsets.Type.systemBars());
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
