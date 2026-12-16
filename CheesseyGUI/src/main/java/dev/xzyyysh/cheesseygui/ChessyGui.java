package dev.xzyyysh.cheesseygui;

import android.app.Activity;
import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.Resources;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Region;
import android.os.IBinder;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.os.Handler;
import android.os.Looper;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.SurfaceControl;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import androidx.annotation.Keep;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.view.ContextThemeWrapper;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import android.widget.Toast;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.File;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.IntConsumer;

import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.ChessySettings;
import dev.xzyyysh.chessengine.MaiaModelInitializer;
import dev.xzyyysh.chessengine.engine.ChessyHuman;
import dev.xzyyysh.chessengine.engine.ChessyUci;
import dev.xzyyysh.chessengine.live.ChessyLive;
import dev.xzyyysh.chessengine.live.ChessyReview;
import dev.xzyyysh.chessengine.live.ChessyOverlay;
import dev.xzyyysh.chessengine.runtime.ChessyContext;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;

@Keep
public final class ChessyGui {

    private static final String PREFS = "chessy_gui";
    private static final String KEY_BUTTON_X = "button_x";
    private static final String KEY_BUTTON_Y = "button_y";
    private static final String KEY_APPEARANCE = "appearance";
    private static final String KEY_LANGUAGE = "language";
    private static final String KEY_OPACITY = "opacity";
    private static final String KEY_MENU_SIZE = "menu_size";
    private static final String KEY_MENU_WIDTH = "menu_width";
    private static final String KEY_MENU_HEIGHT = "menu_height";
    private static final int MIN_OPACITY = 20;
    private static final int MAX_OPACITY = 100;
    private static final int DEFAULT_OPACITY = 95;
    private static final String DARK = "dark";
    private static final String LIGHT = "light";
    private static final String ENGLISH = "en";
    private static final int BUTTON_DP = 52;
    private static final int MIN_MENU_DP = 260;
    private static final int MAX_MENU_DP = 380;
    private static final int MARGIN_DP = 8;
    private static final long STATUS_MS = 500L;
    private static final long TITLE_MS = 60L;
    private static final long MANUAL_GRACE_MS = 1500L;
    private static final long[] HOST_RETRY_MS = {80L, 220L, 480L, 900L, 1500L};

    private static volatile boolean switchingTheme;
    private static volatile boolean warming;
    private static volatile long manualAt;
    private static volatile boolean manualSaw;
    private static WeakReference<Activity> attached;
    private static FrameLayout overlay;
    private static View button;
    private static View menu;
    private static TextView title;
    private static String titleLabel;
    private static float hue;
    private static boolean open;
    private static boolean announced;
    private static boolean configOpen;
    private static WindowManager window;
    private static WindowManager.LayoutParams windowParams;
    private static boolean windowHosted;
    private static boolean systemHosted;
    private static Object touchInsets;
    private static boolean streamGuard;
    private static boolean arrowGuard;
    private static int lastArrowCount = 3;
    private static boolean hiddenApiReady;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static int hostRetryAttempt;
    private static WeakReference<Activity> hostRetryTarget;

    private static final Runnable titleTick = new Runnable() {
        @Override
        public void run() {
            if (title == null || !open) {
                return;
            }
            hue = (hue + 4f) % 360f;
            paintTitle();
            MAIN.postDelayed(this, TITLE_MS);
        }
    };

    private static final Runnable status = new Runnable() {
        @Override
        public void run() {
            if (!open) {
                return;
            }
            refresh();
            MAIN.postDelayed(this, STATUS_MS);
        }
    };

    private ChessyGui() {
    }

    public static void attachHome(Activity activity) {
        try {
            boolean ok = attach(activity);
            if (ok && !announced) {
                announced = true;
                Toast.makeText(activity, text(activity, R.string.chessy_gui_loaded),
                        Toast.LENGTH_LONG).show();
            } else if (!ok) {
                failure(activity, R.string.chessy_gui_failed,
                        text(activity, R.string.chessy_gui_no_host));
            }
        } catch (Throwable throwable) {
            Cheessey.e("gui home failed", throwable);
            failure(activity, R.string.chessy_gui_failed, stack(throwable));
        }
    }

