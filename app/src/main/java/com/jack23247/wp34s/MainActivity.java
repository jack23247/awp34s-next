/*
 * AWP34S WP34-S Scientific Calculator Port to Android
 *
 * MainActivity.java: Java code for the interface
 *
 * Copyright (C) 2020 Pablo Martin Medrano <pablo@odkq.com>
 * Copyright (C) 2026 Ding Zhaojie <zhaojie_ding@msn.com>
 * Copyright (C) 2025 Jacopo Maltagliati <jack23247@pm.me>
 *
 * AWP34S is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * AWP34S is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with 34S.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.jack23247.wp34s;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/* Main Activity is the entrypoint for an Android Application */
public class MainActivity extends AppCompatActivity {
    static {
        // load the wp34s C library on application startup.
        System.loadLibrary("wp34s");
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        setContentView(new CalcView(this));
        setupSystemBars();
        wp34sInit();
    }

    // change system bar color to match theme
    @SuppressWarnings("deprecation")
    private void setupSystemBars() {
        Window window = getWindow();

        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS |
                WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        window.setStatusBarColor(Color.parseColor("#292729"));
        window.setNavigationBarColor(Color.parseColor("#272526"));

        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);
    }

    public static void logString(String text) {
        Log.i("WP34S.C", text);
    }

    public native int wp34sInit();
}

/*
 * Main View of the program, representing visual elements and input
 */
class CalcView extends View {
    private final Context CTX;            /* Store context */
    private final Handler HANDLER = new Handler(Looper.getMainLooper());  /* Handler for timers */

    private Bitmap BACKGROUND;        /* Active skin: portrait or landscape */
    private boolean landscape;        /* True while the landscape skin/key table is active */
    private Canvas dotsCanvas;        /* Sub Canvas used for the 6x43 dots grid */
    private final Bitmap DOTS;        /* Bitmap for the dots */
    private final Rect DOTS_RECT;     /* Geometry of the sub-canvas before drawing */

    @SuppressWarnings("FieldCanBeLocal")
    private final int ORIG_WIDTH = 800;   /* normalized key-table space, not the bitmap size */
    private final int ORIG_HEIGHT = 1300; /* normalized key-table space, not the bitmap size */
    /* Landscape key table and LCD live in skin-pixel space (2752x1720) */
    private final float LCD_RATIO_HEIGHT; /* To get Ratio of bitmap vs canvas height */
    private float ratioHeight = 0.0f;     /* Key-table units per view pixel, y axis.
                                              Used to translate touch coordinates */
    private float ratioWidth = 0.0f;      /* Key-table units per view pixel, x axis */
    private final Rect VIEW_RECT = new Rect(); /* Skin destination: aspect-preserving, centered */
    private static final int BORDER_COLOR = 0xFF292729; /* Matches the system bars */
    private static final int NAVBAR_COLOR = 0xFF272526;

    /* Settings dialog palette, sampled from the skin: grey body, orange accents */
    private static final int DIALOG_BG = 0xFF333333;
    private static final int DIALOG_BUTTON_BG = 0xFF3E3E3E; /* one step above the dialog background */
    private static final int DIALOG_ACCENT = 0xFFFFBB33;
    private static final int DIALOG_TEXT = 0xFFEEEEEE;

    /* Settings (SharedPreferences); long-press on the model label opens the dialog */
    private static final String PREFS_NAME = "wp34s_settings";
    private static final String KEY_HAPTIC = "haptic_enabled";
    private static final String KEY_STRENGTH = "haptic_strength";
    private static final String KEY_BORDER = "border_percent";
    private static final String KEY_BG_SHADE = "background_shade";
    private static final int DEFAULT_BORDER_PERCENT = 2;
    private static final int BORDER_MAX_PERCENT = 30;
    private static final int DEFAULT_BG_SHADE = 100;   /* 100 % = BORDER_COLOR */
    private static final int BG_SHADE_MAX = 200;
    private static final int DEFAULT_STRENGTH_PERCENT = 60;
    /* Strength slider position -> vibration amplitude is logarithmic;
       below this position haptics are considered off */
    private static final int HAPTIC_MIN_PERCENT = 5;
    private static final float STRENGTH_CURVE_BASE = 30f;
    /* Below ~30 ms many devices do not render the pulse at all */
    private static final int VIBE_DURATION_MS = 40;
    private static final long LONG_PRESS_MS = 600;
    private final SharedPreferences SETTINGS;
    private final Vibrator VIBRATOR;
    private boolean hapticEnabled;
    private int strengthPercent;
    private int borderPercent;
    private int bgShadePercent;
    private int bgColor = BORDER_COLOR;  /* BORDER_COLOR shaded by bgShadePercent */
    private AlertDialog settingsDialog;
    private final Runnable SHOW_SETTINGS = this::showSettingsDialog;
    private AlertDialog stackDialog;
    private final Runnable SHOW_STACK = this::showStackDialog;

    /* Typematic: holding the up/down arrow keys repeats them for fast
       menu scrolling. The firmware executes a key on release, so every
       repeat sends a release/press pair; the final UP flushes the last
       pending press through the existing wp34sPutKey(-1). */
    private static final int TYPEMATIC_START_MS = 400;
    private static final int TYPEMATIC_RATE_MS = 100;
    private static final int TYPEMATIC_KEY_UP = 24;
    private static final int TYPEMATIC_KEY_DOWN = 29;
    private int typematicKey;
    private final Runnable TYPEMATIC_TICK = new Runnable() {
        @Override
        public void run() {
            wp34sPutKey(-1);
            /* Refresh the LCD here: the heartbeat returns -1 unless the
               stopwatch runs, so it never redraws during a held key */
            if (wp34sPutKey(typematicKey) == 0) {
                invalidate();
            }
            postDelayed(TYPEMATIC_TICK, TYPEMATIC_RATE_MS);
        }
    };

