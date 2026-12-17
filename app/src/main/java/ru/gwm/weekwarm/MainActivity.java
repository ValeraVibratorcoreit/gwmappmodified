package ru.gwm.weekwarm;

import android.Manifest;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.AdapterView;
import androidx.fragment.app.FragmentActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import android.app.AlertDialog;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Switch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends FragmentActivity {
    private static final String[] DAY_LABELS = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
    private static final String[] DAY_NAMES = {"Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"};
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private EditText phone, password, pin;
    private Spinner vehicleSpinner;
    private CheckBox[] dayChecks;
    private Switch scheduleEnabled;
    private Button notificationButton, timeButton, exactButton, connectButton;
    private int selectedHour, selectedMinute;
    private TextView connectionState, scheduleTarget, lastRun, remoteSchedule;
    private String connectionError;
    private int currentPage;
    private SeekBar temperatureBar, durationBar;
    private TextView temperatureValue, durationValue;
    private final List<Vehicle> vehicles = new ArrayList<>();
    private SecureStore secureStore;
    private WeeklySchedule schedule;
    private static final int INK = 0xff101416, PANEL = 0xff1d2428, ACCENT = 0xffa5e8d4, PAPER = 0xfff3f5f4;
    private static final int MUTED = 0xffb0bfc0, BORDER = 0xff354145;
    private ScrollView scroll;
    private LinearLayout shell, remote, planner, account, controls, commandList, navigation;
    private TextView vehicleTitle, scheduleSummary;
    private LinearLayout[] tabs;
    private TextView[] tabLabels;
    private TextView pageTitle;
    private AlertDialog commandDialog;
    private final int[] navOrder = {0, 3, 1};
    private int profileOrigin;
    private LinearLayout shortcuts;
    private Vehicle statusVehicle;
    private int statusRequest;
    private JSONObject lastStatus;
    private String readAt = "";
    private boolean readingStatus;
    private Button profileButton, homeAction;
    private LinearLayout ruleOverview, ruleEditor;
    private TextView ruleTime, ruleDays, ruleClimate, homeAgenda, vehicleCaption;
    private boolean editing;
    private final Button[] presets = new Button[3];
    private static final int[] PRESET_MASKS = {31, 96, 127};
    private boolean refreshing, sending;
    private JSONArray catalog;
    private GwmApiClient connectedClient;
    private String connectedPin;

    private AppLock lock;
    private boolean unlocked, biometricPending, openSchedule;
    private Bundle restored;
    private AlertDialog activeDialog;
    private BiometricPrompt prompt;
    private Button biometricSetting;
    private TextView lockMessage;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        secureStore = new SecureStore(this);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        lock = new AppLock(this, secureStore);
        restored = state;
        openSchedule = state == null ? isSchedule(getIntent()) : state.getBoolean("openSchedule");
        prompt = new BiometricPrompt(this, ContextCompat.getMainExecutor(this),
                new BiometricPrompt.AuthenticationCallback() {
            @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                if (!biometricPending) return;
                biometricPending = false;
                if (unlocked) {
                    lock.setBiometrics(true);
                    updateBiometricSetting();
                } else if (lock.biometrics()) unlock();
            }

            @Override public void onAuthenticationError(int code, CharSequence error) {
                if (!biometricPending) return;
                biometricPending = false;
                if (unlocked) showStatus(error.toString());
                else lockMessage.setText("Введи код или повтори вход по биометрии");
            }
        });
        showLock();
    }

    private void showLock() {
        unlocked = false;
        boolean setup = !lock.configured();
        ScrollView viewport = new ScrollView(this);
        viewport.setFillViewport(true);
        viewport.setBackgroundColor(INK);
        LinearLayout form = column();
        form.setGravity(Gravity.CENTER_VERTICAL);
        form.setPadding(dp(28), dp(64), dp(28), dp(48));
        viewport.addView(form);
        form.addView(eyebrow("HAVAL"));
        form.addView(text(setup ? "Создай код входа" : "Вход в приложение", 26, true), margin(0, 8, 0, 8));
        lockMessage = muted(setup ? "Придумай 4 цифры. Используй другой код, чем PIN управления GWM."
                : "Введи 4 цифры кода входа", 16);
        form.addView(lockMessage, margin(0, 0, 0, 16));
        EditText code = codeField("Код входа");
        EditText repeat = codeField("Повтори код");
        form.addView(code);
        if (setup) form.addView(repeat, margin(0, 10, 0, 0));
        Button enter = primary(setup ? "Сохранить код" : "Войти");
        form.addView(enter, margin(0, 16, 0, 0));
        enter.setOnClickListener(v -> {
            String error = lock.submit(code.getText().toString(), repeat.getText().toString());
            code.setText("");
            repeat.setText("");
            if (error == null) unlock();
            else {
                lockMessage.setText(error);
                code.requestFocus();
            }
        });
        if (!setup && lock.biometrics()) {
            Button biometric = button("Войти по биометрии");
            biometric.setOnClickListener(v -> authenticate());
            form.addView(biometric, margin(0, 10, 0, 0));
        }
        setContentView(viewport);
    }

    private EditText codeField(String hint) {
        EditText field = edit(hint, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field.setFilters(new android.text.InputFilter[]{ new android.text.InputFilter.LengthFilter(4) });
        return field;
    }

    private void authenticate() {
        if (biometricPending) return;
        int strong = BiometricManager.Authenticators.BIOMETRIC_STRONG;
        if (BiometricManager.from(this).canAuthenticate(strong) != BiometricManager.BIOMETRIC_SUCCESS) {
            String message = "Биометрия недоступна. Проверь отпечатки пальцев в настройках телефона";
            if (unlocked) showStatus(message);
            else lockMessage.setText(message);
            return;
        }
        biometricPending = true;
        prompt.authenticate(new BiometricPrompt.PromptInfo.Builder()
                .setTitle(unlocked ? "Подключить биометрию" : "Вход в haval")
                .setAllowedAuthenticators(strong)
                .setNegativeButtonText(unlocked ? "Отмена" : "Ввести код").build());
    }

    private void updateBiometricSetting() {
        biometricSetting.setText(lock.biometrics() ? "Отключить биометрию" : "Подключить биометрию");
    }

    @Override protected void onStop() {
        biometricPending = false;
        prompt.cancelAuthentication();
        if (activeDialog != null) activeDialog.dismiss();
        if (commandDialog != null) commandDialog.dismiss();
        showLock();
        super.onStop();
    }

    private void unlock() {
        lock.resetFailures();
        unlocked = true;
        if (shell == null) initializeGarage(restored);
        else setContentView(shell);
        restored = null;
        if (openSchedule) showPage(1);
        openSchedule = false;
        refreshGarage();
    }

    private void initializeGarage(Bundle state) {
        schedule = WeeklySchedule.load(this);
        buildUi();
        phone.setText(secureStore.get("phone"));
        password.setText(secureStore.get("password"));
        pin.setText(secureStore.get("pin"));
        if (hasCredentials()) connectToGwm();
        if (state != null) {
            profileOrigin = state.getInt("profileOrigin");
            if (state.getBoolean("editing")) restoreEditor(state);
            showPage(state.getInt("currentPage", 0));
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (restored != null) {
            for (String key : new String[]{"currentPage", "profileOrigin", "mask", "hour", "minute", "temperature", "duration"})
                state.putInt(key, restored.getInt(key));
            state.putBoolean("editing", restored.getBoolean("editing"));
            state.putBoolean("enabled", restored.getBoolean("enabled"));
        }
        state.putBoolean("openSchedule", openSchedule);
        if (shell == null) return;
        state.putInt("currentPage", currentPage);
        state.putInt("profileOrigin", profileOrigin);
        state.putBoolean("editing", editing);
        if (editing) {
            state.putInt("mask", draftMask());
            state.putInt("hour", selectedHour);
            state.putInt("minute", selectedMinute);
            state.putInt("temperature", temperatureBar.getProgress());
            state.putInt("duration", durationBar.getProgress());
            state.putBoolean("enabled", scheduleEnabled.isChecked());
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (isSchedule(intent)) {
            if (unlocked) showPage(1);
            else openSchedule = true;
        }
    }

    private boolean isSchedule(Intent intent) {
        return intent != null && "ru.gwm.weekwarm.OPEN_SCHEDULE".equals(intent.getAction());
    }

    private boolean hasCredentials() {
        return !phone.getText().toString().trim().isEmpty()
                && password.length() != 0 && pin.length() != 0;
    }

    private void buildUi() {
        shell = column();
        shell.setBackgroundColor(INK);
        shell.setOnApplyWindowInsetsListener((view, insets) -> {
            int left = insets.getSystemWindowInsetLeft();
            int right = insets.getSystemWindowInsetRight();
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = bars.left;
                right = bars.right;
                top = bars.top;
                boolean keyboard = insets.isVisible(WindowInsets.Type.ime());
                bottom = keyboard ? Math.max(bars.bottom, insets.getInsets(WindowInsets.Type.ime()).bottom) : bars.bottom;
                if (navigation != null) navigation.setVisibility(keyboard ? View.GONE : View.VISIBLE);
            }
            view.setPadding(left, top, right, bottom);
            return insets;
        });
        setContentView(shell);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        pageTitle = text("haval", 32, true);
        pageTitle.setLetterSpacing(-0.035f);
        header.addView(pageTitle, new LinearLayout.LayoutParams(0, -2, 1));
        profileButton = button("Профиль");
        profileButton.setMinWidth(0);
        profileButton.setTextSize(14);
        profileButton.setPadding(dp(14), 0, dp(14), 0);
        profileButton.setOnClickListener(v -> {
            if (currentPage == 2) showPage(profileOrigin);
            else { profileOrigin = currentPage; showPage(2); }
        });
        header.addView(profileButton);
        shell.addView(header, margin(18, 8, 18, 14));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(16), 0, dp(16), dp(12));
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout pages = column();
        scroll.addView(pages);
        remote = column();
        planner = column();
        account = column();
        controls = column();
        pages.addView(remote);
        pages.addView(planner);
        pages.addView(account);
        pages.addView(controls);
        buildRemote();
        buildAccount();
        buildPlanner();

        navigation = new LinearLayout(this);
        navigation.setPadding(dp(4), dp(4), dp(4), dp(4));
        navigation.setBackgroundColor(PANEL);
        shell.addView(navigation, new LinearLayout.LayoutParams(-1, -2));
        String[] labels = {"Гараж", "Расписание", "Профиль", "Пульт"};
        tabs = new LinearLayout[labels.length];
        tabLabels = new TextView[labels.length];
        for (int index : navOrder) {
            LinearLayout tab = column();
            tabs[index] = tab;
            tab.setMinimumHeight(dp(56));
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(2), dp(4), dp(2), dp(4));
            tab.setContentDescription(labels[index]);
            tab.setFocusable(true);
            NavigationGlyph icon = new NavigationGlyph(this, index);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tab.addView(icon, new LinearLayout.LayoutParams(dp(23), dp(23)));
            TextView label = text(labels[index], 11, true);
            tabLabels[index] = label;
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            label.setGravity(Gravity.CENTER);
            if (Build.VERSION.SDK_INT >= 29) label.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
            tab.addView(label, margin(0, 2, 0, 0));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
            navigation.addView(tab, params);
            tab.setOnClickListener(v -> showPage(index));
        }
        showPage(0);
        updateConnectionState();
    }

    private void buildAccount() {
        LinearLayout form = card();
        account.addView(form);
        form.addView(eyebrow("GWM CONNECTION"));
        form.addView(section("Аккаунт GWM"), margin(0, 6, 0, 2));
        connectionState = muted("", 14);
        form.addView(connectionState, margin(0, 0, 0, 16));
        phone = edit("+7", InputType.TYPE_CLASS_PHONE);
        password = edit("Пароль от аккаунта", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pin = edit("PIN из приложения GWM", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field(form, "Телефон", phone);
        field(form, "Пароль", password);
        field(form, "PIN управления", pin);
        connectButton = primary("Подключиться");
        form.addView(connectButton, margin(0, 12, 0, 0));
        connectButton.setOnClickListener(v -> connectToGwm());

        LinearLayout security = card();
        account.addView(security, margin(0, 12, 0, 0));
        security.addView(section("Вход в приложение"));
        security.addView(muted("Используй отпечаток пальца или другую надёжную биометрию телефона. Код входа останется доступен.", 14), margin(0, 6, 0, 12));
        biometricSetting = button("");
        updateBiometricSetting();
        biometricSetting.setOnClickListener(v -> {
            if (lock.biometrics()) {
                lock.setBiometrics(false);
                updateBiometricSetting();
            } else authenticate();
        });
        security.addView(biometricSetting);
    }

    private void field(LinearLayout form, String name, EditText input) {
        TextView label = muted(name, 14);
        input.setId(View.generateViewId());
        label.setLabelFor(input.getId());
        form.addView(label, margin(0, 0, 0, 4));
        form.addView(input, margin(0, 0, 0, 10));
    }

    private void buildPlanner() {
        ruleOverview = column();
        ruleEditor = column();
        planner.addView(ruleOverview);
        planner.addView(ruleEditor);

        LinearLayout clock = card();
        ruleOverview.addView(clock);
        clock.addView(eyebrow("ПРОГРЕВ САЛОНА"));
        ruleTime = clockFace();
        clock.addView(ruleTime);
        ruleDays = text("", 19, true);
        clock.addView(ruleDays);
        ruleClimate = muted("", 15);
        clock.addView(ruleClimate, margin(0, 6, 0, 16));
        Button edit = primary("Настроить расписание");
        edit.setOnClickListener(v -> beginEditing());
        clock.addView(edit);

        LinearLayout state = card();
        ruleOverview.addView(state, margin(0, 12, 0, 0));
        scheduleSummary = text("", 17, true);
        state.addView(scheduleSummary);
        scheduleTarget = muted("", 14);
        state.addView(scheduleTarget, margin(0, 4, 0, 0));
        lastRun = muted("", 14);
        state.addView(lastRun, margin(0, 10, 0, 0));
        notificationButton = button("Включить уведомления об автозапуске");
        ruleOverview.addView(notificationButton, margin(0, 10, 0, 0));
        notificationButton.setOnClickListener(v -> {
            boolean appEnabled = getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
            Intent settings = new Intent(appEnabled ? Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                    : Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            if (appEnabled) settings.putExtra(Settings.EXTRA_CHANNEL_ID, ClimateCommandService.RESULTS);
            startActivity(settings);
        });
        exactButton = button("Разрешить точное время запуска");
        ruleOverview.addView(exactButton, margin(0, 10, 0, 0));
        exactButton.setOnClickListener(v -> requestExactAlarmAccess());

        LinearLayout timing = card();
        ruleEditor.addView(timing);
        scheduleEnabled = new Switch(this);
        scheduleEnabled.setText("Прогрев по расписанию");
        scheduleEnabled.setTextColor(PAPER);
        scheduleEnabled.setTextSize(18);
        scheduleEnabled.setSwitchPadding(dp(10));
        scheduleEnabled.setMinHeight(dp(48));
        timing.addView(scheduleEnabled);
        timing.addView(muted("Время запуска", 14), margin(0, 10, 0, 0));
        timeButton = button("");
        timeButton.setTextSize(36);
        timeButton.setTextColor(ACCENT);
        timeButton.setContentDescription("Изменить время запуска");
        timeButton.setOnClickListener(v -> {
            activeDialog = new TimePickerDialog(this, (picker, h, m) -> {
                selectedHour = h;
                selectedMinute = m;
                updateTimeLabel();
            }, selectedHour, selectedMinute, true);
            activeDialog.show();
        });
        timing.addView(timeButton);

        LinearLayout week = card();
        ruleEditor.addView(week, margin(0, 10, 0, 0));
        week.addView(section("Повторять"));
        LinearLayout shortcuts = new LinearLayout(this);
        String[] labels = {"Будни", "Выходные", "Все дни"};
        for (int i = 0; i < labels.length; i++) {
            int mask = PRESET_MASKS[i];
            presets[i] = button(labels[i]);
            presets[i].setMinWidth(0);
            presets[i].setMinimumWidth(0);
            presets[i].setTextSize(14);
            presets[i].setPadding(dp(2), 0, dp(2), 0);
            presets[i].setOnClickListener(v -> setDraftDays(mask));
            shortcuts.addView(presets[i], weightedSlot());
        }
        week.addView(shortcuts, margin(0, 8, 0, 6));
        dayChecks = new CheckBox[7];
        int[][] states = {{android.R.attr.state_checked}, {}};
        LinearLayout row = null;
        int available = getResources().getConfiguration().screenWidthDp;
        int perRow = available >= 444 && getResources().getConfiguration().fontScale <= 1.15f ? 7 : 4;
        for (int i = 0; i < 7; i++) {
            if (i % perRow == 0) { row = new LinearLayout(this); week.addView(row); }
            CheckBox chip = new CheckBox(this);
            chip.setButtonDrawable(null);
            chip.setGravity(Gravity.CENTER);
            chip.setText(DAY_LABELS[i]);
            chip.setContentDescription(DAY_NAMES[i]);
            chip.setMinHeight(dp(48));
            chip.setPadding(0, 0, 0, 0);
            chip.setTextColor(new ColorStateList(states, new int[]{INK, PAPER}));
            android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
            bg.addState(states[0], round(ACCENT, 10));
            bg.addState(states[1], outline(INK, 10));
            chip.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), bg, null));
            dayChecks[i] = chip;
            chip.setOnCheckedChangeListener((btn, checked) -> updatePresets());
            row.addView(chip, weightedSlot());
        }
        if (perRow == 4) row.addView(new View(this), weightedSlot());

        LinearLayout climate = card();
        ruleEditor.addView(climate, margin(0, 10, 0, 12));
        climate.addView(section("Климат в салоне"), margin(0, 0, 0, 8));
        temperatureValue = text("", 16, true);
        temperatureBar = slider(climate, temperatureValue, "Температура", " °C", 16, 32, schedule.temperature);
        durationValue = text("", 16, true);
        durationBar = slider(climate, durationValue, "Длительность", " мин", 5, 30, schedule.duration);

        Button save = primary("Сохранить");
        save.setOnClickListener(v -> saveSchedule());
        ruleEditor.addView(save);
        Button cancel = button("Отменить изменения");
        cancel.setOnClickListener(v -> setEditing(false));
        ruleEditor.addView(cancel, margin(0, 6, 0, 0));
        Button test = button("Пробный запуск на 5 минут");
        test.setOnClickListener(v -> confirmTestCommand());
        ruleEditor.addView(test, margin(0, 14, 0, 0));
        ruleEditor.addView(muted("Если в GWM включён ежедневный повтор, отключи его, чтобы машина не прогревалась в пропущенные дни.", 14), margin(4, 12, 4, 10));
        setEditing(false);
    }

    private void beginEditing() {
        selectedHour = schedule.hour;
        selectedMinute = schedule.minute;
        updateTimeLabel();
        setDraftDays(schedule.daysMask);
        temperatureBar.setProgress(schedule.temperature);
        durationBar.setProgress(schedule.duration);
        scheduleEnabled.setChecked(schedule.enabled || !hasSavedRule());
        setEditing(true);
    }

    private void restoreEditor(Bundle state) {
        selectedHour = state.getInt("hour");
        selectedMinute = state.getInt("minute");
        updateTimeLabel();
        setDraftDays(state.getInt("mask"));
        temperatureBar.setProgress(state.getInt("temperature"));
        durationBar.setProgress(state.getInt("duration"));
        scheduleEnabled.setChecked(state.getBoolean("enabled"));
        setEditing(true);
    }

    private void setEditing(boolean open) {
        editing = open;
        ruleOverview.setVisibility(open ? View.GONE : View.VISIBLE);
        ruleEditor.setVisibility(open ? View.VISIBLE : View.GONE);
        scroll.scrollTo(0, 0);
    }

    private int draftMask() {
        int mask = 0;
        for (int i = 0; i < dayChecks.length; i++) if (dayChecks[i].isChecked()) mask |= 1 << i;
        return mask;
    }

    private void setDraftDays(int mask) {
        for (int i = 0; i < 7; i++) dayChecks[i].setChecked((mask & (1 << i)) != 0);
        updatePresets();
    }

    private void updatePresets() {
        int days = draftMask();
        for (int i = 0; i < presets.length; i++) {
            boolean active = days == PRESET_MASKS[i];
            presets[i].setSelected(active);
            presets[i].setTextColor(active ? ACCENT : MUTED);
            decorate(presets[i], active ? 0xff293c38 : PANEL, 10);
        }
    }

    private LinearLayout.LayoutParams weightedSlot() {
        LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(0, -2, 1f);
        slot.setMargins(dp(2), dp(2), dp(2), dp(2));
        return slot;
    }

    private SeekBar slider(LinearLayout card, TextView label, String title, String unit,
                           int min, int max, int selected) {
        card.addView(label, margin(0, 3, 0, 1));
        label.setText(title + " · " + selected + unit);
        SeekBar scale = new SeekBar(this);
        scale.setContentDescription(title);
        scale.setMinimumHeight(dp(48));
        scale.setMin(min);
        scale.setMax(max);
        scale.setProgress(selected);
        scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                label.setText(title + " · " + progress + unit);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        card.addView(scale);
        return scale;
    }

    private void updateTimeLabel() {
        String value = String.format(Locale.ROOT, "%02d:%02d", selectedHour, selectedMinute);
        timeButton.setText(value);
        timeButton.setContentDescription("Время запуска " + value + ". Изменить");
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private void showPage(int index) {
        View[] views = {remote, planner, account, controls};
        if (index < 0 || index >= views.length) return;
        currentPage = index;
        String[] titles = {"haval", "Расписание", "Профиль", "Пульт"};
        profileButton.setText(index == 2 ? "Назад" : "Профиль");
        pageTitle.setText(titles[index]);
        for (int i = 0; i < views.length; i++) {
            boolean active = i == index;
            views[i].setVisibility(active ? View.VISIBLE : View.GONE);
            if (tabs[i] == null) continue;
            tabs[i].setSelected(active);
            tabLabels[i].setTextColor(active ? ACCENT : MUTED);
            ((NavigationGlyph) tabs[i].getChildAt(0)).setInk(active ? ACCENT : MUTED);
            tabs[i].setBackground(new RippleDrawable(ColorStateList.valueOf(0x20ffffff),
                    round(active ? 0xff2b3738 : PANEL, 16), null));
        }
        scroll.scrollTo(0, 0);
        views[index].animate().cancel();
        views[index].setAlpha(0f);
        views[index].setTranslationY(dp(8));
        views[index].animate().alpha(1f).translationY(0).setDuration(210).start();
        updateScheduleSummary();
    }

    private void buildRemote() {
        LinearLayout hero = column();
        hero.setPadding(dp(18), dp(16), dp(18), dp(8));
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xffedf1ee, 0xffb9c9cc, 0xff879caa});
        gradient.setCornerRadius(dp(24));
        hero.setBackground(gradient);
        remote.addView(hero, margin(0, 0, 0, 12));
        vehicleCaption = eyebrow("МОЙ ГАРАЖ");
        vehicleCaption.setTextColor(0xff36464a);
        hero.addView(vehicleCaption);
        vehicleTitle = text("HAVAL F7", 35, true);
        vehicleTitle.setLetterSpacing(-0.04f);
        vehicleTitle.setTextColor(INK);
        hero.addView(vehicleTitle);
        ImageView car = new ImageView(this);
        car.setImageResource(R.drawable.haval_f7_profile);
        car.setScaleType(ImageView.ScaleType.FIT_CENTER);
        car.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        hero.addView(car, new LinearLayout.LayoutParams(-1, dp(158)));
        vehicleSpinner = new Spinner(this);
        remote.addView(vehicleSpinner, new LinearLayout.LayoutParams(-1, dp(48)));
        setVehicles(new ArrayList<>());
        vehicleSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                renderCommands();
                updateScheduleSummary();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { renderCommands(); }
        });
        homeAction = primary("");
        remote.addView(homeAction, margin(0, 0, 0, 22));

        shortcuts = column();
        remote.addView(shortcuts);
        LinearLayout agenda = card();
        agenda.setFocusable(true);
        agenda.setOnClickListener(v -> showPage(1));
        remote.addView(agenda);
        agenda.addView(eyebrow("БЛИЖАЙШИЙ ПРОГРЕВ"));
        remoteSchedule = text("", 24, true);
        agenda.addView(remoteSchedule, margin(0, 8, 0, 3));
        homeAgenda = muted("", 15);
        agenda.addView(homeAgenda);
        TextView more = text("Открыть расписание   ›", 15, true);
        more.setTextColor(ACCENT);
        agenda.addView(more, margin(0, 14, 0, 0));
        commandList = column();
        controls.addView(commandList);
        try (java.io.InputStream input = getAssets().open("remote_commands.json")) {
            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int length;
            while ((length = input.read(chunk)) != -1) buffer.write(chunk, 0, length);
            catalog = new JSONArray(buffer.toString("UTF-8"));
        } catch (Exception ignored) {
            catalog = new JSONArray();
        }
        renderCommands();
    }

    private Vehicle selectedVehicle() {
        int position = vehicleSpinner.getSelectedItemPosition();
        return position >= 0 && position < vehicles.size() ? vehicles.get(position) : null;
    }

    private void fetchGarageStatus() {
        Vehicle vehicle = selectedVehicle();
        GwmApiClient client = connectedClient;
        int request = ++statusRequest;
        statusVehicle = vehicle;
        lastStatus = null;
        readAt = "";
        readingStatus = vehicle != null && client != null;
        drawShortcuts();
        if (!readingStatus) return;
        executor.execute(() -> {
            JSONObject result;
            try { result = client.lastStatus(vehicle.vin); }
            catch (Exception unavailable) { result = null; }
            JSONObject snapshot = result;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing() || request != statusRequest || selectedVehicle() != vehicle) return;
                lastStatus = snapshot;
                readingStatus = false;
                readAt = android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date());
                drawShortcuts();
            });
        });
    }

    private void drawShortcuts() {
        if (shortcuts == null) return;
        shortcuts.removeAllViews();
        Vehicle v = statusVehicle;
        if (v == null || catalog == null) return;
        LinearLayout row = null;
        int count = 0;
        for (GarageShortcut shortcut : GarageShortcut.values()) {
            List<JSONObject> actions = new ArrayList<>();
            for (int i = 0; i < catalog.length(); i++) {
                JSONObject item = catalog.optJSONObject(i);
                if (item == null || !supports(v, item.optString("cap"))) continue;
                String key = item.optString("key");
                if (shortcut.start.equals(key) || shortcut.stop.equals(key)) actions.add(item);
            }
            if (actions.isEmpty()) continue;
            if (count == 0) shortcuts.addView(section("Быстрый доступ"), margin(2, 0, 0, 6));
            if (count++ % 2 == 0) { row = new LinearLayout(this); shortcuts.addView(row); }
            LinearLayout tile = card();
            Boolean active = shortcut.read(lastStatus);
            String state = active == null ? "Нет данных" : active ? shortcut.active : shortcut.inactive;
            ImageView icon = new ImageView(this);
            icon.setImageResource(shortcut.icon);
            icon.setColorFilter(active == null ? MUTED : active ? 0xff70de95 : 0xffff908d);
            tile.addView(icon, new LinearLayout.LayoutParams(dp(26), dp(26)));
            tile.addView(text(shortcut.title, 15, true), margin(0, 6, 0, 1));
            tile.addView(muted(state, 13));
            tile.setFocusable(true);
            tile.setContentDescription(shortcut.title + ", " + state);
            tile.setOnClickListener(view -> {
                if (active == null) { openCategory(v, shortcut.title, actions); return; }
                String target = active ? shortcut.stop : shortcut.start;
                for (JSONObject item : actions) {
                    if (target.equals(item.optString("key"))) {
                        confirmCommand(v, item.optString("label"), () -> connectedClient.sendCommand(
                                v.vin, connectedPin, item.getString("type"), item.getJSONObject("instructions")));
                        return;
                    }
                }
                openCategory(v, shortcut.title, actions);
            });
            row.addView(tile, weightedSlot());
        }
        if (count == 0) return;
        if (count % 2 == 1) row.addView(new View(this), weightedSlot());
        Button refresh = button(readingStatus ? "Запрашиваем данные…" : "Обновить состояния");
        refresh.setEnabled(!readingStatus && !sending);
        refresh.setOnClickListener(view -> fetchGarageStatus());
        shortcuts.addView(refresh, margin(0, 6, 0, 0));
        shortcuts.addView(muted(readingStatus ? "Последние данные автомобиля из GWM"
                : lastStatus == null ? "GWM не вернул состояния" : "Последний запрос к GWM в " + readAt, 13), margin(3, 5, 0, 16));
    }

    private void renderCommands() {
        if (commandList == null || catalog == null) return;
        commandList.removeAllViews();
        Vehicle selected = selectedVehicle();
        if (statusVehicle != selected) fetchGarageStatus();
        else drawShortcuts();
        vehicleTitle.setText(selected == null ? "HAVAL F7" : selected.name);
        vehicleCaption.setText(selected == null ? "МОЙ ГАРАЖ" : "МОЙ АВТОМОБИЛЬ");
        vehicleSpinner.setVisibility(vehicles.size() > 1 ? View.VISIBLE : View.GONE);
        boolean hasClimate = selected != null && supports(selected, "1-1-9");
        homeAction.setText(selected == null ? "Подключить автомобиль" : hasClimate ? "Запустить климат" : "Открыть пульт");
        homeAction.setOnClickListener(v -> {
            if (selected == null) { profileOrigin = 0; showPage(2); }
            else if (hasClimate) chooseClimate(selected);
            else showPage(3);
        });
        if (selected == null || selected.capabilities == null) {
            LinearLayout empty = card();
            empty.addView(section(selected == null ? "Подключи автомобиль" : "Список команд недоступен"));
            empty.addView(muted(selected == null ? "Войди в GWM, чтобы увидеть команды своей машины." : "Обнови подключение в профиле, чтобы получить список функций.", 15), margin(0, 6, 0, 18));
            Button login = primary("Открыть профиль");
            empty.addView(login);
            login.setOnClickListener(v -> { profileOrigin = 3; showPage(2); });
            commandList.addView(empty);
            return;
        }
        if (supports(selected, "1-1-9")) {
            LinearLayout climate = card();
            commandList.addView(climate, margin(0, 0, 0, 10));
            climate.addView(eyebrow("САЛОН"));
            climate.addView(section("Климат"), margin(0, 3, 0, 3));
            Button start = primary("Запустить климат");
            climate.addView(start, margin(0, 8, 0, 4));
            start.setOnClickListener(v -> chooseClimate(selected));
            addAction(climate, "Выключить климат", () -> confirmCommand(selected, "Выключить климат",
                    () -> connectedClient.sendClimate(selected.vin, connectedPin, 22, 15, false)));
        }
        java.util.Map<String, List<JSONObject>> groups = new java.util.LinkedHashMap<>();
        for (int position = 0; position < catalog.length(); position++) {
            JSONObject item = catalog.optJSONObject(position);
            if (item == null || !supports(selected, item.optString("cap"))) continue;
            groups.computeIfAbsent(moduleName(item), key -> new ArrayList<>()).add(item);
        }
        addModuleSection(selected, groups, "Комфорт", "Руль", "Сиденье водителя", "Сиденье пассажира", "Обогрев стёкол");
        addModuleSection(selected, groups, "Автомобиль", "Двигатель", "Двери и багажник", "Окна и люк", "Поиск автомобиля");
        if (!groups.isEmpty()) addModuleSection(selected, groups, "Другие функции", groups.keySet().toArray(new String[0]));
        if (commandList.getChildCount() == 0) {
            commandList.addView(text("Для этого автомобиля GWM не объявил доступных команд.", 14, false));
        }
    }

    private static boolean supports(Vehicle vehicle, String capability) {
        if (vehicle.capabilities == null || capability.isEmpty()) return false;
        for (String code : vehicle.capabilities) {
            if (code.equals(capability) || code.startsWith(capability + "-")) return true;
        }
        return false;
    }

    private static void collectCodes(Object node, Set<String> result) {
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            String code = object.optString("functionCode");
            if (!code.isEmpty()) result.add(code);
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) collectCodes(object.opt(keys.next()), result);
        } else if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) collectCodes(array.opt(i), result);
        }
    }

    private interface Command { void send() throws Exception; }

    private void addModuleSection(Vehicle vehicle, java.util.Map<String, List<JSONObject>> groups,
                                  String title, String... names) {
        LinearLayout list = card();
        for (String name : names) {
            List<JSONObject> items = groups.remove(name);
            if (items == null) continue;
            if (list.getChildCount() > 0) {
                View line = new View(this);
                line.setBackgroundColor(BORDER);
                list.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
            }
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(54));
            row.setFocusable(true);
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24ffffff), round(PANEL, 8), null));
            row.setOnClickListener(v -> openCategory(vehicle, name, items));
            ImageView icon = new ImageView(this);
            icon.setImageResource(moduleIcon(name));
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView label = text(name, 16, false);
            label.setPadding(dp(13), dp(8), dp(4), dp(8));
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            TextView arrow = muted("›", 24);
            arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(arrow);
            list.addView(row);
        }
        if (list.getChildCount() > 0) {
            commandList.addView(section(title), margin(2, 10, 0, 7));
            commandList.addView(list, margin(0, 0, 0, 8));
        }
    }

    private int moduleIcon(String module) {
        switch (module) {
            case "Руль": return R.drawable.control_wheel;
            case "Сиденье водителя":
            case "Сиденье пассажира": return R.drawable.control_seat;
            case "Двигатель": return R.drawable.control_power;
            case "Двери и багажник": return R.drawable.control_lock;
            case "Поиск автомобиля": return R.drawable.control_pin;
            case "Обогрев стёкол": return R.drawable.control_heat;
            default: return R.drawable.control_window;
        }
    }

    private String moduleName(JSONObject item) {
        String key = item.optString("key");
        if (key.startsWith("engine_")) return "Двигатель";
        if (key.endsWith("_vehicle") || key.endsWith("_trunk")) return "Двери и багажник";
        if (key.startsWith("leftFront_")) return "Сиденье водителя";
        if (key.startsWith("rightFront_")) return "Сиденье пассажира";
        if (key.startsWith("steering_wheel_")) return "Руль";
        if (key.startsWith("windshield_") || key.startsWith("rear_defrost_")) return "Обогрев стёкол";
        return item.optString("group");
    }

    private void openCategory(Vehicle vehicle, String title, List<JSONObject> commands) {
        String[] names = new String[commands.size()];
        for (int index = 0; index < names.length; index++) names[index] = commands.get(index).optString("label");
        String[] options = names.clone();
        if (title.startsWith("Сиденье ")) {
            for (int i = 0; i < options.length; i++) {
                String level = commands.get(i).optString("key");
                options[i] = level.endsWith("_0") ? "Выключить подогрев" : "Подогрев · уровень " + level.substring(level.lastIndexOf('_') + 1);
            }
        }
        activeDialog = new AlertDialog.Builder(this).setTitle(title).setItems(options, (dialog, index) -> {
            JSONObject item = commands.get(index);
            confirmCommand(vehicle, title.startsWith("Сиденье ") ? title + " · " + options[index] : names[index], () -> connectedClient.sendCommand(vehicle.vin, connectedPin,
                    item.getString("type"), item.getJSONObject("instructions")));
        }).setNegativeButton("Назад", null).show();
    }

    private void addAction(LinearLayout list, String label, Runnable callback) {
        Button action = button(label);
        action.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        action.setPadding(dp(12), dp(8), dp(12), dp(8));
        decorate(action, INK, 12);
        list.addView(action, margin(0, 2, 0, 4));
        action.setOnClickListener(view -> callback.run());
    }

    private void chooseClimate(Vehicle vehicle) {
        LinearLayout controls = column();
        controls.setPadding(dp(22), dp(10), dp(22), dp(6));
        controls.addView(muted(vehicle.name + " · разовый запуск", 14));
        SeekBar temperature = slider(controls, text("", 16, true), "Температура", " °C", 16, 32, schedule.temperature);
        SeekBar duration = slider(controls, text("", 16, true), "Длительность", " мин", 5, 30, schedule.duration);
        activeDialog = new AlertDialog.Builder(this).setTitle("Запуск климата").setView(controls)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Запустить", (dialog, which) -> runCommand("Запуск климата · " + vehicle.name,
                        () -> connectedClient.sendClimate(vehicle.vin, connectedPin,
                                temperature.getProgress(), duration.getProgress(), true)))
                .show();
    }

    private void confirmCommand(Vehicle vehicle, String label, Command command) {
        if (sending || refreshing || connectedClient == null) {
            showStatus("Дождись завершения текущего запроса GWM.");
            return;
        }
        activeDialog = new AlertDialog.Builder(this).setTitle(label)
                .setMessage(vehicle.name + " · отправить команду автомобилю?")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Отправить", (dialog, which) -> runCommand(label, command))
                .show();
    }

    private void runCommand(String label, Command command) {
        if (sending || refreshing) {
            showStatus("Дождись завершения текущего запроса GWM.");
            return;
        }
        sending = true;
        updateConnectionState();
        showCommandProgress(label);
        executor.execute(() -> {
            String failure = null;
            try {
                command.send();
            } catch (Exception e) {
                failure = safeMessage(e);
            }
            String error = failure;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                sending = false;
                updateConnectionState();
                if (commandDialog != null) commandDialog.dismiss();
                commandDialog = null;
                boolean rejected = error != null && error.startsWith("Команда отклонена GWM");
                if (unlocked) showCommandResult(label, error, rejected);
                fetchGarageStatus();
            });
        });
    }

    private void showCommandProgress(String label) {
        LinearLayout content = column();
        content.setPadding(dp(22), dp(12), dp(22), dp(24));
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.addView(new CommandSignalView(this, ACCENT), new LinearLayout.LayoutParams(-1, dp(90)));
        TextView detail = muted(label, 15);
        detail.setGravity(Gravity.CENTER);
        addDialogHeading(content, "Отправляем команду");
        content.addView(detail, margin(0, 6, 0, 0));
        presentCommandDialog(content, false);
    }

    private void showCommandResult(String label, String error, boolean rejected) {
        boolean success = error == null;
        LinearLayout content = column();
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(22), dp(14), dp(22), dp(8));
        TextView badge = text(success ? "✓" : rejected ? "×" : "?", 30, true);
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(success ? ACCENT : rejected ? 0xffffb6ac : 0xffe6c690);
        badge.setBackground(round(success ? 0xff293c38 : rejected ? 0xff482e2b : 0xff433c2e, 28));
        content.addView(badge, new LinearLayout.LayoutParams(dp(56), dp(56)));
        addDialogHeading(content, success ? "Команда выполнена" : rejected ? "Команда отклонена" : "Нет подтверждения");
        TextView detail = muted(label, 15);
        detail.setGravity(Gravity.CENTER);
        content.addView(detail, margin(0, 12, 0, 5));
        if (!success) {
            TextView reason = muted(error, 14);
            reason.setGravity(Gravity.CENTER);
            content.addView(reason);
        }
        Button done = primary("Закрыть");
        content.addView(done, margin(0, 18, 0, 4));
        done.setOnClickListener(v -> commandDialog.dismiss());
        presentCommandDialog(content, true);
        badge.setScaleX(.78f);
        badge.setScaleY(.78f);
        badge.setAlpha(0f);
        badge.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(220).start();
    }

    private void addDialogHeading(LinearLayout content, String label) {
        TextView heading = section(label);
        heading.setGravity(Gravity.CENTER);
        content.addView(heading, margin(0, 12, 0, 0));
    }

    private void presentCommandDialog(LinearLayout content, boolean cancelable) {
        ScrollView viewport = new ScrollView(this);
        viewport.addView(content);
        viewport.setBackground(outline(PANEL, 22));
        commandDialog = new AlertDialog.Builder(this).setView(viewport).setCancelable(cancelable).create();
        commandDialog.show();
        android.view.Window window = commandDialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(Math.min(dp(404), shell.getWidth() - shell.getPaddingLeft()
                    - shell.getPaddingRight() - dp(32)), -2);
        }
    }

    private void updateScheduleSummary() {
        if (scheduleSummary == null || exactButton == null) return;
        Vehicle vehicle = selectedVehicle();
        boolean exact = ScheduleManager.hasExactAlarmAccess(this);
        String next = schedule.enabled ? ScheduleManager.nextDescription(this) : "";
        boolean saved = hasSavedRule();
        String days = shortDays(schedule.daysMask);
        ruleTime.setText(String.format(Locale.ROOT, "%02d:%02d", schedule.hour, schedule.minute));
        ruleDays.setText(days);
        ruleClimate.setText(schedule.temperature + " °C   ·   " + schedule.duration + " мин");
        scheduleSummary.setText(schedule.enabled ? "Ближайший запуск · " + next
                : saved ? "Прогрев выключен" : "Расписание ещё не включено");
        String target = !schedule.vin.isEmpty() ? schedule.vehicleName : vehicle == null ? "Для включения подключи автомобиль в профиле." : vehicle.name;
        if (schedule.enabled && !exact) target += " · Android может задержать запуск";
        if (vehicle != null && !schedule.vin.isEmpty() && !vehicle.vin.equals(schedule.vin)) target += "\nВыбран другой автомобиль: " + vehicle.name;
        scheduleTarget.setText(target);
        remoteSchedule.setText(schedule.enabled ? next : saved ? "На паузе" : "Не запланирован");
        homeAgenda.setText(schedule.enabled ? schedule.vehicleName + " · " + schedule.temperature + " °C · " + schedule.duration + " мин"
                : saved ? days : "Выбери дни недели и время запуска");
        exactButton.setVisibility(schedule.enabled && !exact ? View.VISIBLE : View.GONE);
        notificationButton.setVisibility(ClimateCommandService.resultsEnabled(this) ? View.GONE : View.VISIBLE);
        renderLastRun();
    }

    private void updateConnectionState() {
        if (connectionState == null) return;
        String label = refreshing ? "Подключаем автомобиль…"
                : connectionError != null ? "Не удалось обновить подключение"
                : connectedClient != null ? "Аккаунт подключён" : "Аккаунт GWM не подключён";
        connectionState.setText(connectionError == null ? label : label + "\n" + connectionError);
        connectionState.setTextColor(connectedClient != null && connectionError == null && !refreshing ? ACCENT : MUTED);
        connectButton.setEnabled(!refreshing && !sending);
        connectButton.setText(refreshing ? "Подключение…" : connectedClient != null ? "Переподключиться" : "Подключиться");
    }

    private void connectToGwm() {
        String enteredPhone = phone.getText().toString().trim();
        String enteredPassword = password.getText().toString();
        String enteredPin = pin.getText().toString().trim();
        if (enteredPhone.isEmpty() || enteredPassword.isEmpty() || enteredPin.isEmpty()) {
            showStatus("Введи телефон, пароль и PIN дистанционного управления."); return;
        }
        if (refreshing || sending) return;
        refreshing = true;
        connectionError = null;
        updateConnectionState();
        showStatus("Вхожу в GWM и получаю список автомобилей…");
        executor.execute(() -> {
            try {
                String deviceId = getGwmDeviceId();
                GwmApiClient api = new GwmApiClient(this, enteredPhone, enteredPassword, deviceId);
                JSONArray rawVehicles = api.loginAndListVehicles();
                api.checkPin(enteredPin);
                ArrayList<Vehicle> loaded = new ArrayList<>();
                for (int i = 0; i < rawVehicles.length(); i++) {
                    JSONObject car = rawVehicles.optJSONObject(i);
                    if (car == null) continue;
                    String vin = car.optString("vin", "").trim();
                    if (vin.isEmpty()) continue;
                    String name = car.optString("vehicleName", car.optString("modelName", "GWM"));
                    Set<String> capabilities = null;
                    try {
                        JSONObject payload = api.vehicleCapabilities(vin, car.optInt("ownership", 1));
                        if (payload.opt("data") instanceof JSONObject || payload.opt("data") instanceof JSONArray) {
                            capabilities = new HashSet<>();
                            collectCodes(payload.opt("data"), capabilities);
                        }
                    } catch (Exception ignored) {}
                    loaded.add(new Vehicle(name, vin, capabilities));
                }
                if (loaded.isEmpty()) throw new Exception("В аккаунте не найден привязанный автомобиль");
                secureStore.put("phone", enteredPhone);
                secureStore.put("password", enteredPassword);
                secureStore.put("pin", enteredPin);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    refreshing = false;
                    connectedClient = api;
                    connectedPin = enteredPin;
                    setVehicles(loaded);
                    renderCommands();
                    updateConnectionState();
                    updateScheduleSummary();
                    showStatus("Подключено. PIN принят; найдено автомобилей: " + loaded.size() + ".");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    refreshing = false;
                    connectionError = safeMessage(e);
                    updateConnectionState();
                    showStatus("Не удалось подключиться: " + connectionError);
                });
            }
        });
    }

    private void setVehicles(List<Vehicle> loaded) {
        String prior = schedule.vin;
        vehicles.clear(); vehicles.addAll(loaded);
        ArrayList<String> labels = new ArrayList<>();
        for (Vehicle v : vehicles) labels.add(v.name + " · " + v.vin.substring(Math.max(0, v.vin.length() - 6)));
        if (labels.isEmpty()) labels.add("Сначала подключись к GWM");
        vehicleSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        for (int i = 0; i < vehicles.size(); i++) if (vehicles.get(i).vin.equals(prior)) { vehicleSpinner.setSelection(i); break; }
    }

    private void saveSchedule() {
        int mask = draftMask();
        if (!scheduleEnabled.isChecked()) {
            if (mask == 0) { showStatus("Отметь хотя бы один день недели."); return; }
            schedule.enabled = false;
            copyDraft(mask);
            schedule.save(this);
            ScheduleManager.cancel(this);
            setEditing(false);
            updateScheduleSummary();
            showStatus("Автоматический прогрев выключен.");
            return;
        }
        if (vehicles.isEmpty()) {
            activeDialog = new AlertDialog.Builder(this).setTitle("Подключи автомобиль")
                    .setMessage("Для включения расписания нужен аккаунт GWM. Выбранные параметры останутся в редакторе.")
                    .setNegativeButton("Назад", null)
                    .setPositiveButton("В профиль", (d, w) -> { profileOrigin = 1; showPage(2); }).show();
            return;
        }
        if (mask == 0) { showStatus("Отметь хотя бы один день недели."); return; }
        int selected = vehicleSpinner.getSelectedItemPosition();
        if (selected < 0 || selected >= vehicles.size()) { showStatus("Выбери автомобиль."); return; }
        if (!supports(vehicles.get(selected), "1-1-9")) {
            showStatus("GWM не подтвердил поддержку климата для выбранного автомобиля.");
            return;
        }
        copyDraft(mask);
        schedule.vin = vehicles.get(selected).vin; schedule.vehicleName = vehicles.get(selected).name;
        schedule.enabled = true;
        schedule.save(this);
        ScheduleManager.scheduleNext(this);
        setEditing(false);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 32);
        }
        updateScheduleSummary();
        String days = selectedDays(mask);
        String time = String.format(Locale.ROOT, "%02d:%02d", schedule.hour, schedule.minute);
        if (ScheduleManager.hasExactAlarmAccess(this)) {
            showStatus("Сохранено: " + days + " в " + time + ", " + schedule.temperature + " °C / " + schedule.duration + " мин. Ближайший запуск: " + ScheduleManager.nextDescription(this));
        } else {
            showStatus("Сохранено, но Android может задерживать запуск. Нажми «Разрешить точное время запуска».");
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 32 && unlocked) updateScheduleSummary();
    }

    private boolean hasSavedRule() {
        return getSharedPreferences("schedule", MODE_PRIVATE).contains(WeeklySchedule.KEY);
    }

    private void copyDraft(int mask) {
        schedule.daysMask = mask;
        schedule.hour = selectedHour;
        schedule.minute = selectedMinute;
        schedule.temperature = temperatureBar.getProgress();
        schedule.duration = durationBar.getProgress();
    }

    private String shortDays(int mask) {
        if (mask == 31) return "По будням";
        if (mask == 96) return "По выходным";
        if (mask == 127) return "Каждый день";
        List<String> names = new ArrayList<>();
        for (int i = 0; i < 7; i++) if ((mask & (1 << i)) != 0) names.add(DAY_LABELS[i]);
        return String.join(" · ", names);
    }

    @Override public void onBackPressed() {
        if (!unlocked) { finish(); return; }
        if (currentPage == 2) showPage(profileOrigin);
        else if (currentPage == 1 && editing) setEditing(false);
        else if (currentPage != 0) showPage(0);
        else super.onBackPressed();
    }

    private TextView eyebrow(String value) {
        TextView label = muted(value, 12);
        label.setLetterSpacing(.10f);
        return label;
    }

    private TextView clockFace() {
        TextView label = text("", 62, false);
        label.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        label.setTextColor(ACCENT);
        label.setFontFeatureSettings("tnum");
        label.setLetterSpacing(-0.045f);
        return label;
    }

    private void confirmTestCommand() {
        int selected = vehicleSpinner.getSelectedItemPosition();
        if (selected < 0 || selected >= vehicles.size()) { showStatus("Сначала подключись и выбери автомобиль."); return; }
        Vehicle vehicle = vehicles.get(selected);
        int temp = temperatureBar.getProgress();
        activeDialog = new AlertDialog.Builder(this)
                .setTitle("Запустить климат сейчас?")
                .setMessage("Отправить GWM команду запуска на " + vehicle.name + " при " + temp + " °C на 5 минут?")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Запустить", (dialog, which) -> sendTestCommand(vehicle, temp))
                .show();
    }

    private void sendTestCommand(Vehicle vehicle, int temp) {
        if (connectedClient == null || !supports(vehicle, "1-1-9")) {
            showStatus("GWM не подтвердил поддержку климата.");
            return;
        }
        runCommand("Пробный запуск климата", () -> connectedClient.startClimate(vehicle.vin, connectedPin, temp, 5));
    }

    private void requestExactAlarmAccess() {
        if (ScheduleManager.hasExactAlarmAccess(this)) { showStatus("Точное расписание уже разрешено."); return; }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception e) {
                showStatus("Открой системные настройки → Приложения → Специальный доступ → Будильники и напоминания.");
            }
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (unlocked) refreshGarage();
    }

    private void refreshGarage() {
        if (selectedVehicle() != null && !readingStatus && !sending) fetchGarageStatus();
        updateScheduleSummary();
        if (schedule != null && schedule.enabled && ScheduleManager.hasExactAlarmAccess(this)) {
            ScheduleManager.scheduleNext(this);
        }
    }

    private void renderLastRun() {
        String raw = getSharedPreferences("schedule", Context.MODE_PRIVATE).getString("last_run", "");
        if (lastRun == null) return;
        String[] parts = raw.split("\\|", 3);
        lastRun.setVisibility(parts.length == 3 ? View.VISIBLE : View.GONE);
        if (parts.length == 3) lastRun.setText(("ok".equals(parts[1]) ? "Последний запуск · " : "Последняя попытка · ") + parts[2]);
    }

    private TextView section(String label) {
        TextView heading = text(label, 19, true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) heading.setAccessibilityHeading(true);
        return heading;
    }

    private TextView muted(String label, int size) {
        TextView view = text(label, size, false);
        view.setTextColor(MUTED);
        return view;
    }

    private LinearLayout card() {
        LinearLayout card = column();
        card.setBackground(outline(PANEL, 18));
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        return card;
    }

    private GradientDrawable outline(int color, int radius) {
        GradientDrawable shape = round(color, radius);
        shape.setStroke(dp(1), BORDER);
        return shape;
    }

    private Button primary(String label) {
        Button action = button(label);
        action.setTextColor(INK);
        decorate(action, ACCENT, 14);
        return action;
    }
    private TextView text(String value, int sp, boolean bold) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(sp);
        view.setTextColor(PAPER); if (bold) view.setTypeface(null, android.graphics.Typeface.BOLD);
        return view;
    }
    private EditText edit(String hint, int inputType) {
        EditText e = new EditText(this); e.setHint(hint); e.setInputType(inputType); e.setSingleLine(true);
        e.setTextSize(16);
        e.setSaveEnabled(false);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setMinimumHeight(dp(52));
        e.setBackground(outline(INK, 12)); e.setPadding(dp(12), dp(8), dp(12), dp(8));
        return e;
    }
    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }
    private void decorate(Button button, int color, int radius) {
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
                round(color, radius), null));
    }
    private Button button(String label) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setStateListAnimator(null);
        button.setTextSize(16);
        button.setText(label);
        button.setTextColor(PAPER);
        button.setMinHeight(dp(50));
        decorate(button, PANEL, 14);
        return button;
    }
    private LinearLayout.LayoutParams margin(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(l), dp(t), dp(r), dp(b)); return lp;
    }
    @Override protected void onDestroy() {
        if (commandDialog != null) commandDialog.dismiss();
        executor.shutdown();
        super.onDestroy();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void showStatus(String value) {
        if (unlocked && !isFinishing() && !isDestroyed() && !refreshing) {
            android.widget.Toast.makeText(this, value, android.widget.Toast.LENGTH_LONG).show();
        }
    }
    private String selectedDays(int mask) {
        ArrayList<String> names = new ArrayList<>();
        for (int i = 0; i < 7; i++) if ((mask & (1 << i)) != 0) names.add(DAY_NAMES[i]);
        return String.join(", ", names);
    }
    private String getGwmDeviceId() {
        android.content.SharedPreferences prefs = getSharedPreferences("device", MODE_PRIVATE);
        String id = prefs.getString("id", "");
        if (id.isEmpty()) { id = UUID.randomUUID().toString().replace("-", ""); prefs.edit().putString("id", id).apply(); }
        return id;
    }
    private static String safeMessage(Exception e) {
        String message = e.getMessage();
        if (message == null || message.trim().isEmpty()) return "ошибка сети или ответа GWM";
        return message.length() > 200 ? message.substring(0, 200) : message;
    }

    private static final class Vehicle {
        final String name, vin;
        final Set<String> capabilities;
        Vehicle(String name, String vin, Set<String> capabilities) {
            this.name = name == null || name.trim().isEmpty() ? "GWM" : name;
            this.vin = vin;
            this.capabilities = capabilities;
        }
    }
}
