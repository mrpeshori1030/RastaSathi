package com.rastasathi.voice;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private static final String PREFS_NAME = "RastaSathiVoicePrefs";
    private static final String KEY_USER_NAME = "user_name";
    private static final int REQ_RECORD_AUDIO = 201;

    private LinearLayout setupLayout, mainLayout;
    private EditText etNameInput;
    private TextView tvTopStatus, tvNetBadge, tvMicStatus, tvReplyText, tvAlertBox, tvModeInfo;
    private Button btnVoiceCmd, btnTestAlert, btnChangeName;

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean isActive = false;
    private String userName = "";
    private PowerManager.WakeLock wakeLock;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RastaSathiVoice:WakeLock");
                wakeLock.acquire(10 * 60 * 1000L);
            }
        } catch (Throwable ignored) {}

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        userName = prefs.getString(KEY_USER_NAME, "").trim();

        initTts();
        requestAudioPermissionIfNeeded();
        buildUi();

        if (TextUtils.isEmpty(userName)) {
            showSetupScreen();
        } else {
            showMainScreen();
            speakOrVibrate("Ji haan " + userName + ", RastaSathi Voice tayar hai.", true);
        }
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(new Locale("ur", "PK"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(new Locale("ur"));
                }
                tts.setSpeechRate(0.95f);
                ttsReady = true;
            }
        });
    }

    private void requestAudioPermissionIfNeeded() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQ_RECORD_AUDIO);
        }
    }

    private boolean hasInternet() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
        } else {
            @SuppressWarnings("deprecation")
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        }
    }

    private void vibratePattern(long[] pattern) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (vm != null) {
                    Vibrator v = vm.getDefaultVibrator();
                    v.vibrate(VibrationEffect.createWaveform(pattern, -1));
                }
            } else {
                @SuppressWarnings("deprecation")
                Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v.vibrate(VibrationEffect.createWaveform(pattern, -1));
                    } else {
                        @SuppressWarnings("deprecation")
                        long total = 0;
                        for (long p : pattern) total += p;
                        v.vibrate(total);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private void speakOrVibrate(String urduMessage, boolean forceVoiceIfRequested) {
        boolean online = hasInternet();
        updateNetworkUi(online);

        if (online) {
            vibratePattern(new long[]{0, 180, 90, 180});
            if (ttsReady && tts != null) {
                tts.speak(urduMessage, TextToSpeech.QUEUE_FLUSH, null, "rasta_msg");
            }
        } else {
            // Internet na ho to sirf vibration (agar voice command se direct awaaz mangi gayi ho to sirf tab awaaz)
            vibratePattern(new long[]{0, 350, 120, 350});
            if (forceVoiceIfRequested && ttsReady && tts != null) {
                tts.speak(urduMessage, TextToSpeech.QUEUE_FLUSH, null, "rasta_offline_cmd");
            }
        }
    }

    private void activateSafar(boolean fromVoiceCommand) {
        String nameToUse = TextUtils.isEmpty(userName) ? "Dost" : userName;
        isActive = true;
        String msg = "Ji haan " + nameToUse + ", main active ho gayi hoon, chalein safar shuru karein.";
        if (tvTopStatus != null) tvTopStatus.setText("● ACTIVE: " + nameToUse.toUpperCase(Locale.ROOT));
        if (tvMicStatus != null) tvMicStatus.setText("SAFARSATHI ACTIVE");
        if (tvReplyText != null) tvReplyText.setText("\"" + msg + "\"");
        if (tvAlertBox != null) tvAlertBox.setText("✅ " + nameToUse + ", safar shuru • Aagay rasta check ho raha hai");
        speakOrVibrate(msg, fromVoiceCommand);
    }

    private void deactivateSafar(boolean fromVoiceCommand) {
        String nameToUse = TextUtils.isEmpty(userName) ? "Dost" : userName;
        isActive = false;
        String msg = nameToUse + ", app off ho gayi hai.";
        if (tvTopStatus != null) tvTopStatus.setText("● STANDBY: " + nameToUse.toUpperCase(Locale.ROOT));
        if (tvMicStatus != null) tvMicStatus.setText("STANDBY / OFF");
        if (tvReplyText != null) tvReplyText.setText("\"" + msg + "\"");
        if (tvAlertBox != null) tvAlertBox.setText("⏸️ " + nameToUse + ", safar rok diya gaya hai");
        speakOrVibrate(msg, fromVoiceCommand);
    }

    private void triggerOfflineVibrateOnly() {
        String nameToUse = TextUtils.isEmpty(userName) ? "Dost" : userName;
        vibratePattern(new long[]{0, 450, 120, 450});
        if (tvAlertBox != null) {
            tvAlertBox.setText("📳 OFFLINE VIBRATE ALERT (" + nameToUse + ") • Sirf Vibration Active");
        }
        if (tvReplyText != null) {
            tvReplyText.setText("\"Offline mode: sirf vibration alert chal raha hai\"");
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            if (!TextUtils.isEmpty(userName)) {
                activateSafar(false);
                return true;
            }
        } else if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (!hasInternet()) {
                triggerOfflineVibrateOnly();
                return true;
            } else if (!TextUtils.isEmpty(userName)) {
                deactivateSafar(false);
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private void startVoiceCommand() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Voice recognition is device par available nahi hai", Toast.LENGTH_SHORT).show();
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestAudioPermissionIfNeeded();
            return;
        }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Bol kar command dein (e.g. Main Usman hoon, active ho jayein)");
        try {
            startActivityForResult(intent, 301);
        } catch (Throwable e) {
            Toast.makeText(this, "Mic open nahi ho saka", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 301 && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) {
                String heard = matches.get(0).toLowerCase(Locale.ROOT);
                if (heard.contains("band") || heard.contains("off") || heard.contains("stop") || heard.contains("roko")) {
                    deactivateSafar(true);
                } else {
                    activateSafar(true);
                }
            }
        }
    }

    private void updateNetworkUi(boolean online) {
        if (tvNetBadge != null) {
            tvNetBadge.setText(online ? "📶 INTERNET: ON (VOICE+VIB)" : "📴 INTERNET: OFF (VIBRATE ONLY)");
            tvNetBadge.setTextColor(online ? Color.parseColor("#4ADE80") : Color.parseColor("#FBBF24"));
        }
        if (tvModeInfo != null) {
            tvModeInfo.setText(online
                    ? "Vol + : Active & Urdu Voice + Vibrate  |  Vol - : Off"
                    : "Internet Band: Vol - se Sirf Vibrate  |  Bol kar Command dein");
        }
    }

    private void buildUi() {
        ScrollView rootScroll = new ScrollView(this);
        rootScroll.setFillViewport(true);
        rootScroll.setBackgroundColor(Color.parseColor("#071326"));

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(16), dp(16), dp(20));

        // Setup Screen (First-time Name)
        setupLayout = new LinearLayout(this);
        setupLayout.setOrientation(LinearLayout.VERTICAL);
        setupLayout.setGravity(Gravity.CENTER);
        setupLayout.setPadding(dp(12), dp(24), dp(12), dp(24));

        TextView setupTitle = new TextView(this);
        setupTitle.setText("RASTASATHI VOICE");
        setupTitle.setTextColor(Color.parseColor("#FBBF24"));
        setupTitle.setTextSize(24);
        setupTitle.setTypeface(null, Typeface.BOLD);
        setupTitle.setGravity(Gravity.CENTER);

        TextView setupSub = new TextView(this);
        setupSub.setText("\nApna Naam Likhein\n(App sirf aapke naam se bulayegi aur sirf is phone mein rahegi)\n");
        setupSub.setTextColor(Color.parseColor("#E2E8F0"));
        setupSub.setTextSize(14);
        setupSub.setGravity(Gravity.CENTER);

        etNameInput = new EditText(this);
        etNameInput.setHint("Apna naam likhein (e.g. Usman)");
        etNameInput.setHintTextColor(Color.parseColor("#94A3B8"));
        etNameInput.setTextColor(Color.WHITE);
        etNameInput.setTextSize(16);
        etNameInput.setSingleLine(true);
        etNameInput.setBackground(makeBox("#112240", "#F59E0B", 12));
        etNameInput.setPadding(dp(14), dp(12), dp(14), dp(12));

        Button btnSaveName = makeButton("▶ SAVE & SHURU KAREIN", "#10B981", "#06281E", 15, 54);
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54));
        saveLp.setMargins(0, dp(16), 0, 0);
        btnSaveName.setLayoutParams(saveLp);
        btnSaveName.setOnClickListener(v -> {
            String entered = etNameInput.getText().toString().trim();
            if (TextUtils.isEmpty(entered)) {
                Toast.makeText(this, "Meharbani karke apna naam likhein", Toast.LENGTH_SHORT).show();
                return;
            }
            userName = entered;
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putString(KEY_USER_NAME, userName).apply();
            showMainScreen();
            activateSafar(true);
        });

        setupLayout.addView(setupTitle);
        setupLayout.addView(setupSub);
        setupLayout.addView(etNameInput);
        setupLayout.addView(btnSaveName);

        // Main Screen
        mainLayout = new LinearLayout(this);
        mainLayout.setOrientation(LinearLayout.VERTICAL);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        tvTopStatus = new TextView(this);
        tvTopStatus.setText("● READY");
        tvTopStatus.setTextColor(Color.parseColor("#38BDF8"));
        tvTopStatus.setTextSize(13);
        tvTopStatus.setTypeface(null, Typeface.BOLD);
        tvTopStatus.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        tvNetBadge = new TextView(this);
        tvNetBadge.setText("📶 CHECKING...");
        tvNetBadge.setTextSize(12);
        tvNetBadge.setTypeface(null, Typeface.BOLD);

        topRow.addView(tvTopStatus);
        topRow.addView(tvNetBadge);
        mainLayout.addView(topRow);

        LinearLayout centerCard = new LinearLayout(this);
        centerCard.setOrientation(LinearLayout.VERTICAL);
        centerCard.setGravity(Gravity.CENTER);
        centerCard.setBackground(makeBox("#0F233C", "#F59E0B", 18));
        centerCard.setPadding(dp(16), dp(22), dp(16), dp(22));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(0, dp(14), 0, dp(12));
        centerCard.setLayoutParams(cardLp);

        tvMicStatus = new TextView(this);
        tvMicStatus.setText("STANDBY");
        tvMicStatus.setTextColor(Color.parseColor("#FBBF24"));
        tvMicStatus.setTextSize(20);
        tvMicStatus.setTypeface(null, Typeface.BOLD);
        tvMicStatus.setGravity(Gravity.CENTER);

        tvReplyText = new TextView(this);
        tvReplyText.setText("\"Bol kar ya Volume + daba kar active karein\"");
        tvReplyText.setTextColor(Color.WHITE);
        tvReplyText.setTextSize(15);
        tvReplyText.setGravity(Gravity.CENTER);
        tvReplyText.setPadding(0, dp(8), 0, 0);

        centerCard.addView(tvMicStatus);
        centerCard.addView(tvReplyText);
        mainLayout.addView(centerCard);

        tvAlertBox = new TextView(this);
        tvAlertBox.setText("⚡ Rasta Alert: Vol + se Active | Internet na ho to Vol - se Vibrate");
        tvAlertBox.setTextColor(Color.WHITE);
        tvAlertBox.setTextSize(14);
        tvAlertBox.setTypeface(null, Typeface.BOLD);
        tvAlertBox.setBackground(makeBox("#1E1B4B", "#8B5CF6", 14));
        tvAlertBox.setPadding(dp(14), dp(14), dp(14), dp(14));
        mainLayout.addView(tvAlertBox);

        tvModeInfo = new TextView(this);
        tvModeInfo.setTextColor(Color.parseColor("#CBD5E1"));
        tvModeInfo.setTextSize(12);
        tvModeInfo.setPadding(dp(2), dp(8), dp(2), dp(10));
        mainLayout.addView(tvModeInfo);

        btnVoiceCmd = makeButton("🎙️ BOL KAR COMMAND DEIN", "#F59E0B", "#090D16", 15, 56);
        btnVoiceCmd.setOnClickListener(v -> startVoiceCommand());
        mainLayout.addView(btnVoiceCmd);

        btnTestAlert = makeButton("📳 TEST VOICE & VIBRATE", "#2563EB", "#FFFFFF", 14, 52);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        tLp.setMargins(0, dp(10), 0, 0);
        btnTestAlert.setLayoutParams(tLp);
        btnTestAlert.setOnClickListener(v -> {
            String n = TextUtils.isEmpty(userName) ? "Dost" : userName;
            String warn = n + ", aagay rukawat hai, rasta change karein.";
            tvAlertBox.setText("⚠️ " + warn);
            speakOrVibrate(warn, true);
        });
        mainLayout.addView(btnTestAlert);

        btnChangeName = makeButton("✏️ NAAM BADLEIN", "#E11D48", "#FFFFFF", 14, 50);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50));
        cLp.setMargins(0, dp(10), 0, 0);
        btnChangeName.setLayoutParams(cLp);
        btnChangeName.setOnClickListener(v -> showSetupScreen());
        mainLayout.addView(btnChangeName);

        container.addView(setupLayout);
        container.addView(mainLayout);
        rootScroll.addView(container);
        setContentView(rootScroll);

        updateNetworkUi(hasInternet());
    }

    private void showSetupScreen() {
        setupLayout.setVisibility(LinearLayout.VISIBLE);
        mainLayout.setVisibility(LinearLayout.GONE);
        etNameInput.setText(userName);
    }

    private void showMainScreen() {
        setupLayout.setVisibility(LinearLayout.GONE);
        mainLayout.setVisibility(LinearLayout.VISIBLE);
        tvTopStatus.setText("● READY: " + userName.toUpperCase(Locale.ROOT));
        updateNetworkUi(hasInternet());
    }

    private GradientDrawable makeBox(String bgHex, String strokeHex, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bgHex));
        gd.setStroke(dp(2), Color.parseColor(strokeHex));
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private Button makeButton(String text, String bgHex, String fgHex, int textSp, int heightDp) {
        Button b = new Button(this);
        b.setText(text);
        b.setBackground(makeBox(bgHex, "#FFFFFF", 14));
        b.setTextColor(Color.parseColor(fgHex));
        b.setTextSize(textSp);
        b.setTypeface(null, Typeface.BOLD);
        b.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(heightDp)));
        return b;
    }

    private int dp(int val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        try {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Throwable ignored) {}
        super.onDestroy();
    }
}