    private final Paint PRESSED_PAINT;
    private boolean showPressed = false;
    /* Draw-time scratch objects, reused across frames to keep onDraw
       allocation-free (GC pressure showed up as jank and CPU load) */
    private final Paint DRAW_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint DOT_PAINT = new Paint();
    private final Paint CLEAR_PAINT = new Paint();
    private final Rect SRC_RECT = new Rect();
    private final Rect LCD_RECT = new Rect();
    private final Rect DOT_RECT = new Rect();
    private int keyLeft, keyTop, keyRight, keyBottom; // draw key feedback overlay
    private final float PRESSED_RADIUS; // Corner radius in dp

    /* Dictionary mapping strings (name of assets) to loaded Bitmaps */
    private final Map<String, Bitmap> BMP = new HashMap<>();

    /* Constructor */
    public CalcView(Context context) {
        super(context);
        this.CTX = context;
        loadAssets();

        SETTINGS = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        hapticEnabled = SETTINGS.getBoolean(KEY_HAPTIC, true);
        strengthPercent = SETTINGS.getInt(KEY_STRENGTH, DEFAULT_STRENGTH_PERCENT);
        borderPercent = Math.min(BORDER_MAX_PERCENT,
                SETTINGS.getInt(KEY_BORDER, DEFAULT_BORDER_PERCENT));
        bgShadePercent = Math.min(BG_SHADE_MAX, SETTINGS.getInt(KEY_BG_SHADE, DEFAULT_BG_SHADE));
        applyBgShade();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VIBRATOR = ((VibratorManager) context
                    .getSystemService(Context.VIBRATOR_MANAGER_SERVICE)).getDefaultVibrator();
        } else {
            VIBRATOR = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        }

        BACKGROUND = Objects.requireNonNull(this.BMP.get("portrait"));
        Bitmap fullscreen = Objects.requireNonNull(this.BMP.get("fullscreen"));
        LCD_RATIO_HEIGHT = (float) fullscreen.getHeight() / ORIG_HEIGHT;
        DOTS = Bitmap.createBitmap(fullscreen.getWidth(), fullscreen.getHeight(),
                Bitmap.Config.ARGB_8888);
        DOTS_RECT = new Rect(0, 0, DOTS.getWidth(), DOTS.getHeight());

        PRESSED_RADIUS = 4f * getResources().getDisplayMetrics().density;
        PRESSED_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
        PRESSED_PAINT.setColor(0x66FFFFFF); // Semi-transparent white, 0x66 is about 40% opacity
        PRESSED_PAINT.setStyle(Paint.Style.FILL);