    public static boolean attach(Activity activity) {
        if (activity == null) {
            return false;
        }
        boolean restoreOpen = open;
        boolean restoreConfig = configOpen;
        Activity current = attached == null ? null : attached.get();
        if (current == activity && overlay != null && overlay.getParent() != null) {
            if (!windowHosted) {
                scheduleHostRetry(activity);
            }
            return true;
        }
        if (current != null && current != activity) {
            detach(current);
        }
        if (!(activity.getWindow().getDecorView() instanceof ViewGroup)) {
            return false;
        }
        Context host = host(activity);
        if (host == null) {
            Cheessey.e("gui host context missing for " + activity.getClass().getName());
            return false;
        }
        Context themed = new ContextThemeWrapper(host,
                LIGHT.equals(appearance(host)) ? R.style.ChessyGuiTheme_Light : R.style.ChessyGuiTheme);
        LayoutInflater inflater = LayoutInflater.from(themed);
        FrameLayout root = new FrameLayout(host);
        root.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setClipChildren(false);
        root.setClipToPadding(false);
        root.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                MAIN.post(ChessyGui::ensureVisible);
            }
        });

        View pill = inflater.inflate(R.layout.chessy_gui_button, root, false);
        View panel = inflater.inflate(R.layout.chessy_gui_menu, root, false);
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                menuWidth(host), menuHeight(host));
        panel.setLayoutParams(panelParams);
        panel.setVisibility(View.GONE);
        root.addView(panel);
        root.addView(pill);

        View grip = panel.findViewById(R.id.chessy_gui_resize);
        if (grip != null) {
            grip.setOnTouchListener(new Resize(panel));
        }
        overlay = root;
        button = pill;
        menu = panel;
        if (!attachWindow(activity, root)) {
            ((ViewGroup) activity.getWindow().getDecorView()).addView(root);
            scheduleHostRetry(activity);
        }
        if (root.getParent() == null) {
            overlay = null;
            button = null;
            menu = null;
            return false;
        }
        ChessyOverlay.host(root, activity);
        open = false;
        configOpen = false;
        attached = new WeakReference<>(activity);
        syncStreaming(root);

        title = panel.findViewById(R.id.chessy_gui_title);
        titleLabel = version(host);
        paintTitle();
        title.setOnTouchListener(new Drag(panel, null, ChessyGui::saveMenu, null));

        TextView footer = panel.findViewById(R.id.chessy_gui_footer);
        footer.setText(text(host, R.string.chessy_gui_footer, guestVersion(host)));

        Switch enable = panel.findViewById(R.id.chessy_gui_enable);
        CheckBox suggestions = panel.findViewById(R.id.chessy_gui_arrows);
        CheckBox auto = panel.findViewById(R.id.chessy_gui_auto);
        CheckBox humanize = panel.findViewById(R.id.chessy_gui_humanize);
        CheckBox streaming = panel.findViewById(R.id.chessy_gui_streaming);
        Button presetPrev = panel.findViewById(R.id.chessy_gui_preset_prev);
        Button presetNext = panel.findViewById(R.id.chessy_gui_preset_next);
        Button analyze = panel.findViewById(R.id.chessy_gui_analyze);
        Button close = panel.findViewById(R.id.chessy_gui_close);
        SeekBar depth = panel.findViewById(R.id.chessy_gui_depth);
        TextView depthValue = panel.findViewById(R.id.chessy_gui_depth_value);

        enable.setOnCheckedChangeListener((buttonView, checked) -> {
            ChessySettings settings = ChessySettings.active();
            save(host, checked, settings.autoRun(), settings.depth(), settings.humanize(),
                    settings.preset(), settings.arrows());
        });
        SeekBar arrowCount = panel.findViewById(R.id.chessy_gui_arrow_count);
        TextView arrowCountValue = panel.findViewById(R.id.chessy_gui_arrow_count_value);
        suggestions.setOnCheckedChangeListener((view, checked) -> {
            if (arrowGuard) {
                return;
            }
            arrowGuard = true;
            try {
                ChessySettings settings = ChessySettings.active();
                int count = checked
                        ? (settings.arrows() > 0 ? settings.arrows() : Math.max(1, lastArrowCount))
                        : 0;
                if (count > 0) {
                    lastArrowCount = count;
                }
                save(host, settings.enabled(), settings.autoRun(), settings.depth(),
                        settings.humanize(), settings.preset(), count);
                if (arrowCount != null) {
                    arrowCount.setProgress(count);
                }
                updateArrowCount(arrowCountValue, count);
                // Repaint immediately so the badge can stay visible while arrows switch.
                ChessyLive.repaint();
            } finally {
                arrowGuard = false;
            }
        });
        if (arrowCount != null) {
            arrowCount.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    updateArrowCount(arrowCountValue, progress);
                    if (!fromUser || arrowGuard) {
                        return;
                    }
                    arrowGuard = true;
                    try {
                        boolean want = progress > 0;
                        if (suggestions.isChecked() != want) {
                            suggestions.setChecked(want);
                        }
                    } finally {
                        arrowGuard = false;
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar bar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar bar) {
                    int value = bar.getProgress();
                    if (value > 0) {
                        lastArrowCount = value;
                    }
                    ChessySettings.active().withArrows(value)
                            .save(CheesseyPaths.of(host).getRoot());
                    updateArrowCount(arrowCountValue, value);
                    ChessyLive.repaint();
                }
            });
        }
        auto.setOnCheckedChangeListener((view, checked) -> {
            ChessySettings settings = ChessySettings.active();
            save(host, settings.enabled(), checked, settings.depth(), settings.humanize(),
                    settings.preset(), settings.arrows());
            updateAnalyze(analyze, auto, checked, manualBusy(ChessyLive.status()));
        });
        humanize.setOnCheckedChangeListener((view, checked) -> {
            ChessySettings settings = ChessySettings.active();
            save(host, settings.enabled(), settings.autoRun(), settings.depth(), checked,
                    settings.preset(), settings.arrows());
            updatePreset(panel, checked, ChessyHuman.preset(settings.preset()));
        });
        if (streaming != null) {
            streaming.setChecked(ChessySettings.active().streaming());
            streaming.setOnCheckedChangeListener((view, checked) -> toggleStreaming(host, checked));
        }
        presetPrev.setOnClickListener(clicked -> shiftPreset(host, panel, -1));
        presetNext.setOnClickListener(clicked -> shiftPreset(host, panel, 1));
        analyze.setOnClickListener(clicked -> {
            if (!ChessySettings.active().enabled()) {
                note(host, text(host, R.string.chessy_gui_need_enable));
                return;
            }
            if (!ChessyLive.inGame()) {
                note(host, text(host, R.string.chessy_gui_need_game));
                return;
            }
            manualAt = System.currentTimeMillis();
            manualSaw = false;
            ChessyLive.analyzeNow();
            updateAnalyze(analyze, auto, ChessySettings.active().autoRun(),
                    manualBusy(ChessyLive.status()));
        });
        close.setOnClickListener(clicked -> {
            if (configOpen) {
                showConfig(host, false);
            } else {
                close(host);
            }
        });

        ImageButton settings = panel.findViewById(R.id.chessy_gui_settings);
        settings.setOnClickListener(clicked -> showConfig(host, true));
        bindSpinner(host, panel, R.id.chessy_gui_appearance_spinner,
                R.array.chessy_gui_appearance_entries, LIGHT.equals(appearance(host)) ? 1 : 0,
                position -> switchAppearance(host, position == 1));
        bindSpinner(host, panel, R.id.chessy_gui_language_spinner,
                R.array.chessy_gui_language_entries, 0,
                position -> {
                    pref(host).edit().putString(KEY_LANGUAGE, ENGLISH).apply();
                    rebuild(host, true);
                });
        Spinner engineSpinner = panel.findViewById(R.id.chessy_gui_engine_spinner);
        if (engineSpinner != null) {
            ArrayAdapter<CharSequence> engineAdapter = ArrayAdapter.createFromResource(
                    panel.getContext(), R.array.chessy_gui_engine_entries,
                    R.layout.chessy_gui_spinner_item);
            engineAdapter.setDropDownViewResource(R.layout.chessy_gui_spinner_dropdown_item);
            engineSpinner.setAdapter(engineAdapter);
            engineSpinner.setSelection(
                    enginePosition(ChessySettings.active().engineType()), false);
            engineSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    int type = engineType(position);
                    if (type == ChessySettings.active().engineType()) {
                        return;
                    }
                    selectEngine(host, type);
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                }
            });
        }

        Spinner playerSpinner = panel.findViewById(R.id.chessy_gui_player_spinner);
        if (playerSpinner != null) {
            ArrayAdapter<CharSequence> playerAdapter = ArrayAdapter.createFromResource(
                    panel.getContext(), R.array.chessy_gui_player_entries,
                    R.layout.chessy_gui_spinner_item);
            playerAdapter.setDropDownViewResource(R.layout.chessy_gui_spinner_dropdown_item);
            playerSpinner.setAdapter(playerAdapter);
            playerSpinner.setSelection(
                    playerPosition(ChessySettings.active().playerColor()), false);
            playerSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    int color = playerColor(position);
                    if (color == ChessySettings.active().playerColor()) {
                        return;
                    }
                    ChessySettings.active().withPlayerColor(color)
                            .save(CheesseyPaths.of(host).getRoot());
                    // The old suggestions belonged to the previous side; repaint the review badge
                    // while the next analysis is pending.
                    ChessyLive.repaint();
                    refresh();
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                }
            });
        }

        Spinner paletteSpinner = panel.findViewById(R.id.chessy_gui_palette_spinner);
        if (paletteSpinner != null) {
            ArrayAdapter<CharSequence> paletteAdapter = ArrayAdapter.createFromResource(
                    panel.getContext(), R.array.chessy_gui_arrow_palette_entries,
                    R.layout.chessy_gui_spinner_item);
            paletteAdapter.setDropDownViewResource(R.layout.chessy_gui_spinner_dropdown_item);
            paletteSpinner.setAdapter(paletteAdapter);
            paletteSpinner.setSelection(ChessySettings.active().arrowPalette(), false);
            paletteSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (position == ChessySettings.active().arrowPalette()) {
                        return;
                    }
                    ChessySettings.active().withArrowPalette(position)
                            .save(CheesseyPaths.of(host).getRoot());
                    Activity screen = attached == null ? null : attached.get();
                    if (screen != null) {
                        ChessyOverlay.refresh(screen);
                    }
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                }
            });
        }

        Spinner reviewSpinner = panel.findViewById(R.id.chessy_gui_review_spinner);
        if (reviewSpinner != null) {
            ArrayAdapter<CharSequence> reviewAdapter = ArrayAdapter.createFromResource(
                    panel.getContext(), R.array.chessy_gui_review_entries,
                    R.layout.chessy_gui_spinner_item);
            reviewAdapter.setDropDownViewResource(R.layout.chessy_gui_spinner_dropdown_item);
            reviewSpinner.setAdapter(reviewAdapter);
            reviewSpinner.setSelection(ChessySettings.active().reviewFilter(), false);
            reviewSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (position == ChessySettings.active().reviewFilter()) {
                        return;
                    }
                    ChessySettings.active().withReviewFilter(position)
                            .save(CheesseyPaths.of(host).getRoot());
                    ChessyLive.repaint();
                    refresh();
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                }
            });
        }

        SeekBar elo = panel.findViewById(R.id.chessy_gui_elo);
        TextView eloValue = panel.findViewById(R.id.chessy_gui_elo_value);
        if (elo != null) {
            elo.setProgress((ChessySettings.active().elo() - 800) / 100);
            elo.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    if (eloValue != null) {
                        eloValue.setText(text(host, R.string.chessy_gui_elo_value, 800 + progress * 100));
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar bar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar bar) {
                    int value = 800 + bar.getProgress() * 100;
                    ChessySettings.active().withElo(value)
                            .save(CheesseyPaths.of(host).getRoot());
                    refresh();
                }
            });
        }
        updateEngineVisibility(panel);

        SeekBar opacity = panel.findViewById(R.id.chessy_gui_opacity);
        TextView opacityValue = panel.findViewById(R.id.chessy_gui_opacity_value);
        opacity.setProgress(opacity(host) - MIN_OPACITY);
        opacityValue.setText(text(host, R.string.chessy_gui_opacity_value, opacity(host)));
        opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int value = MIN_OPACITY + progress;
                opacityValue.setText(text(host, R.string.chessy_gui_opacity_value, value));
                applyOpacity(value);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                pref(host).edit()
                        .putInt(KEY_OPACITY, MIN_OPACITY + bar.getProgress()).apply();
            }
        });
        applyOpacity(opacity(host));
        depth.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                depthValue.setText(Integer.toString(ChessySettings.MIN_DEPTH + progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                ChessySettings settings = ChessySettings.active();
                int value = ChessySettings.MIN_DEPTH + bar.getProgress();
                save(host, settings.enabled(), settings.autoRun(), value, settings.humanize(),
                        settings.preset(), settings.arrows());
            }
        });

        pill.setOnTouchListener(new Drag(pill, ChessyGui::open, ChessyGui::saveButton, pill));
        sync(host, panel);
        positionButton(host);
        if (restoreOpen) {
            open();
            if (restoreConfig) {
                showConfig(host, true);
            }
        }
        return true;
    }

    public static void detach(Activity activity) {
        Activity current = attached == null ? null : attached.get();
        if (current != activity) {
            return;
        }
        MAIN.removeCallbacks(hostRetryRunnable);
        hostRetryTarget = null;
        hostRetryAttempt = 0;
        MAIN.removeCallbacks(status);
        MAIN.removeCallbacks(titleTick);
        title = null;
        titleLabel = null;
        ChessyOverlay.host(null, null);
        if (overlay != null) {
            ViewTreeObserver observer = overlay.getViewTreeObserver();
            if (touchInsets != null && observer.isAlive()) {
                try {
                    HiddenApiBypass.invoke(ViewTreeObserver.class, observer,
                            "removeOnComputeInternalInsetsListener", touchInsets);
                } catch (Throwable ignored) {
                    try {
                        Class<?> listener = Class.forName(
                                "android.view.ViewTreeObserver$OnComputeInternalInsetsListener");
                        Method remove = ViewTreeObserver.class.getDeclaredMethod(
                                "removeOnComputeInternalInsetsListener", listener);
                        remove.setAccessible(true);
                        remove.invoke(observer, touchInsets);
                    } catch (Throwable ignoredToo) {
                    }
                }
            }
            if (windowHosted && window != null) {
                try {
                    window.removeView(overlay);
                } catch (Throwable throwable) {
                    Cheessey.e("gui window remove failed", throwable);
                }
            } else {
                ViewGroup parent = overlay.getParent() instanceof ViewGroup
                        ? (ViewGroup) overlay.getParent() : null;
                if (parent != null) {
                    parent.removeView(overlay);
                }
            }
        }
        touchInsets = null;
        windowHosted = false;
        systemHosted = false;
        window = null;
        windowParams = null;
        overlay = null;
        button = null;
        menu = null;
        attached = null;
    }

    private static boolean attachWindow(Activity activity, View root) {
        return attachWindow(activity, root, false);
    }

    private static boolean attachWindow(Activity activity, View root, boolean allowSystem) {
        if (activity == null || root == null) {
            return false;
        }
        WindowManager manager = activity.getWindowManager();
        if (manager == null) {
            Cheessey.e("gui overlay window manager unavailable");
            return false;
        }
        IBinder token = activity.getWindow().getDecorView().getWindowToken();
        if (token == null) {
            token = activity.getWindow().getAttributes().token;
        }
        if (token == null) {
            Cheessey.e("gui overlay window token unavailable");
            if (allowSystem && Settings.canDrawOverlays(activity)) {
                return addWindow(manager, root, null);
            }
            return false;
        }
        if (addWindow(manager, root, token)) {
            return true;
        }
        if (allowSystem && Settings.canDrawOverlays(activity)) {
            Cheessey.w("gui panel window failed, trying system overlay");
            return addWindow(manager, root, null);
        }
        return false;
    }

    /**
     * Add the overlay as a separate window. A null token means TYPE_APPLICATION_OVERLAY, which
     * requires the SYSTEM_ALERT_WINDOW app-op. This path is used when the activity decor has no
     * window token yet (for example immediately after onCreate/onResume).
     */
    private static boolean addWindow(WindowManager manager, View root, IBinder token) {
        boolean system = token == null;
        int type = system
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_APPLICATION_PANEL;
        try {
            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            if (!system) {
                params.token = token;
            }
            params.gravity = Gravity.TOP | Gravity.START;
            params.x = 0;
            params.y = 0;
            manager.addView(root, params);
            window = manager;
            windowParams = params;
            windowHosted = true;
            systemHosted = system;
            if (!installTouchRegion(root)) {
                Cheessey.w("gui touch region unavailable, using decor fallback");
                try {
                    manager.removeView(root);
                } catch (Throwable ignored) {
                }
                window = null;
                windowParams = null;
                windowHosted = false;
                systemHosted = false;
                return false;
            }
            Cheessey.i("gui overlay window ready type=" + (system ? "system" : "panel"));
            return true;
        } catch (Throwable throwable) {
            Cheessey.e("gui overlay window failed type=" + (system ? "system" : "panel")
                    + ", using decor fallback", throwable);
            if (windowHosted && window != null && root.getParent() != null) {
                try {
                    window.removeView(root);
                } catch (Throwable ignored) {
                }
            }
            window = null;
            windowParams = null;
            windowHosted = false;
            systemHosted = false;
            return false;
        }
    }

    private static boolean rehost(Activity activity, View root, boolean allowSystem) {
        if (activity == null || root == null || windowHosted) {
            return false;
        }
        ViewGroup parent = root.getParent() instanceof ViewGroup
                ? (ViewGroup) root.getParent() : null;
        ViewGroup.LayoutParams parentParams = root.getLayoutParams();
        if (parent != null) {
            try {
                parent.removeView(root);
            } catch (Throwable throwable) {
                Cheessey.w("gui overlay detach for rehost failed: " + throwable);
            }
        }
        if (attachWindow(activity, root, allowSystem)) {
            return true;
        }
        if (parent != null && root.getParent() == null) {
            try {
                if (parentParams == null) {
                    parent.addView(root);
                } else {
                    parent.addView(root, parentParams);
                }
            } catch (Throwable throwable) {
                Cheessey.e("gui overlay decor restore failed", throwable);
            }
        }
        return false;
    }

    private static void scheduleHostRetry(Activity activity) {
        if (activity == null || windowHosted) {
            return;
        }
        MAIN.removeCallbacks(hostRetryRunnable);
        hostRetryTarget = new WeakReference<>(activity);
        hostRetryAttempt = 0;
        MAIN.postDelayed(hostRetryRunnable, HOST_RETRY_MS[0]);
    }

    private static final Runnable hostRetryRunnable = new Runnable() {
        @Override
        public void run() {
            Activity activity = hostRetryTarget == null ? null : hostRetryTarget.get();
            if (activity == null || attached == null || attached.get() != activity) {
                hostRetryTarget = null;
                hostRetryAttempt = 0;
                return;
            }
            if (windowHosted || overlay == null) {
                hostRetryTarget = null;
                hostRetryAttempt = 0;
                return;
            }
            int attempt = hostRetryAttempt;
            boolean last = attempt >= HOST_RETRY_MS.length - 1;
            if (rehost(activity, overlay, last)) {
                Cheessey.i("gui overlay window hosted after retry attempt=" + attempt);
                syncStreaming(overlay);
                hostRetryTarget = null;
                hostRetryAttempt = 0;
                return;
            }
            if (!last) {
                hostRetryAttempt = attempt + 1;
                MAIN.postDelayed(this, HOST_RETRY_MS[hostRetryAttempt]);
                return;
            }
            Cheessey.w("gui overlay window retry exhausted");
            hostRetryTarget = null;
            hostRetryAttempt = 0;
        }
    };

    /**
     * A full-screen window would normally swallow every touch. Mark only the visible panel/button
     * rectangles as touchable so the chessboard underneath keeps working.
     */
    private static boolean installTouchRegion(View root) {
        ViewTreeObserver observer = root.getViewTreeObserver();
        if (!observer.isAlive()) {
            return false;
        }
        prepareHiddenApi();
        try {
            // OnComputeInternalInsetsListener / InternalInsetsInfo are hidden framework classes,
            // so the listener is a dynamic proxy and the region is updated through reflection.
            Class<?> listener = Class.forName(
                    "android.view.ViewTreeObserver$OnComputeInternalInsetsListener");
            Object proxy = Proxy.newProxyInstance(listener.getClassLoader(),
                    new Class<?>[]{listener}, (instance, method, args) -> {
                        switch (method.getName()) {
                            case "onComputeInternalInsets":
                                if (args != null && args.length == 1) {
                                    applyTouchRegion(args[0]);
                                }
                                return null;
                            case "equals":
                                return args != null && args.length == 1 && instance == args[0];
                            case "hashCode":
                                return System.identityHashCode(instance);
                            case "toString":
                                return "ChessyTouchRegion";
                            default:
                                break;
                        }
                        Class<?> type = method.getReturnType();
                        if (type == boolean.class) {
                            return false;
                        }
                        if (type == int.class) {
                            return 0;
                        }
                        return null;
                    });
            try {
                HiddenApiBypass.invoke(ViewTreeObserver.class, observer,
                        "addOnComputeInternalInsetsListener", proxy);
            } catch (Throwable throwable) {
                Cheessey.w("touch region add via bypass failed: " + throwable);
                Method add = ViewTreeObserver.class.getDeclaredMethod(
                        "addOnComputeInternalInsetsListener", listener);
                add.setAccessible(true);
                add.invoke(observer, proxy);
            }
            touchInsets = proxy;
            return true;
        } catch (Throwable throwable) {
            Cheessey.e("touch region unavailable", throwable);
            touchInsets = null;
            return false;
        }
    }

    private static void applyTouchRegion(Object info) {
        if (info == null) {
            return;
        }
        try {
            boolean regionSet = setTouchableRegion(info);
            // InternalInsetsInfo.touchableRegion is a Region, not a Rect. Only switch to
            // TOUCHABLE_INSETS_REGION after the region has been populated; otherwise an empty
            // region makes the whole overlay window untouchable.
            setTouchableInsets(info, regionSet ? 3 : 0);
        } catch (Throwable throwable) {
            Cheessey.e("touch region update failed", throwable);
        }
    }

    private static boolean setTouchableRegion(Object info) throws Throwable {
        Object value = null;
        try {
            Field field = info.getClass().getDeclaredField("touchableRegion");
            field.setAccessible(true);
            value = field.get(info);
        } catch (Throwable throwable) {
            for (Field field : HiddenApiBypass.getInstanceFields(info.getClass())) {
                if ("touchableRegion".equals(field.getName())) {
                    field.setAccessible(true);
                    value = field.get(info);
                    break;
                }
            }
        }
        if (value instanceof Region) {
            Region region = (Region) value;
            region.setEmpty();
            return addTouchable(region, button) | addTouchable(region, menu);
        }
        if (value instanceof Rect) {
            Rect region = (Rect) value;
            region.setEmpty();
            return addTouchable(region, button) | addTouchable(region, menu);
        }
        Cheessey.w("touch region has unexpected type: "
                + (value == null ? "null" : value.getClass().getName()));
        return false;
    }

    private static void setTouchableInsets(Object info, int mode) throws Throwable {
        try {
            HiddenApiBypass.invoke(info.getClass(), info, "setTouchableInsets", mode);
        } catch (Throwable throwable) {
            Cheessey.w("touch insets via bypass failed: " + throwable);
            Method touchable = info.getClass().getDeclaredMethod(
                    "setTouchableInsets", int.class);
            touchable.setAccessible(true);
            touchable.invoke(info, mode);
        }
    }

    private static boolean addTouchable(Region region, View view) {
        if (view == null || view.getVisibility() != View.VISIBLE
                || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return false;
        }
        region.op(view.getLeft(), view.getTop(), view.getRight(), view.getBottom(),
                Region.Op.UNION);
        return true;
    }

    private static boolean addTouchable(Rect region, View view) {
        if (view == null || view.getVisibility() != View.VISIBLE
                || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return false;
        }
        region.union(view.getLeft(), view.getTop(), view.getRight(), view.getBottom());
        return true;
    }

    private static void syncStreaming(View root) {
        if (root == null || root != overlay || !windowHosted) {
            return;
        }
        // The overlay stays visible on the physical display. SKIP_SCREENSHOT removes its
        // SurfaceControl from screenshots/recordings, so arrows stay on the board but are absent
        // from the captured video. Re-apply after every window re-host.
        if (ChessySettings.active().streaming()) {
            scheduleSkip(root, true, 0, false);
        }
    }

    private static boolean applyStreaming(boolean on) {
        if (!windowHosted || overlay == null) {
            return false;
        }
        return applySkipScreenshot(overlay, on);
    }

    /**
     * Hide the overlay window from screenshots/recordings while keeping it visible on the physical
     * display. FLAG_SECURE would paint a black rectangle over the window bounds, so the proper tool
     * is SurfaceControl's hidden SKIP_SCREENSHOT flag (setSkipScreenshot / setSkipCapture).
     */
    private static boolean applySkipScreenshot(View root, boolean skip) {
        // Never apply this to the activity decor or to a fallback child host: that would remove
        // the whole game window from the recording. Only the separate overlay window is safe.
        if (root == null || root != overlay || !windowHosted) {
            return false;
        }
        try {
            prepareHiddenApi();
            SurfaceControl surface = surfaceOf(root);
            if (surface == null || !surface.isValid()) {
                return false;
            }
            Class<?> transactionClass = Class.forName("android.view.SurfaceControl$Transaction");
            Object transaction = newTransaction(transactionClass);
            boolean applied = false;
            try {
                if (!setSkip(transactionClass, transaction, surface, skip)) {
                    return false;
                }
                if (!applyTransaction(transactionClass, transaction)) {
                    return false;
                }
                applied = true;
            } finally {
                closeQuietly(transactionClass, transaction);
            }
            return applied;
        } catch (Throwable throwable) {
            Cheessey.e("streaming skip=" + skip + " failed", throwable);
            return false;
        }
    }

    private static Object newTransaction(Class<?> transactionClass) throws Throwable {
        try {
            return transactionClass.getDeclaredConstructor().newInstance();
        } catch (Throwable throwable) {
            // Public SDK class, but keep a hidden-API-safe path in case a vendor blocks it.
            return HiddenApiBypass.newInstance(transactionClass);
        }
    }

    /**
     * Calls the hidden method through HiddenApiBypass first. That path uses Unsafe instead of
     * reflection access checks, which is what makes SKIP_SCREENSHOT work on Android 13 even when
     * the process started before the exemption was installed.
     */
    private static boolean setSkip(Class<?> transactionClass, Object transaction,
                                   SurfaceControl surface, boolean skip) {
        try {
            HiddenApiBypass.invoke(transactionClass, transaction, "setSkipScreenshot", surface, skip);
            return true;
        } catch (Throwable throwable) {
            Cheessey.w("setSkipScreenshot via bypass failed: " + throwable);
        }
        try {
            Method method = skipMethod(transactionClass, skip);
            if (method == null) {
                return false;
            }
            method.setAccessible(true);
            if (method.getParameterCount() == 2) {
                method.invoke(transaction, surface, skip);
            } else {
                method.invoke(transaction, surface);
            }
            return true;
        } catch (Throwable throwable) {
            Cheessey.e("setSkipScreenshot via reflection failed", throwable);
            return false;
        }
    }

    private static boolean applyTransaction(Class<?> transactionClass, Object transaction) {
        try {
            HiddenApiBypass.invoke(transactionClass, transaction, "apply");
            return true;
        } catch (Throwable throwable) {
            Cheessey.w("transaction apply via bypass failed: " + throwable);
        }
        try {
            Method apply = transactionClass.getMethod("apply");
            apply.setAccessible(true);
            apply.invoke(transaction);
            return true;
        } catch (Throwable throwable) {
            Cheessey.e("transaction apply via reflection failed", throwable);
            return false;
        }
    }

    private static Method skipMethod(Class<?> transactionClass, boolean skip) {
        for (String name : new String[]{"setSkipScreenshot", "setSkipCapture"}) {
            try {
                return transactionClass.getDeclaredMethod(name, SurfaceControl.class, boolean.class);
            } catch (NoSuchMethodException ignored) {
            }
        }
        if (skip) {
            for (String name : new String[]{"setSkipScreenshot", "setSkipCapture"}) {
                try {
                    return transactionClass.getDeclaredMethod(name, SurfaceControl.class);
                } catch (NoSuchMethodException ignored) {
                }
            }
        }
        return null;
    }

    private static SurfaceControl surfaceOf(View root) {
        Object viewRoot = viewRootOf(root);
        if (viewRoot != null) {
            try {
                Object value = HiddenApiBypass.invoke(
                        viewRoot.getClass(), viewRoot, "getSurfaceControl");
                if (surfaceValid(value)) {
                    return (SurfaceControl) value;
                }
            } catch (Throwable ignored) {
            }
            try {
                Method method = viewRoot.getClass().getMethod("getSurfaceControl");
                method.setAccessible(true);
                Object value = method.invoke(viewRoot);
                if (surfaceValid(value)) {
                    return (SurfaceControl) value;
                }
            } catch (Throwable ignored) {
            }
            for (String name : new String[]{"mSurface", "mSurfaceControl"}) {
                try {
                    Field field = viewRoot.getClass().getDeclaredField(name);
                    field.setAccessible(true);
                    Object value = field.get(viewRoot);
                    if (surfaceValid(value)) {
                        return (SurfaceControl) value;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            Field attachField = View.class.getDeclaredField("mAttachInfo");
            attachField.setAccessible(true);
            Object attachInfo = attachField.get(root);
            if (attachInfo != null) {
                for (String name : new String[]{"mRootViewSurfaceControl", "mViewRootSurfaceControl"}) {
                    try {
                        Field surfaceField = attachInfo.getClass().getDeclaredField(name);
                        surfaceField.setAccessible(true);
                        Object value = surfaceField.get(attachInfo);
                        if (surfaceValid(value)) {
                            return (SurfaceControl) value;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Object value = HiddenApiBypass.invoke(View.class, root, "getRootSurfaceControl");
            if (surfaceValid(value)) {
                return (SurfaceControl) value;
            }
        } catch (Throwable ignored) {
        }
        try {
            Method method = View.class.getDeclaredMethod("getRootSurfaceControl");
            method.setAccessible(true);
            Object value = method.invoke(root);
            if (surfaceValid(value)) {
                return (SurfaceControl) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean surfaceValid(Object value) {
        return value instanceof SurfaceControl && ((SurfaceControl) value).isValid();
    }

    private static Object viewRootOf(View root) {
        try {
            Object value = HiddenApiBypass.invoke(View.class, root, "getViewRootImpl");
            if (value != null) {
                return value;
            }
        } catch (Throwable ignored) {
        }
        try {
            Method method = View.class.getDeclaredMethod("getViewRootImpl");
            method.setAccessible(true);
            Object value = method.invoke(root);
            if (value != null) {
                return value;
            }
        } catch (Throwable ignored) {
        }
        try {
            Field attachField = View.class.getDeclaredField("mAttachInfo");
            attachField.setAccessible(true);
            Object attachInfo = attachField.get(root);
            if (attachInfo == null) {
                return null;
            }
            Field viewRootField = attachInfo.getClass().getDeclaredField("mViewRootImpl");
            viewRootField.setAccessible(true);
            return viewRootField.get(attachInfo);
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void prepareHiddenApi() {
        if (hiddenApiReady) {
            return;
        }
        try {
            boolean ok = HiddenApiBypass.addHiddenApiExemptions("Landroid/view");
            hiddenApiReady = ok;
            Cheessey.i("hidden api exemptions=" + ok);
        } catch (Throwable throwable) {
            Cheessey.e("hidden api exemptions failed", throwable);
        }
    }

    private static void closeQuietly(Class<?> transactionClass, Object transaction) {
        if (transaction == null) {
            return;
        }
        try {
            HiddenApiBypass.invoke(transactionClass, transaction, "close");
            return;
        } catch (Throwable ignored) {
        }
        try {
            Method close = transactionClass.getMethod("close");
            close.setAccessible(true);
            close.invoke(transaction);
        } catch (Throwable ignored) {
        }
    }

    private static void scheduleSkip(View root, boolean skip, int attempt, boolean notify) {
        if (root == null) {
            return;
        }
        root.postDelayed(() -> {
            if (root != overlay || ChessySettings.active().streaming() != skip) {
                return;
            }
            if (applySkipScreenshot(root, skip)) {
                Cheessey.i("streaming skip=" + skip + " applied attempt=" + attempt);
                if (skip && notify) {
                    note(root.getContext(), text(root.getContext(),
                            R.string.chessy_gui_streaming_on));
                }
                return;
            }
            if (attempt < 20) {
                scheduleSkip(root, skip, attempt + 1, notify);
                return;
            }
            Cheessey.e("streaming skip=" + skip + " unavailable");
            if (skip) {
                Context context = root.getContext();
                ChessySettings.active().withStreaming(false)
                        .save(CheesseyPaths.of(context).getRoot());
                CheckBox box = menu == null ? null
                        : menu.findViewById(R.id.chessy_gui_streaming);
                if (box != null) {
                    streamGuard = true;
                    try {
                        box.setChecked(false);
                    } finally {
                        streamGuard = false;
                    }
                }
                note(context, text(context, R.string.chessy_gui_streaming_unavailable));
            }
        }, attempt == 0 ? 60L : 120L);
    }

    private static void toggleStreaming(Context host, boolean on) {
        if (streamGuard) {
            return;
        }
        streamGuard = true;
        try {
            CheckBox box = menu == null ? null : menu.findViewById(R.id.chessy_gui_streaming);
            ChessySettings next = ChessySettings.active().withStreaming(on);
            next.save(CheesseyPaths.of(host).getRoot());
            if (overlay != null) {
                overlay.setVisibility(View.VISIBLE);
            }
            if (on) {
                // Keep arrows on the physical board, but mark the overlay SurfaceControl as
                // SKIP_SCREENSHOT so the recorder does not capture the panel or the arrows.
                scheduleSkip(overlay, true, 0, true);
            } else {
                scheduleSkip(overlay, false, 0, false);
                note(host, text(host, R.string.chessy_gui_streaming_off));
            }
        } finally {
            streamGuard = false;
        }
    }

    private static void recreateWindow() {
        Activity activity = attached == null ? null : attached.get();
        if (activity == null) {
            return;
        }
        try {
            detach(activity);
            attach(activity);
        } catch (Throwable throwable) {
            Cheessey.e("overlay window recreate failed", throwable);
        }
    }

    private static void showConfig(Context host, boolean config) {
        if (menu == null) {
            return;
        }
        View content = menu.findViewById(R.id.chessy_gui_content);
        View pane = menu.findViewById(R.id.chessy_gui_config);
        if (content == null || pane == null) {
            return;
        }
        configOpen = config;
        content.setVisibility(config ? View.GONE : View.VISIBLE);
        pane.setVisibility(config ? View.VISIBLE : View.GONE);
        if (config && pane instanceof android.widget.ScrollView) {
            ((android.widget.ScrollView) pane).scrollTo(0, 0);
        }
        Button close = menu.findViewById(R.id.chessy_gui_close);
        if (close != null) {
            close.setText(config ? R.string.chessy_gui_back : R.string.chessy_gui_close);
        }
    }

    private static void bindSpinner(Context host, View panel, int id, int entries, int selected,
                                    IntConsumer pick) {
        Spinner spinner = panel.findViewById(id);
        if (spinner == null) {
            return;
        }
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(panel.getContext(),
                entries, R.layout.chessy_gui_spinner_item);
        adapter.setDropDownViewResource(R.layout.chessy_gui_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selected, false);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long itemId) {
                if (position == selected) {
                    return;
                }
                pick.accept(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private static void switchAppearance(Context host, boolean light) {
        if (switchingTheme) {
            return;
        }
        String value = light ? LIGHT : DARK;
        if (value.equals(appearance(host))) {
            return;
        }
        View panel = menu;
        if (panel == null) {
            pref(host).edit().putString(KEY_APPEARANCE, value).apply();
            rebuild(host, true);
            return;
        }
        switchingTheme = true;
        FrameLayout.LayoutParams old = (FrameLayout.LayoutParams) panel.getLayoutParams();
        int left = old == null ? 0 : old.leftMargin;
        int top = old == null ? 0 : old.topMargin;
        Bitmap ghost = snapshot(panel);
        pref(host).edit().putString(KEY_APPEARANCE, value).apply();
        rebuild(host, true);
        if (ghost == null || overlay == null) {
            if (ghost != null) {
                ghost.recycle();
            }
            switchingTheme = false;
            return;
        }
        ImageView view = new ImageView(host);
        view.setImageBitmap(ghost);
        view.setScaleType(ImageView.ScaleType.FIT_XY);
        FrameLayout.LayoutParams params =
                new FrameLayout.LayoutParams(ghost.getWidth(), ghost.getHeight());
        params.leftMargin = left;
        params.topMargin = top;
        overlay.addView(view, params);
        view.animate().alpha(0f).setDuration(190).withEndAction(() -> {
            if (overlay != null) {
                overlay.removeView(view);
            }
            ghost.recycle();
            switchingTheme = false;
        }).start();
    }

    private static Bitmap snapshot(View panel) {
        try {
            int width = panel.getWidth();
            int height = panel.getHeight();
            if (width <= 0 || height <= 0) {
                return null;
            }
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            panel.draw(new Canvas(bitmap));
            return bitmap;
        } catch (Throwable throwable) {
            return null;
        }
    }

    private static int themeColor(Context context, int attribute, int fallback) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(attribute, value, true)
                && value.type >= TypedValue.TYPE_FIRST_COLOR_INT
                && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return value.data;
        }
        return fallback;
    }

    private static void rebuild(Context host, boolean config) {
        Activity activity = attached == null ? null : attached.get();
        if (activity == null) {
            return;
        }
        detach(activity);
        if (!attach(activity)) {
            return;
        }
        open();
        showConfig(host(activity), config);
    }

    private static void applyOpacity(int percent) {
        if (menu == null) {
            return;
        }
        Drawable background = menu.getBackground();
        if (background == null) {
            return;
        }
        int alpha = Math.round(255f * percent / 100f);
        background.mutate().setAlpha(clamp(alpha, 0, 255));
    }

    private static int opacity(Context context) {
        Context host = host(context);
        if (host == null) {
            return DEFAULT_OPACITY;
        }
        int value = pref(host).getInt(KEY_OPACITY, DEFAULT_OPACITY);
        return clamp(value, MIN_OPACITY, MAX_OPACITY);
    }

    private static String appearance(Context context) {
        Context host = host(context);
        if (host == null) {
            return DARK;
        }
        return LIGHT.equals(pref(host).getString(KEY_APPEARANCE, DARK)) ? LIGHT : DARK;
    }

    private static void open() {
        if (overlay == null || menu == null || button == null) {
            return;
        }
        int width = menu.getLayoutParams().width;
        int height = menu.getLayoutParams().height;
        FrameLayout.LayoutParams bp = (FrameLayout.LayoutParams) button.getLayoutParams();
        int[] area = area(button.getContext());
        int margin = dp(button.getContext(), MARGIN_DP);
        int left = clamp(bp.leftMargin, margin, Math.max(margin, area[0] - width - margin));
        int top = clamp(bp.topMargin, margin, Math.max(margin, area[1] - height - margin));
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) menu.getLayoutParams();
        params.leftMargin = left;
        params.topMargin = top;
        menu.setLayoutParams(params);
        button.setVisibility(View.GONE);
        menu.setVisibility(View.VISIBLE);
        menu.bringToFront();
        open = true;
        MAIN.removeCallbacks(titleTick);
        MAIN.post(titleTick);
        sync(host(button.getContext()), menu);
        MAIN.removeCallbacks(status);
        MAIN.post(status);
        saveMenu();
    }

    private static void close(Context host) {
        if (menu == null || button == null) {
            return;
        }
        saveMenu();
        MAIN.removeCallbacks(status);
        MAIN.removeCallbacks(titleTick);
        open = false;
        menu.setVisibility(View.GONE);
        positionButton(host);
        button.setVisibility(View.VISIBLE);
        button.bringToFront();
    }

    private static void sync(Context host, View panel) {
        ChessySettings settings = ChessySettings.active();
        Switch enable = panel.findViewById(R.id.chessy_gui_enable);
        CheckBox suggestions = panel.findViewById(R.id.chessy_gui_arrows);
        CheckBox auto = panel.findViewById(R.id.chessy_gui_auto);
        CheckBox humanize = panel.findViewById(R.id.chessy_gui_humanize);
        CheckBox streaming = panel.findViewById(R.id.chessy_gui_streaming);
        Button analyze = panel.findViewById(R.id.chessy_gui_analyze);
        SeekBar depth = panel.findViewById(R.id.chessy_gui_depth);
        TextView depthValue = panel.findViewById(R.id.chessy_gui_depth_value);
        enable.setChecked(settings.enabled());
        suggestions.setChecked(settings.arrows() > ChessySettings.MIN_ARROWS);
        SeekBar arrowBar = panel.findViewById(R.id.chessy_gui_arrow_count);
        if (arrowBar != null) {
            arrowGuard = true;
            try {
                arrowBar.setProgress(settings.arrows());
            } finally {
                arrowGuard = false;
            }
        }
        updateArrowCount(panel.findViewById(R.id.chessy_gui_arrow_count_value), settings.arrows());
        if (settings.arrows() > 0) {
            lastArrowCount = settings.arrows();
        }
        auto.setChecked(settings.autoRun());
        humanize.setChecked(settings.humanize());
        if (streaming != null) {
            streaming.setChecked(settings.streaming());
        }
        updateAnalyze(analyze, auto, settings.autoRun(), manualBusy(ChessyLive.status()));
        updatePreset(panel, settings.humanize(), ChessyHuman.preset(settings.preset()));
        depth.setProgress(settings.depth() - ChessySettings.MIN_DEPTH);
        depthValue.setText(Integer.toString(settings.depth()));
        SeekBar elo = panel.findViewById(R.id.chessy_gui_elo);
        TextView eloValue = panel.findViewById(R.id.chessy_gui_elo_value);
        if (elo != null) {
            elo.setProgress((settings.elo() - 800) / 100);
        }
        if (eloValue != null) {
            eloValue.setText(text(host, R.string.chessy_gui_elo_value, settings.elo()));
        }
        Spinner playerSpinner = panel.findViewById(R.id.chessy_gui_player_spinner);
        if (playerSpinner != null) {
            int position = playerPosition(settings.playerColor());
            if (playerSpinner.getSelectedItemPosition() != position) {
                playerSpinner.setSelection(position, false);
            }
        }
        Spinner paletteSpinner = panel.findViewById(R.id.chessy_gui_palette_spinner);
        if (paletteSpinner != null
                && paletteSpinner.getSelectedItemPosition() != settings.arrowPalette()) {
            paletteSpinner.setSelection(settings.arrowPalette(), false);
        }
        Spinner reviewSpinner = panel.findViewById(R.id.chessy_gui_review_spinner);
        if (reviewSpinner != null
                && reviewSpinner.getSelectedItemPosition() != settings.reviewFilter()) {
            reviewSpinner.setSelection(settings.reviewFilter(), false);
        }
        updateEngineVisibility(panel);
        refresh();
    }

    private static void paintTitle() {
        if (title == null || titleLabel == null) {
            return;
        }
        SpannableString text = new SpannableString(titleLabel);
        int accent = titleLabel.indexOf(' ') + 1;
        if (accent > 0 && accent < titleLabel.length()) {
            int color = Color.HSVToColor(new float[]{hue, 0.72f, 1f});
            text.setSpan(new ForegroundColorSpan(color), accent, titleLabel.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        title.setText(text);
    }

    private static void refresh() {
        if (menu == null || button == null) {
            return;
        }
        Context host = host(button.getContext());
        if (host == null) {
            return;
        }
        ChessySettings settings = ChessySettings.active();
        ChessyLive.Status status = ChessyLive.status();
        TextView engine = menu.findViewById(R.id.chessy_gui_engine);
        TextView eval = menu.findViewById(R.id.chessy_gui_eval);
        TextView line = menu.findViewById(R.id.chessy_gui_line);
        TextView depth = menu.findViewById(R.id.chessy_gui_depth_stat);
        boolean sfLoaded = ChessyUci.available(host);
        boolean inGame = ChessyLive.inGame();
        boolean analyzing = manualBusy(status);
        int engineType = settings.engineType();
        boolean maia = engineType == ChessySettings.ENGINE_MAIA3;
        if (settings.enabled() && !maia && sfLoaded && ChessyUci.name() == null) {
            warmUp(host);
        }
        updateAnalyze(menu.findViewById(R.id.chessy_gui_analyze),
                menu.findViewById(R.id.chessy_gui_auto), settings.autoRun(), analyzing);
        String engineLabel;
        if (maia) {
            engineLabel = maiaReady(host) ? "Maia 3"
                    : text(host, R.string.chessy_gui_engine_na, "Maia 3");
        } else if (engineType == ChessySettings.ENGINE_STOCKFISH) {
            engineLabel = sfLoaded
                    ? (ChessyUci.name() != null ? ChessyUci.name() : "Stockfish")
                    : text(host, R.string.chessy_gui_engine_na, "Stockfish");
        } else {
            engineLabel = ChessyUci.name() != null ? ChessyUci.name() : "Auto";
        }
        engine.setText(text(host, R.string.chessy_gui_engine,
                settings.enabled() ? engineLabel : "-"));
        updateEngineVisibility(menu);
        if (!inGame) {
            eval.setText(R.string.chessy_gui_eval_idle);
        } else if (status.analyzing()) {
            eval.setText(R.string.chessy_gui_eval_analyzing);
        } else if (status.error() != null) {
            eval.setText(text(host, R.string.chessy_gui_eval_error, status.error()));
        } else if (status.best() != null) {
            if (maia) {
                eval.setText(text(host, R.string.chessy_gui_eval_maia, settings.elo()));
            } else {
                eval.setText(text(host, R.string.chessy_gui_eval_depth, evaluation(host, status),
                        status.depth()));
            }
        } else {
            eval.setText(R.string.chessy_gui_eval_idle);
        }
        line.setText(text(host, R.string.chessy_gui_best,
                !inGame || !status.playerTurn() || status.best() == null ? "-" : status.best()));
        TextView review = menu.findViewById(R.id.chessy_gui_review);
        if (review != null) {
            ChessyReview mark = status.review();
            if (mark == null) {
                review.setText(R.string.chessy_gui_review_empty);
                review.setTextColor(themeColor(host, R.attr.chessy_muted, 0xFF8C8C8C));
            } else {
                review.setText(text(host, R.string.chessy_gui_review_label,
                        ChessyReview.label(mark.classification) + " " + mark.move));
                review.setTextColor(ChessyReview.color(mark.classification));
            }
        }
        String stat = text(host, R.string.chessy_gui_depth_stat,
                inGame && status.depth() > 0 ? status.depth() : settings.depth(), settings.threads(),
                settings.hash());
        depth.setText(settings.humanize()
                ? text(host, R.string.chessy_gui_depth_human, stat, settings.preset())
                : stat);
    }

    private static String evaluation(Context host, ChessyLive.Status status) {
        int side = status.playerTurn() ? 1 : -1;
        if (status.mate() != 0) {
            return text(host, R.string.chessy_gui_eval_mate, status.mate() * side);
        }
        int cp = status.cp() * side;
        int value = Math.abs(cp);
        String sign = cp < 0 ? "-" : "+";
        return sign + (value / 100) + "." + String.format(java.util.Locale.US, "%02d", value % 100);
    }

    private static void save(Context host, boolean enabled, boolean autoRun, int depth,
                             boolean humanize, String preset, int arrows) {
        ChessySettings settings = ChessySettings.active();
        ChessySettings next = ChessySettings.of(enabled, settings.overlay(), autoRun, depth,
                settings.threads(), settings.hash(), settings.arrowColor(), settings.arrowScale(),
                humanize, preset, settings.humanTime(), arrows);
        next.save(CheesseyPaths.of(host).getRoot());
    }

    private static int enginePosition(int type) {
        if (type == ChessySettings.ENGINE_STOCKFISH) {
            return 1;
        }
        if (type == ChessySettings.ENGINE_MAIA3) {
            return 2;
        }
        return 0;
    }

    private static int engineType(int position) {
        if (position == 1) {
            return ChessySettings.ENGINE_STOCKFISH;
        }
        if (position == 2) {
            return ChessySettings.ENGINE_MAIA3;
        }
        return ChessySettings.ENGINE_AUTO;
    }

    private static int playerPosition(int color) {
        if (color == ChessySettings.PLAYER_WHITE) {
            return 1;
        }
        if (color == ChessySettings.PLAYER_BLACK) {
            return 2;
        }
        return 0;
    }

    private static int playerColor(int position) {
        if (position == 1) {
            return ChessySettings.PLAYER_WHITE;
        }
        if (position == 2) {
            return ChessySettings.PLAYER_BLACK;
        }
        return ChessySettings.PLAYER_AUTO;
    }

    private static boolean maiaReady(Context host) {
        return host != null && MaiaModelInitializer.ready(host);
    }

    private static void selectEngine(Context host, int type) {
        ChessySettings.active().withEngineType(type).save(CheesseyPaths.of(host).getRoot());
        if (menu != null) {
            updateEngineVisibility(menu);
        }
        Activity activity = attached == null ? null : attached.get();
        if (activity != null) {
            // Do not keep the previous engine's arrows on screen after switching.
            ChessyOverlay.clear(activity);
        }
        refresh();
        if (type == ChessySettings.ENGINE_MAIA3 && !maiaReady(host)) {
            new Thread(() -> MaiaModelInitializer.initialize(host), "maia-prepare").start();
            note(host, "Maia 3 model is still preparing, please wait…");
        }
    }

    private static void updateEngineVisibility(View panel) {
        if (panel == null) {
            return;
        }
        boolean maia = ChessySettings.active().engineType() == ChessySettings.ENGINE_MAIA3;
        View row = panel.findViewById(R.id.chessy_gui_elo_row);
        View bar = panel.findViewById(R.id.chessy_gui_elo);
        if (row != null) {
            row.setVisibility(maia ? View.VISIBLE : View.GONE);
        }
        if (bar != null) {
            bar.setVisibility(maia ? View.VISIBLE : View.GONE);
        }
    }

    private static void note(Context host, String message) {
        Toast.makeText(host, message, Toast.LENGTH_SHORT).show();
    }
    private static void warmUp(Context host) {
        if (warming) {
            return;
        }
        warming = true;
        Thread thread = new Thread(() -> {
            try {
                ChessyUci.start(host);
            } finally {
                warming = false;
            }
        }, "chessy-uci-warmup");
        thread.setDaemon(true);
        thread.start();
    }

    private static void shiftPreset(Context host, View panel, int delta) {
        ChessySettings settings = ChessySettings.active();
        String next = ChessyHuman.shift(settings.preset(), delta);
        save(host, settings.enabled(), settings.autoRun(), settings.depth(), settings.humanize(),
                next, settings.arrows());
        updatePreset(panel, settings.humanize(), ChessyHuman.preset(next));
    }

    private static void updateArrowCount(TextView value, int count) {
        if (value == null) {
            return;
        }
        Context context = value.getContext();
        value.setText(count == 0
                ? text(context, R.string.chessy_gui_arrow_count_off)
                : text(context, R.string.chessy_gui_arrow_count_value, count));
    }

    private static void updatePreset(View panel, boolean enabled, ChessyHuman.Preset preset) {
        if (panel == null) {
            return;
        }
        Button prev = panel.findViewById(R.id.chessy_gui_preset_prev);
        Button next = panel.findViewById(R.id.chessy_gui_preset_next);
        TextView value = panel.findViewById(R.id.chessy_gui_preset_value);
        float alpha = enabled ? 1f : 0.4f;
        prev.setEnabled(enabled);
        next.setEnabled(enabled);
        prev.setAlpha(alpha);
        next.setAlpha(alpha);
        value.setAlpha(alpha);
        value.setText(text(panel.getContext(), R.string.chessy_gui_preset_value,
                preset.name, preset.skill));
    }

    private static void positionButton(Context host) {
        if (button == null || overlay == null) {
            return;
        }
        SharedPreferences prefs = host.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int[] screen = screen(host);
        int size = dp(host, BUTTON_DP);
        int x = prefs.getInt(KEY_BUTTON_X, screen[0] - size - dp(host, 16));
        int y = prefs.getInt(KEY_BUTTON_Y, screen[1] / 3);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) button.getLayoutParams();
        if (params == null) {
            params = new FrameLayout.LayoutParams(size, size);
        }
        params.width = size;
        params.height = size;
        params.leftMargin = clamp(x, 0, Math.max(0, screen[0] - size));
        params.topMargin = clamp(y, 0, Math.max(0, screen[1] - size));
        button.setLayoutParams(params);
    }

    private static void saveButton() {
        if (button == null) {
            return;
        }
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) button.getLayoutParams();
        pref(button.getContext()).edit()
                .putInt(KEY_BUTTON_X, params.leftMargin)
                .putInt(KEY_BUTTON_Y, params.topMargin)
                .apply();
    }

    private static void saveMenu() {
        if (menu == null || button == null) {
            return;
        }
        FrameLayout.LayoutParams mp = (FrameLayout.LayoutParams) menu.getLayoutParams();
        FrameLayout.LayoutParams bp = (FrameLayout.LayoutParams) button.getLayoutParams();
        bp.leftMargin = mp.leftMargin;
        bp.topMargin = mp.topMargin;
        button.setLayoutParams(bp);
        saveButton();
    }

    private static SharedPreferences pref(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void failure(Activity activity, int title, String message) {
        String label = text(activity, title);
        Context context = activity;
        try {
            new AlertDialog.Builder(context)
                    .setTitle(label)
                    .setMessage(message)
                    .setPositiveButton(text(activity, R.string.chessy_gui_ok),
                            (dialog, which) -> dialog.dismiss())
                    .setNegativeButton(text(activity, R.string.chessy_gui_copy),
                            (dialog, which) -> copy(context, message))
                    .show();
        } catch (Throwable throwable) {
            Toast.makeText(context, label + ": " + message, Toast.LENGTH_LONG).show();
        }
    }

    private static void copy(Context context, String message) {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(
                    text(context, R.string.chessy_gui_clip_label), message));
            Toast.makeText(context, text(context, R.string.chessy_gui_copied),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private static String text(Context context, int resource, Object... args) {
        Context host = host(context);
        Context[] candidates = {host, context,
                context == null ? null : context.getApplicationContext()};
        for (Context candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            try {
                return args == null || args.length == 0
                        ? candidate.getString(resource) : candidate.getString(resource, args);
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    private static String stack(Throwable throwable) {
        StringWriter writer = new StringWriter();
        throwable.printStackTrace(new PrintWriter(writer));
        return writer.toString();
    }

    private static boolean manualBusy(ChessyLive.Status status) {
        if (manualAt == 0L) {
            return false;
        }
        if (status.analyzing()) {
            manualSaw = true;
            return true;
        }
        if (manualSaw || System.currentTimeMillis() - manualAt > MANUAL_GRACE_MS) {
            manualAt = 0L;
            manualSaw = false;
            return false;
        }
        return true;
    }

    private static void updateAnalyze(Button analyze, CheckBox auto, boolean autoRun,
                                      boolean analyzing) {
        if (analyze == null) {
            return;
        }
        boolean available = !autoRun && !analyzing;
        analyze.setEnabled(available);
        analyze.setAlpha(available ? 1f : 0.4f);
        Context context = analyze.getContext();
        analyze.setBackgroundResource(available
                ? R.drawable.chessy_gui_green_bg : R.drawable.chessy_gui_secondary_bg);
        analyze.setTextColor(available
                ? themeColor(context, R.attr.chessy_on_accent, 0xFF101010)
                : themeColor(context, R.attr.chessy_muted, 0xFF8C8C8C));
        analyze.setText(analyzing ? R.string.chessy_gui_analyzing : R.string.chessy_gui_analyze);
        if (auto != null) {
            auto.setEnabled(!analyzing);
            auto.setAlpha(analyzing ? 0.4f : 1f);
        }
    }

    private static void ensureVisible() {
        if (overlay == null) {
            return;
        }
        int width = overlay.getWidth();
        int height = overlay.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        if (button != null && button.getVisibility() == View.VISIBLE) {
            FrameLayout.LayoutParams bp = (FrameLayout.LayoutParams) button.getLayoutParams();
            int maxX = Math.max(0, width - bp.width);
            int maxY = Math.max(0, height - bp.height);
            int x = clamp(bp.leftMargin, 0, maxX);
            int y = clamp(bp.topMargin, 0, maxY);
            if (x != bp.leftMargin || y != bp.topMargin) {
                bp.leftMargin = x;
                bp.topMargin = y;
                button.setLayoutParams(bp);
                saveButton();
            }
        }
        if (open && menu != null) {
            FrameLayout.LayoutParams mp = (FrameLayout.LayoutParams) menu.getLayoutParams();
            int maxX = Math.max(0, width - mp.width);
            int maxY = Math.max(0, height - mp.height);
            int x = clamp(mp.leftMargin, 0, maxX);
            int y = clamp(mp.topMargin, 0, maxY);
            if (x != mp.leftMargin || y != mp.topMargin) {
                mp.leftMargin = x;
                mp.topMargin = y;
                menu.setLayoutParams(mp);
                saveMenu();
            }
        }
    }

    private static String guestVersion(Context host) {
        try {
            PackageInfo info = host.getPackageManager().getPackageInfo(ChessyConfig.PACKAGE_NAME, 0);
            return info.versionName + " (" + info.versionCode + ")";
        } catch (Throwable throwable) {
            return ChessyConfig.SUPPORTED_VERSION_NAME + " (" + ChessyConfig.SUPPORTED_VERSION_CODE + ")";
        }
    }

    private static String version(Context host) {
        return "LucyGreet " + ChessyConfig.LOADER_VERSION_NAME
                + " (" + ChessyConfig.LOADER_VERSION_CODE + ")";
    }

    private static Context host(Context context) {
        Context known = ChessyContext.host();
        if (known != null && isHost(known)) {
            return known;
        }
        Context current = context;
        while (current != null) {
            if (isHost(current)) {
                return current;
            }
            if (!(current instanceof ContextWrapper)) {
                break;
            }
            Context base = ((ContextWrapper) current).getBaseContext();
            if (base == null || base == current) {
                break;
            }
            current = base;
        }
        return isHost(context) ? context : null;
    }

    private static boolean isHost(Context context) {
        try {
            String name = context.getResources().getResourceName(R.layout.chessy_gui_menu);
            return name != null && name.endsWith(":layout/chessy_gui_menu");
        } catch (Throwable throwable) {
            return false;
        }
    }

    private static int[] area(Context context) {
        if (overlay != null && overlay.getWidth() > 0 && overlay.getHeight() > 0) {
            return new int[]{overlay.getWidth(), overlay.getHeight()};
        }
        return screen(context);
    }

    private static int[] screen(Context context) {
        WindowManager manager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        if (manager != null) {
            android.util.DisplayMetrics metrics = new android.util.DisplayMetrics();
            manager.getDefaultDisplay().getRealMetrics(metrics);
            return new int[]{metrics.widthPixels, metrics.heightPixels};
        }
        Resources resources = context.getResources();
        return new int[]{resources.getDisplayMetrics().widthPixels,
                resources.getDisplayMetrics().heightPixels};
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static int clamp(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return value < min ? min : (value > max ? max : value);
    }

    private static int menuWidth(Context context) {
        return menuDimension(context, KEY_MENU_WIDTH);
    }

    private static int menuHeight(Context context) {
        return menuDimension(context, KEY_MENU_HEIGHT);
    }

    private static int menuDimension(Context context, String key) {
        int[] screen = screen(context);
        int stored = pref(context).getInt(key, pref(context).getInt(KEY_MENU_SIZE, 0));
        int value = stored > 0 ? dp(context, stored)
                : Math.round(Math.min(screen[0], screen[1]) * 0.88f);
        return clamp(value, dp(context, MIN_MENU_DP), dp(context, MAX_MENU_DP));
    }

    private static final class Resize implements View.OnTouchListener {

        private final View panel;
        private float downX;
        private float downY;
        private int startWidth;
        private int startHeight;

        private Resize(View panel) {
            this.panel = panel;
        }

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getRawX();
                    downY = event.getRawY();
                    startWidth = panel.getLayoutParams().width;
                    startHeight = panel.getLayoutParams().height;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    int min = dp(panel.getContext(), MIN_MENU_DP);
                    int max = dp(panel.getContext(), MAX_MENU_DP);
                    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) panel.getLayoutParams();
                    params.width = clamp(startWidth + (int) (event.getRawX() - downX), min, max);
                    params.height = clamp(startHeight + (int) (event.getRawY() - downY), min, max);
                    panel.setLayoutParams(params);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    float density = panel.getResources().getDisplayMetrics().density;
                    pref(panel.getContext()).edit()
                            .putInt(KEY_MENU_WIDTH,
                                    Math.round(panel.getLayoutParams().width / density))
                            .putInt(KEY_MENU_HEIGHT,
                                    Math.round(panel.getLayoutParams().height / density))
                            .apply();
                    ensureVisible();
                    return true;
                default:
                    return false;
            }
        }
    }

    private static final class Drag implements View.OnTouchListener {

        private final View target;
        private final Runnable tap;
        private final Runnable save;
        private final View press;
        private final int slop;
        private float downX;
        private float downY;
        private int startLeft;
        private int startTop;
        private boolean moved;

        private Drag(View target, Runnable tap, Runnable save, View press) {
            this.target = target;
            this.tap = tap;
            this.save = save;
            this.press = press;
            this.slop = ViewConfiguration.get(target.getContext()).getScaledTouchSlop();
        }

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getRawX();
                    downY = event.getRawY();
                    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) target.getLayoutParams();
                    startLeft = params.leftMargin;
                    startTop = params.topMargin;
                    moved = false;
                    if (press != null) {
                        press.setPressed(true);
                        press.setAlpha(0.75f);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - downX;
                    float dy = event.getRawY() - downY;
                    if (!moved && Math.hypot(dx, dy) < slop) {
                        return true;
                    }
                    moved = true;
                    FrameLayout.LayoutParams moving = (FrameLayout.LayoutParams) target.getLayoutParams();
                    int[] screen = screen(target.getContext());
                    moving.leftMargin = clamp(startLeft + (int) dx, 0,
                            Math.max(0, screen[0] - moving.width));
                    moving.topMargin = clamp(startTop + (int) dy, 0,
                            Math.max(0, screen[1] - moving.height));
                    target.setLayoutParams(moving);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (press != null) {
                        press.setPressed(false);
                        press.setAlpha(1f);
                    }
                    if (moved) {
                        if (save != null) {
                            save.run();
                        }
                    } else if (event.getActionMasked() == MotionEvent.ACTION_UP && tap != null) {
                        tap.run();
                    }
                    return true;
                default:
                    return false;
            }
        }
    }
}