        DOT_PAINT.setColor(Color.BLACK);
        DOT_PAINT.setStrokeWidth(0);
        CLEAR_PAINT.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));

        startHeartbeat();
    }

    /* Scale the RGB channels of a color by a percentage (alpha untouched) */
    private static int shadeColor(int color, int percent) {
        return Color.argb(Color.alpha(color),
                Math.min(255, Color.red(color) * percent / 100),
                Math.min(255, Color.green(color) * percent / 100),
                Math.min(255, Color.blue(color) * percent / 100));
    }

    /* Recompute the shaded background and follow it with the system bars */
    private void applyBgShade() {
        bgColor = shadeColor(BORDER_COLOR, bgShadePercent);
        if (CTX instanceof Activity) {
            Window window = ((Activity) CTX).getWindow();
            window.setStatusBarColor(bgColor);
            window.setNavigationBarColor(shadeColor(NAVBAR_COLOR, bgShadePercent));
        }
        invalidate();
    }

    /* The firmware heartbeat ticks every 100 ms and drives display refresh.
       It is paused while the window is hidden (background, screen off) so a
       stopped app does not keep the firmware loop awake. */
    private boolean heartbeatRunning;
    private final Runnable HEARTBEAT = new Runnable() {
        @Override
        public void run() {
            // heartbeat key, "pressed" every 100ms
            if (wp34sPutKey(-2) == 0) {
                invalidate(); // only refresh on screen update
            }
            HANDLER.postDelayed(this, 100);
        }
    };

    private void startHeartbeat() {
        if (!heartbeatRunning) {
            heartbeatRunning = true;
            HANDLER.post(HEARTBEAT);
        }
    }

    private void stopHeartbeat() {
        if (heartbeatRunning) {
            heartbeatRunning = false;
            HANDLER.removeCallbacks(HEARTBEAT);
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            startHeartbeat();
        } else {
            stopHeartbeat();
        }
    }

    /* Load all the pngs for the different segments on digits and parts of
     * the LCD screen from the Assets directory of the application
     */
    private void loadAssets() {
        Bitmap bitmap;
        InputStream is = null;
        AssetManager mgr = this.CTX.getAssets();
        /* To list the contents of the assets dir filesystem permissions
         * have to be granted to the app, to open the file once known it does
         * not. That is why we list all the assets to be opened here (without
         * the ending .png)
         */
        String[] fileList = {
                "0_minus", "10_1", "10_2", "10_3", "10_4", "10_5",
                "10_6", "10_7", "10_comma", "10_dot", "11_1",
                "11_2", "11_3", "11_4", "11_5", "11_6", "11_7",
                "11_comma", "11_dot", "1_1", "12_1", "12_2", "12_3",
                "12_4", "12_5", "12_6", "12_7", "12_comma", "12_dot",
                "1_2", "1_3", "1_4", "1_5", "1_6", "1_7", "1_comma",
                "1_dot", "2_1", "2_2", "2_3", "2_4", "2_5", "2_6",
                "2_7", "2_comma", "2_dot", "3_1", "3_2", "3_3",
                "3_4", "3_5", "360", "3_6", "3_7", "3_comma", "3_dot",
                "4_1", "4_2", "4_3", "4_4", "4_5", "4_6", "4_7",
                "4_comma", "4_dot", "5_1", "5_2", "5_3", "5_4",
                "5_5", "5_6", "5_7", "5_comma", "5_dot", "6_1",
                "6_2", "6_3", "6_4", "6_5", "6_6", "6_7", "6_comma",
                "6_dot", "7_1", "7_2", "7_3", "7_4", "7_5", "7_6", "7_7",
                "7_comma", "7_dot", "8_1", "8_2", "8_3", "8_4", "8_5",
                "8_6", "8_7", "8_comma", "8_dot", "9_1", "9_2", "9_3",
                "9_4", "9_5", "9_6", "9_7", "9_comma", "9_dot",
                "arrow_down", "batt", "beg", "bit_equal", "e0_minus", "e1_1",
                "e1_2", "e1_3", "e1_4", "e1_5", "e1_6", "e1_7", "e2_1",
                "e2_2", "e2_3", "e2_4", "e2_5", "e2_6", "e2_7", "e3_1",
                "e3_2", "e3_3", "e3_4", "e3_5", "e3_6", "e3_7",
                "rad", "rcl", "rpn", "small_equal", "sto", "input",
                "portrait", "landscape", "fullscreen"};

        for (String s : fileList) {
            // Log.i("WP34S.MainActivity", "path " + fileList[i]);
            try {
                String name = s + ".webp";
                is = mgr.open(name, AssetManager.ACCESS_BUFFER);
            } catch (IOException e) {
                Log.e("WP34S.MainActivity", "failed to load asset", e);
            }
            bitmap = new BitmapDrawable(getResources(), is).getBitmap();
            this.BMP.put(s, bitmap);
        }
    }

    /* Scale the skin uniformly to fit the view, centered, with the configured
       border. Ratios translate between view pixels and the normalized
       key-table space. Called on resize and on border-size changes. */
    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateViewRect();
    }

    private void updateViewRect() {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            return;
        }
        /* Pick the skin for the current orientation; rotation resizes the view
           without recreating the activity (see manifest configChanges) */
        boolean land = w > h;
        if (land != landscape) {
            landscape = land;
            BACKGROUND = Objects.requireNonNull(
                    this.BMP.get(landscape ? "landscape" : "portrait"));
        }
        float fit = 1f - borderPercent / 100f;
        float s = Math.min(w / (float) BACKGROUND.getWidth(),
                h / (float) BACKGROUND.getHeight()) * fit;
        int dw = Math.round(BACKGROUND.getWidth() * s);
        int dh = Math.round(BACKGROUND.getHeight() * s);
        VIEW_RECT.set((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh);
        float normW = landscape ? BACKGROUND.getWidth() : ORIG_WIDTH;
        float normH = landscape ? BACKGROUND.getHeight() : ORIG_HEIGHT;
        ratioWidth = normW / VIEW_RECT.width();
        ratioHeight = normH / VIEW_RECT.height();
        invalidate();
    }

    /* Slider position -> vibration amplitude on a log curve, so the low
       range (barely perceptible taps) gets fine-grained control.
       Returns 0 below the haptic threshold. */
    private int strengthAmplitude() {
        if (strengthPercent < HAPTIC_MIN_PERCENT) {
            return 0;
        }
        double curve = Math.pow(STRENGTH_CURVE_BASE, strengthPercent / 100.0);
        return Math.round(254f * (float) ((curve - 1) / (STRENGTH_CURVE_BASE - 1)));
    }

    /* Key-press vibration at the configured strength; falls back to the
       platform default haptic when the device has no vibrator. */
    private void vibrateFeedback() {
        int amplitude = strengthAmplitude();
        if (amplitude <= 0) {
            return;
        }
        if (VIBRATOR != null && VIBRATOR.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                /* createOneShot with a custom amplitude throws on vibrators
                   without amplitude control */
                VibrationEffect effect = VIBRATOR.hasAmplitudeControl()
                        ? VibrationEffect.createOneShot(VIBE_DURATION_MS, amplitude)
                        : VibrationEffect.createOneShot(VIBE_DURATION_MS,
                                VibrationEffect.DEFAULT_AMPLITUDE);
                VIBRATOR.vibrate(effect);
            } else {
                /* Pre-Oreo: the strength setting is not supported */
                VIBRATOR.vibrate(VIBE_DURATION_MS);
            }
        } else {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    /* Settings dialog: feedback and appearance, applied live.
       Opens on a long-press on the model label. */
    private void showSettingsDialog() {
        if (settingsDialog != null && settingsDialog.isShowing()) {
            return;
        }
        Context c = getContext();
        float density = getResources().getDisplayMetrics().density;
        int sidePad = Math.round(24 * density);
        int gap = Math.round(10 * density);
        ColorStateList accent = ColorStateList.valueOf(DIALOG_ACCENT);

        LinearLayout layout = new LinearLayout(c);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(sidePad, Math.round(16 * density), sidePad, 0);

        /* Feedback */
        layout.addView(sectionHeader(c, "Feedback"), spaced(gap));

        CheckBox haptic = new CheckBox(c);
        haptic.setText("Haptic feedback on key press");
        haptic.setTextColor(DIALOG_TEXT);
        haptic.setButtonTintList(accent);
        haptic.setChecked(hapticEnabled);

        TextView strengthLabel = new TextView(c);
        strengthLabel.setText("Strength: " + strengthPercent + "%");
        strengthLabel.setTextColor(DIALOG_TEXT);
        SeekBar strength = new SeekBar(c);
        strength.setMax(100);
        strength.setProgress(strengthPercent);
        strength.setProgressTintList(accent);
        strength.setThumbTintList(accent);
        haptic.setOnCheckedChangeListener((v, checked) -> {
            hapticEnabled = checked;
            SETTINGS.edit().putBoolean(KEY_HAPTIC, checked).apply();
            if (checked) {
                vibrateFeedback();
            }
        });
        strength.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                strengthLabel.setText("Strength: " + progress + "%");
                strengthPercent = progress;
                SETTINGS.edit().putInt(KEY_STRENGTH, progress).apply();
                /* Dragging below the threshold disables haptics (the slider
                   stays enabled so it can be dragged back up) */
                if (progress < HAPTIC_MIN_PERCENT) {
                    haptic.setChecked(false);
                } else if (!hapticEnabled) {
                    haptic.setChecked(true);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                if (hapticEnabled) {
                    vibrateFeedback(); // preview the new strength
                }
            }
        });

        layout.addView(haptic, spaced(gap));
        layout.addView(strengthLabel, spaced(gap));
        layout.addView(strength, spaced(gap * 2));

        /* Appearance */
        layout.addView(sectionHeader(c, "Appearance"), spaced(gap * 2));

        TextView borderLabel = new TextView(c);
        borderLabel.setText("Border size: " + borderPercent + "%");
        borderLabel.setTextColor(DIALOG_TEXT);
        SeekBar border = new SeekBar(c);
        border.setMax(BORDER_MAX_PERCENT);
        border.setProgress(borderPercent);
        border.setProgressTintList(accent);
        border.setThumbTintList(accent);
        border.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                borderLabel.setText("Border size: " + progress + "%");
                borderPercent = progress;
                SETTINGS.edit().putInt(KEY_BORDER, progress).apply();
                updateViewRect(); // live preview
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });

        layout.addView(borderLabel, spaced(gap));
        layout.addView(border, spaced(gap));

        TextView bgLabel = new TextView(c);
        bgLabel.setText("Background: " + bgShadePercent + "%");
        bgLabel.setTextColor(DIALOG_TEXT);
        SeekBar bg = new SeekBar(c);
        bg.setMax(BG_SHADE_MAX);
        bg.setProgress(bgShadePercent);
        bg.setProgressTintList(accent);
        bg.setThumbTintList(accent);
        bg.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                bgLabel.setText("Background: " + progress + "%");
                bgShadePercent = progress;
                SETTINGS.edit().putInt(KEY_BG_SHADE, progress).apply();
                applyBgShade(); // live preview
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });

        layout.addView(bgLabel, spaced(gap));
        layout.addView(bg, spaced(gap * 2));

        /* Reset defaults and feedback row */
        LinearLayout actions = new LinearLayout(c);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button reset = new Button(c);
        reset.setText("Reset defaults");
        Button feedback = new Button(c);
        feedback.setText("Report a problem");
        for (Button b : new Button[]{reset, feedback}) {
            /* Chip style matching the other popup buttons; a plain
               transparent Button loses its insets and misaligns */
            GradientDrawable chip = new GradientDrawable();
            chip.setColor(DIALOG_BUTTON_BG);
            chip.setCornerRadius(12 * density);
            b.setBackground(chip);
            b.setTextColor(accent);
            actions.addView(b, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        /* Half a gap on each inner edge so the chips do not touch */
        ((LinearLayout.LayoutParams) reset.getLayoutParams())
                .setMarginEnd(gap / 2);
        ((LinearLayout.LayoutParams) feedback.getLayoutParams())
                .setMarginStart(gap / 2);
        reset.setOnClickListener(v -> {
            hapticEnabled = true;
            strengthPercent = DEFAULT_STRENGTH_PERCENT;
            borderPercent = DEFAULT_BORDER_PERCENT;
            bgShadePercent = DEFAULT_BG_SHADE;
            SETTINGS.edit()
                    .putBoolean(KEY_HAPTIC, hapticEnabled)
                    .putInt(KEY_STRENGTH, strengthPercent)
                    .putInt(KEY_BORDER, borderPercent)
                    .putInt(KEY_BG_SHADE, bgShadePercent)
                    .apply();
            haptic.setChecked(true);
            strength.setProgress(strengthPercent);
            strengthLabel.setText("Strength: " + strengthPercent + "%");
            border.setProgress(borderPercent);
            borderLabel.setText("Border size: " + borderPercent + "%");
            bg.setProgress(bgShadePercent);
            bgLabel.setText("Background: " + bgShadePercent + "%");
            updateViewRect();
            applyBgShade();
        });
        feedback.setOnClickListener(v -> {
            AlertDialog confirm = new AlertDialog.Builder(c)
                    .setTitle("Report a problem")
                    .setMessage("Open the GitHub page jack23247/awp34s-next"
                            + " to report a problem?")
                    .setPositiveButton("Open", (d, which) -> {
                        try {
                            c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                                    "https://github.com/jack23247/awp34s-next/issues")));
                        } catch (ActivityNotFoundException e) {
                            Log.e("WP34S.MainActivity", "no browser for feedback URL", e);
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .create();
            confirm.show();
            styleDialog(confirm);
            TextView msg = confirm.findViewById(android.R.id.message);
            if (msg != null) {
                msg.setTextColor(DIALOG_TEXT);
            }
        });
        layout.addView(actions, spaced(gap));

        /* The content overflows the screen in landscape; make it scrollable */
        ScrollView scroll = new ScrollView(c);
        scroll.addView(layout, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));

        settingsDialog = new AlertDialog.Builder(c)
                .setTitle("Settings")
                .setView(scroll)
                .setNeutralButton("Manual", (d, which) ->
                        c.startActivity(new Intent(c, ManualActivity.class)))
                .setPositiveButton("Close", null)
                .create();
        settingsDialog.show();
        styleDialog(settingsDialog);
    }

    /* Calculator-style chrome for popups: grey background, orange title and buttons */
    private void styleDialog(AlertDialog dialog) {
        DialogInsets.apply(dialog);
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(20 * density);
        bg.setColor(DIALOG_BG);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(bg);
        }
        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (title != null) {
            title.setTextColor(DIALOG_ACCENT);
            title.setTypeface(Typeface.DEFAULT_BOLD);
        }
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE,
                AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
            Button button = dialog.getButton(which);
            if (button != null) {
                button.setTextColor(DIALOG_ACCENT);
            }
        }
    }

    /* Dark rounded icon button for the calculator-styled popups */
    private ImageButton iconButton(Context c, int iconRes, String description) {
        ImageButton b = new ImageButton(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(DIALOG_BUTTON_BG);
        bg.setCornerRadius(12 * getResources().getDisplayMetrics().density);
        b.setBackground(bg);
        b.setImageResource(iconRes);
        b.setColorFilter(DIALOG_ACCENT, PorterDuff.Mode.SRC_IN);
        b.setContentDescription(description);
        int pad = Math.round(10 * getResources().getDisplayMetrics().density);
        b.setPadding(pad, pad, pad, pad);
        return b;
    }

    /* Small caption-styled section header for the settings dialog */
    private static TextView sectionHeader(Context c, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextAppearance(c, android.R.style.TextAppearance_Material_Caption);
        tv.setTextColor(DIALOG_ACCENT);
        return tv;
    }

    /* Layout params with a top margin, for settings dialog rows */
    private static LinearLayout.LayoutParams spaced(int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMargin;
        return lp;
    }

    /* The LCD region within the skin: portrait is the top slice of VIEW_RECT
       (fullscreen asset ratio); landscape is the display area at the top left,
       measured from landscape.webp in skin pixels. Same ~3.2 aspect, so the
       798x230 segment overlays stretch consistently in both orientations. */
    private Rect lcdRect() {
        if (landscape) {
            LCD_RECT.set(
                    VIEW_RECT.left + Math.round(66f / ratioWidth),
                    VIEW_RECT.top + Math.round(28f / ratioHeight),
                    VIEW_RECT.left + Math.round(1506f / ratioWidth),
                    VIEW_RECT.top + Math.round(481f / ratioHeight));
        } else {
            LCD_RECT.set(VIEW_RECT.left, VIEW_RECT.top, VIEW_RECT.right,
                    VIEW_RECT.top + Math.round(VIEW_RECT.height() * LCD_RATIO_HEIGHT));
        }
        return LCD_RECT;
    }

    /* Draw asset by name over the background canvas */
    private void drawAsset(Canvas canvas, Paint p, String name) {
        Bitmap bitmap = this.BMP.get(name);
        if (bitmap == null) {
            Log.i("WP34S.MainActivity", "asset " + name + " not found ");
            return;
        }
        SRC_RECT.set(0, 0, bitmap.getWidth(), bitmap.getHeight());
        canvas.drawBitmap(bitmap, SRC_RECT, lcdRect(), p);
    }

    /* Clear dot canvas */
    private void clearDots() {
        if (dotsCanvas == null) {
            dotsCanvas = new Canvas(DOTS);
        }
        dotsCanvas.drawRect(DOTS_RECT, CLEAR_PAINT);
    }

    /* Draw the dots bitmap over the background */
    private void drawDots(Canvas canvas, Paint p) {
        canvas.drawBitmap(DOTS, DOTS_RECT, lcdRect(), p);
    }

    /* Draw a dot (rectangular square) into the dots canvas */
    private void drawDot(int x, int y) {
        int canvasX = 60 + (10 * x);
        int canvasY = 30 + (11 * y);
        DOT_RECT.set(canvasX, canvasY, canvasX + 9, canvasY + 10);
        dotsCanvas.drawRect(DOT_RECT, DOT_PAINT);
    }

    /*
       Translate relative coordinate of key down event (relative to the
       skin bitmap, not to the canvas, to keycode.

       Keycodes are as follows:

                |  0    1    2    3    4   5
             --------------------------------
             0  |  1    2    3    4    5   6
             1  |  7    8    9   10   11  12         (col + 1) + (row * 6)
             2  |    13     15   16   17  18
                |---------------------------
             3  | 19    20    21    22    23
             4  | 24    25    26    27    28         col + ((row - 3) * 5) + 19
             5  | 29    30    31    32    33
             6  | 34    35    36    37    38
             --------------------------------
                  0      1     2     3     4
     */
    private int retrieveKey(int x, int y) {
        if (landscape) {
            return retrieveKeyLandscape(x, y);
        }
        /* Abscise points of corners of buttons on top three rows */
        final int[] X_UP = {18, 137, 147, 266, 276, 395, 405, 524, 533, 653, 662, 782};
        /* Abscise points of corners of buttons on bottom four rows */
        final int[] X_DOWN = {18, 162, 172, 318, 328, 472, 482, 628, 638, 782};

        int row = retrieveRow(y);
        if (row == -1) {
            return 0;
        }
        int col = -1;

        /* Special case of the ENTER key */
        if (row == 2) {
            keyLeft = X_UP[0];
            keyRight = X_UP[3];
            if ((x >= keyLeft) && (x <= keyRight)) {
                return 13;
            }
        }

        if (row <= 2) {
            for (int i = 0; i < 6; i++) {
                keyLeft = X_UP[(i * 2)];
                keyRight = X_UP[(i * 2) + 1];
                if ((x >= keyLeft) && (x <= keyRight)) {
                    col = i;
                    break;
                }
            }
        } else {
            for (int i = 0; i < 5; i++) {
                keyLeft = X_DOWN[(i * 2)];
                keyRight = X_DOWN[(i * 2) + 1];
                if ((x >= keyLeft) && (x <= keyRight)) {
                    col = i;
                    break;
                }
            }
        }

        if (col == -1) {
            return 0;
        }
        Log.i("WP34S.MainActivity", "row" + row + " col " + col);
        if (row <= 2) {
            return (col + 1) + (row * 6);
        } else {
            return col + ((row - 3) * 5) + 19;
        }
    }

    /* "34s RPN SCIENTIFIC" label touch target (long-press opens settings),
       measured from the skins with a margin. Portrait in normalized key-table
       space (800x1300), landscape in skin pixels (2752x1720). */
    private static final int[] LABEL_RECT_PORTRAIT = {439, 540, 780, 587};
    private static final int[] LABEL_RECT_LANDSCAPE = {1806, 212, 2408, 289};

    private boolean inLabel(int x, int y) {
        int[] r = landscape ? LABEL_RECT_LANDSCAPE : LABEL_RECT_PORTRAIT;
        return x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3];
    }

    /* Landscape key table: {left, top, right, bottom, uiIndex} in skin pixels
       (2752x1720), measured from landscape.webp. UI indices match the portrait
       table so the J2C_KEY contract is untouched. ENTER spans rows 3-4. */
    private static final int[] KEY_RECTS_LANDSCAPE = {
            /* row 1 */
            72, 594, 279, 757, 1,      /* A   */
            322, 594, 529, 757, 2,     /* B   */
            570, 594, 777, 757, 3,     /* C   */
            820, 594, 1027, 757, 4,    /* D   */
            1068, 594, 1275, 757, 5,   /* CONV */
            1318, 594, 1525, 757, 6,   /* CPX */
            1590, 594, 1843, 757, 20,  /* 7 */
            1868, 594, 2121, 757, 21,  /* 8 */
            2146, 594, 2399, 757, 22,  /* 9 */
            2424, 594, 2677, 757, 23,  /* / */
            /* row 2 */
            72, 860, 279, 1023, 7,     /* STO */
            322, 860, 529, 1023, 8,    /* RCL */
            570, 860, 777, 1023, 9,    /* R/down */
            820, 860, 1027, 1023, 15,  /* x>=y */
            1068, 860, 1275, 1023, 16, /* +/- */
            1318, 860, 1525, 1023, 17, /* EEX */
            1590, 860, 1843, 1023, 25, /* 4 */
            1868, 860, 2121, 1023, 26, /* 5 */
            2146, 860, 2399, 1023, 27, /* 6 */
            2424, 860, 2677, 1023, 28, /* x */
            /* row 3 */
            72, 1150, 279, 1313, 19,   /* XEQ */
            322, 1150, 529, 1313, 24,  /* up */
            570, 1150, 777, 1313, 29,  /* down */
            820, 1150, 1275, 1313, 18, /* CLx (wide) */
            1590, 1150, 1843, 1313, 30, /* 1 */
            1868, 1150, 2121, 1313, 31, /* 2 */
            2146, 1150, 2399, 1313, 32, /* 3 */
            2424, 1150, 2677, 1313, 33, /* - */
            /* row 4 */
            72, 1428, 279, 1591, 34,   /* EXIT */
            320, 1428, 529, 1591, 10,  /* f */
            570, 1428, 779, 1593, 11,  /* g */
            820, 1428, 1027, 1593, 12, /* h */
            1068, 1428, 1275, 1591, 37, /* R/S */
            1590, 1428, 2121, 1591, 35, /* 0 (wide) */
            2146, 1428, 2399, 1591, 36, /* . */
            2424, 1428, 2677, 1591, 38, /* + */
            /* ENTER, vertical, spans rows 3-4 */
            1318, 1150, 1525, 1591, 13,
    };

    /* Landscape hit test: linear scan of the key table (37 entries) */
    private int retrieveKeyLandscape(int x, int y) {
        final int[] t = KEY_RECTS_LANDSCAPE;
        for (int i = 0; i < t.length; i += 5) {
            if (x >= t[i] && x <= t[i + 2] && y >= t[i + 1] && y <= t[i + 3]) {
                keyLeft = t[i];
                keyTop = t[i + 1];
                keyRight = t[i + 2];
                keyBottom = t[i + 3];
                Log.i("WP34S.MainActivity", "land key " + t[i + 4]);
                return t[i + 4];
            }
        }
        return 0;
    }

    /* Return the row, common to all keys */
    private int retrieveRow(int y) {
        final int OFFSET = 20; // move the keypad down for better view

        /* Coordinate points of corners of buttons in all rows */
        final int[] Y_ROW = {280, 365, 420, 504, 592, 677, 720, 808, 850, 935, 980, 1064, 1108, 1194};
        for (int i = 0; i < Y_ROW.length / 2; i++) {
            keyTop = Y_ROW[(i * 2)] + OFFSET;
            keyBottom = Y_ROW[(i * 2) + 1] + OFFSET;
            if ((y >= keyTop) && (y <= keyBottom)) {
                return i;
            }
        }
        return -1;
    }

    /* 7-segment bit layout within an asset: a:0 b:1 c:2 d:3 e:4 f:5 g:6,
       then dot:7 and comma:8 */
    private static final String[] SEG_RESOURCES = {"2", "1", "7", "3", "6", "5", "4", "dot", "comma"};

    /* Asset names per digit and exponent segment bit, precomputed so that
       onDraw builds no strings per frame */
    private static final String[] SEG_NAMES = buildSegNames();
    private static final String[] EXP_NAMES = buildExpNames();

    private static String[] buildSegNames() {
        String[] names = new String[LcdConstants.DISPLAY_DIGITS * LcdConstants.SEGS_PER_DIGIT];
        for (int i = 0; i < LcdConstants.DISPLAY_DIGITS; i++) {
            for (int b = 0; b < LcdConstants.SEGS_PER_DIGIT; b++) {
                names[i * LcdConstants.SEGS_PER_DIGIT + b] = (i + 1) + "_" + SEG_RESOURCES[b];
            }
        }
        return names;
    }

    private static String[] buildExpNames() {
        String[] names = new String[3 * LcdConstants.SEGS_PER_EXP_DIGIT];
        for (int i = 0; i < 3; i++) {
            for (int b = 0; b < LcdConstants.SEGS_PER_EXP_DIGIT; b++) {
                names[i * LcdConstants.SEGS_PER_EXP_DIGIT + b] = "e" + (i + 1) + "_" + SEG_RESOURCES[b];
            }
        }
        return names;
    }

    private void drawAssetIf(Canvas canvas, byte[] data, Paint p, String name, int index) {
        if (data[index] != 0x00) {
            drawAsset(canvas, p, name);
        }
    }

    /* onDraw is called each time the display is refreshed after calling
     * invalidate()
     */
    @Override
    protected void onDraw(Canvas canvas) {
        Paint p = DRAW_PAINT;

        /* Border area around the calculator */
        canvas.drawColor(bgColor);

        SRC_RECT.set(0, 0, BACKGROUND.getWidth(), BACKGROUND.getHeight());
        canvas.drawBitmap(BACKGROUND, SRC_RECT, VIEW_RECT, p);

        if (showPressed) {
            canvas.drawRoundRect(
                    VIEW_RECT.left + keyLeft / ratioWidth, VIEW_RECT.top + keyTop / ratioHeight,
                    VIEW_RECT.left + keyRight / ratioWidth, VIEW_RECT.top + keyBottom / ratioHeight,
                    PRESSED_RADIUS, PRESSED_RADIUS, PRESSED_PAINT);
        }

        byte[] data = wp34sGetLcdData();

        /* Digits: 9 segment bits each. Dot (7) and comma (8) are mutually
           exclusive on screen; comma wins when the firmware sets both. */
        for (int i = 0; i < LcdConstants.DISPLAY_DIGITS; i++) {
            int baseBit = i * LcdConstants.SEGS_PER_DIGIT;
            for (int bitPos = 0; bitPos < 7; bitPos++) {
                if (data[baseBit + bitPos] != 0x00) {
                    drawAsset(canvas, p, SEG_NAMES[baseBit + bitPos]);
                }
            }
            if (data[baseBit + 8] != 0x00) {
                drawAsset(canvas, p, SEG_NAMES[baseBit + 8]);
            } else if (data[baseBit + 7] != 0x00) {
                drawAsset(canvas, p, SEG_NAMES[baseBit + 7]);
            }
        }

        /* The exponent */
        for (int i = 0; i < 3; i++) {
            int baseBit = LcdConstants.SEGS_EXP_BASE + (i * LcdConstants.SEGS_PER_EXP_DIGIT);
            for (int bitPos = 0; bitPos < LcdConstants.SEGS_PER_EXP_DIGIT; bitPos++) {
                if (data[baseBit + bitPos] != 0x00) {
                    drawAsset(canvas, p, EXP_NAMES[i * LcdConstants.SEGS_PER_EXP_DIGIT + bitPos]);
                }
            }
        }

        /* The indicators */
        drawAssetIf(canvas, data, p, "0_minus", LcdConstants.MANT_SIGN);
        drawAssetIf(canvas, data, p, "e0_minus", LcdConstants.EXP_SIGN);
        drawAssetIf(canvas, data, p, "bit_equal", LcdConstants.BIG_EQ);
        drawAssetIf(canvas, data, p, "small_equal", LcdConstants.LIT_EQ);
        drawAssetIf(canvas, data, p, "arrow_down", LcdConstants.DOWN_ARR);
        drawAssetIf(canvas, data, p, "input", LcdConstants.INPUT);
        drawAssetIf(canvas, data, p, "batt", LcdConstants.BATTERY);
        drawAssetIf(canvas, data, p, "beg", LcdConstants.BEG);
        drawAssetIf(canvas, data, p, "sto", LcdConstants.STO_annun);
        drawAssetIf(canvas, data, p, "rcl", LcdConstants.RCL_annun);
        drawAssetIf(canvas, data, p, "rad", LcdConstants.RAD);
        drawAssetIf(canvas, data, p, "360", LcdConstants.DEG);
        drawAssetIf(canvas, data, p, "rpn", LcdConstants.RPN);

        clearDots();
        int index = 0;

        for (int x = 0; x < LcdConstants.BITMAP_WIDTH; x++) {
            for (int y = 0; y < 6; y++) {
                if (data[LcdConstants.MATRIX_BASE + index] != 0x00) {
                    drawDot(x, y);
                }
                index++;
            }
        }
        drawDots(canvas, p);
    }

    /*
     * Callback from the touchscreen events. Detects the relative coordinates
     * inside the parent bitmap; translate from physical coordinates to coordinates in the
     * original png, and calculate the button (if any) being pressed.
     */
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                /* View pixels -> normalized key-table space, relative to the fitted skin */
                int x = (int) ((e.getX() - VIEW_RECT.left) * ratioWidth);
                int y = (int) ((e.getY() - VIEW_RECT.top) * ratioHeight);
                int curKey = retrieveKey(x, y);
                if (curKey > 0) {
                    showPressed = true;
                    invalidate();
                    Log.i("WP34S.MainActivity", "action down " + x + " " + y + " key " + curKey);
                    if (hapticEnabled) {
                        vibrateFeedback();
                    }
                    wp34sPutKey(curKey);
                    if (curKey == TYPEMATIC_KEY_UP || curKey == TYPEMATIC_KEY_DOWN) {
                        typematicKey = curKey;
                        postDelayed(TYPEMATIC_TICK, TYPEMATIC_START_MS);
                    }
                } else if (lcdRect().contains((int) e.getX(), (int) e.getY())) {
                    /* Long-press on the LCD opens the stack view */
                    postDelayed(SHOW_STACK, LONG_PRESS_MS);
                } else if (inLabel(x, y)) {
                    /* Long-press on the model label opens the settings dialog */
                    postDelayed(SHOW_SETTINGS, LONG_PRESS_MS);
                }
                break;

            case MotionEvent.ACTION_MOVE:
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(SHOW_SETTINGS);
                removeCallbacks(SHOW_STACK);
                removeCallbacks(TYPEMATIC_TICK);
                typematicKey = 0;
                showPressed = false;
                invalidate();
                Log.i("WP34S.MainActivity", "action up");
                wp34sPutKey(-1);
                break;

            default:
                return super.onTouchEvent(e);
        }
        return true; // Must return true to receive subsequent UP events
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(SHOW_SETTINGS);
        removeCallbacks(SHOW_STACK);
        removeCallbacks(TYPEMATIC_TICK);
        if (settingsDialog != null) {
            settingsDialog.dismiss();
        }
        if (stackDialog != null) {
            stackDialog.dismiss();
        }
    }

    /* Stack view popup: long-press on the LCD. Long-press a register to copy
     * its value; the button pushes the clipboard text back onto the stack. */
    private void showStackDialog() {
        if (stackDialog != null && stackDialog.isShowing()) {
            return;
        }
        Context c = getContext();
        float density = getResources().getDisplayMetrics().density;
        int sidePad = Math.round(24 * density);
        int gap = Math.round(10 * density);

        String[] regs = wp34sGetStack();
        /* Firmware REGNAMES order: X Y Z T, then A-D when SSIZE8 is set */
        String[] labels = {"X", "Y", "Z", "T", "A", "B", "C", "D"};

        LinearLayout layout = new LinearLayout(c);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(sidePad, Math.round(16 * density), sidePad, 0);

        ClipboardManager clipboard = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        for (int i = 0; i < regs.length; i++) {
            final String label = labels[i];
            final String value = regs[i];

            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, gap / 2, 0, gap / 2);

            TextView name = new TextView(c);
            name.setText(label);
            name.setTextColor(DIALOG_ACCENT);
            name.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            name.setMinWidth(Math.round(28 * density));

            TextView val = new TextView(c);
            val.setText(value.isEmpty() ? "-" : value);
            val.setTextColor(value.isEmpty() ? Color.GRAY : DIALOG_TEXT);
            val.setTypeface(Typeface.MONOSPACE);

            row.addView(name);
            row.addView(val, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            row.setOnLongClickListener(v -> {
                clipboard.setPrimaryClip(ClipData.newPlainText("wp34s", value));
                Toast.makeText(c, "Copied " + label, Toast.LENGTH_SHORT).show();
                return true;
            });
            layout.addView(row);
        }

        /* Icon actions: copy the whole stack, paste the clipboard back */
        LinearLayout actions = new LinearLayout(c);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);

        ImageButton copyAll = iconButton(c, R.drawable.ic_content_copy, "Copy all registers");
        copyAll.setOnClickListener(v -> {
            StringBuilder stack = new StringBuilder();
            for (String value : regs) {
                if (value.isEmpty()) {
                    continue;
                }
                if (stack.length() > 0) {
                    stack.append('\n');
                }
                stack.append(value);
            }
            clipboard.setPrimaryClip(ClipData.newPlainText("wp34s", stack.toString()));
            Toast.makeText(c, "Stack copied", Toast.LENGTH_SHORT).show();
        });

        ImageButton paste = iconButton(c, R.drawable.ic_content_paste, "Paste clipboard into stack");
        paste.setOnClickListener(v -> {
            ClipData.Item item = clipboard.getPrimaryClip() != null
                    ? clipboard.getPrimaryClip().getItemAt(0) : null;
            CharSequence text = item != null ? item.coerceToText(c) : null;
            if (text != null && !text.toString().isEmpty()) {
                wp34sPaste(text.toString());
                stackDialog.dismiss();
            } else {
                Toast.makeText(c, "Clipboard is empty", Toast.LENGTH_SHORT).show();
            }
        });

        LinearLayout.LayoutParams pasteParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pasteParams.leftMargin = gap;
        actions.addView(copyAll);
        actions.addView(paste, pasteParams);
        layout.addView(actions, spaced(gap));

        stackDialog = new AlertDialog.Builder(c)
                .setTitle("Stack")
                .setView(layout)
                .setPositiveButton("Close", null)
                .create();
        stackDialog.show();
        styleDialog(stackDialog);
    }

    public native byte[] wp34sGetLcdData();

    public native int wp34sPutKey(int key);

    public native String[] wp34sGetStack();

    public native void wp34sPaste(String text);
}
