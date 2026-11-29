package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Two-pane remote-friendly settings owned by the launcher; system settings stay one click away. */
public final class LauncherSettingsActivity extends Activity
        implements View.OnClickListener, DialogInterface.OnClickListener, View.OnFocusChangeListener {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    static final String EXTRA_REORDER = "com.gathin.tvhome.extra.REORDER_FROM_SETTINGS";
    private static final int REQ_PICK_WALLPAPER = 1001;

    private SharedPreferences choices;
    private Config config;
    private LinearLayout sidebarList;
    private LinearLayout rightContainer;
    private ScrollView rightScroll;
    private TextView sectionTitle;
    private TextView sectionSubtitle;
    private final TextView[] sidebarTabs = new TextView[6];
    private int currentSection = -1;

    private int dialogMode;
    private String[] dialogValues;
    private String activeIntKey;
    private int[] activeIntPresets;
    private TextView activeIntBadge;

    private static final String[] SECTIONS = {
            "Layout & Grid", "Appearance", "Top Bar & Clock",
            "Apps & Motion", "Inputs & Remote", "System & Reset"
    };
    private static final String[] SUBTITLES = {
            "Tiles, dock, and grid",
            "Themes, wallpaper, and glow",
            "Header pills, clock, and screensaver",
            "Reorder, app library, and motion",
            "Live TV, startup app, and remote",
            "Reset state and TV settings"
    };

    private static final String[] THEMES = {"Default", "Minimal", "Glass", "Cinematic", "Retro", "Six Columns"};
    private static final String[] THEME_JSONS = {
            "{}",
            "{\"background_color\":\"#0E0F12\",\"columns\":5,\"dock_glass\":true,\"dock_opacity\":50,\"wallpaper\":false}",
            "{\"background_color\":\"#090C14\",\"columns\":5,\"dock_glass\":true,\"dock_opacity\":70,\"app_glow\":true}",
            "{\"background_color\":\"#090C14\",\"columns\":6,\"dock_glass\":true,\"dock_opacity\":65}",
            "{\"background_color\":\"#000000\",\"columns\":5}",
            "{\"columns\":6,\"dock_row\":true,\"dock_opacity\":70,\"dock_glass\":true}"
    };

    private static final int[] COL_VALS = {4, 5, 6, 7, 8};
    private static final int[] ROW_VALS = {0, 1, 2, 3};
    private static final int[] DOCK_VALS = {100, 70, 50, 30, 0};
    private static final String[] CLOCK_VALS = {"system", "12", "24"};

    private static final String[] SEC_LAYOUT_KEYS = {
            "dock_band", "dock_glass", "dock_row", "single_row", "dock_band_all",
            "dock_even_padding", "fill_dock", "dock_title", "always_show_names", "uniform_tiles"
    };
    private static final String[] SEC_APPEAR_KEYS = {
            "top_color_overlay", "cinematic_home", "cinematic_dots", "cinematic_white_focus", "cinematic_scrim", "cinematic_art",
            "ambient_glow", "app_glow", "glow_snap", "wallpaper_true_color", "wallpaper_captions", "sky_intensity"
    };
    private static final String[] SEC_TOPBAR_KEYS = {
            "top_menu", "launcher_settings_button", "reorder_button", "icon_only_buttons", "icon_only_inputs",
            "icon_only_vpn", "show_network_pill", "show_inputs_pill", "wifi_status_color", "wifi_status_warnings",
            "show_stats", "show_greeting", "header_white", "date_below_clock", "shamsi_date", "lunar_date",
            "home_idle_clock_minutes", "back_opens_clock", "clock_wallpaper", "clock_wallpaper_dim", "clock_glow"
    };
    private static final String[] SEC_APPS_KEYS = {
            "animations", "advanced_effects", "reduced_motion", "focus_overshoot", "fade_rows",
            "app_library", "library_button", "show_library_pill", "app_library_selection",
            "library_ok_opens", "tile_menu", "module_cards"
    };
    private static final String[] SEC_REMOTE_KEYS = {
            "boot_to_live_tv", "open_on_start_on_wake", "open_on_start_network_wait",
            "handle_view_inputs", "inputs_connected_only", "inputs_cec_state_only",
            "home_ignore_channel_keys", "key_filter", "gamepad_passthrough", "consume_volume_keys",
            "volume_pauses_filter", "home_long_press_home", "power_on_home", "power_on_home_always",
            "settings_key_panel", "settings_key_clear_task"
    };

    private static int[] presetsFor(String key) {
        switch (key) {
            case "cinematic_scrim":
            case "cinematic_art":
            case "sky_intensity": return new int[]{0, 25, 50, 75, 100};
            case "home_idle_clock_minutes": return new int[]{0, 5, 10, 15, 30};
            case "clock_wallpaper_dim": return new int[]{0, 25, 50, 75, 90};
            case "open_on_start_network_wait": return new int[]{0, 15, 30, 60, 180};
            default: return null;
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_launcher_settings);
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        config = Config.load(this);

        if (getResources().getBoolean(R.bool.rtl_menu_bar)) {
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        }

        sidebarList = findViewById(R.id.sidebarList);
        rightContainer = findViewById(R.id.rightContainer);
        rightScroll = findViewById(R.id.rightScroll);
        sectionTitle = findViewById(R.id.sectionTitle);
        sectionSubtitle = findViewById(R.id.sectionSubtitle);

        for (int i = 0; i < SECTIONS.length; i++) {
            TextView tab = new TextView(this);
            tab.setText(SECTIONS[i]);
            tab.setTextSize(16f);
            tab.setTextColor(0xFFFFFFFF);
            tab.setGravity(Gravity.CENTER_VERTICAL);
            tab.setPadding(dp(16), 0, dp(16), 0);
            tab.setBackgroundResource(R.drawable.settings_choice_bg);
            tab.setFocusable(true);
            tab.setClickable(true);
            tab.setSingleLine(true);
            tab.setEllipsize(TextUtils.TruncateAt.END);
            tab.setTag("tab:" + i);
            tab.setOnClickListener(this);
            tab.setOnFocusChangeListener(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
            lp.bottomMargin = dp(8);
            sidebarList.addView(tab, lp);
            sidebarTabs[i] = tab;
        }

        selectSection(0, false);
        sidebarTabs[0].requestFocus();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static String humanize(String key) {
        String s = key.replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private void selectSection(int idx, boolean animate) {
        if (idx == currentSection) return;
        currentSection = idx;
        for (int i = 0; i < sidebarTabs.length; i++) sidebarTabs[i].setSelected(i == idx);
        sectionTitle.setText(SECTIONS[idx]);
        sectionSubtitle.setText(SUBTITLES[idx]);
        rebuildSection();
        rightScroll.scrollTo(0, 0);
        if (animate) {
            rightContainer.setAlpha(0.35f);
            rightContainer.animate().alpha(1f).setDuration(120).start();
        }
    }

    private void rebuildSection() {
        rightContainer.removeAllViews();
        int firstId = sidebarTabs[currentSection].getId();
        if (currentSection == 0) {
            addSegmentedInt(getString(R.string.columns_label), "columns", COL_VALS, config.columns, null);
            addSegmentedInt(getString(R.string.rows_below_dock_label), Config.ROWS_BELOW_DOCK_KEY, ROW_VALS, config.rowsBelowDock, null);
            addSegmentedInt(getString(R.string.dock_opacity_label), Config.DOCK_OPACITY_KEY, DOCK_VALS, config.dockOpacity, "%");
            addKeyRows(SEC_LAYOUT_KEYS);
        } else if (currentSection == 1) {
            addActionRow(getString(R.string.theme_label), choices.getString("selected_theme", "Default"), "act:theme");
            String wpCur = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
            String wpDisp = "none".equals(wpCur) ? getString(R.string.wallpaper_none)
                    : wpCur != null ? new File(wpCur).getName() : getString(R.string.wallpaper_theme_default);
            addActionRow(getString(R.string.wallpaper_label), wpDisp, "act:wallpaper");
            addActionRow("Glow style", choices.getString(Config.GLOW_STYLE_KEY, config.glowStyle), "act:glow");
            addActionRow("Glass style", choices.getString(Config.GLASS_STYLE_KEY, config.glassStyle), "act:glass");
            addKeyRows(SEC_APPEAR_KEYS);
        } else if (currentSection == 2) {
            String[] clockLabels = {getString(R.string.clock_format_system), getString(R.string.clock_format_12), getString(R.string.clock_format_24)};
            addSegmentedStr(getString(R.string.dream_name), Config.CLOCK_FORMAT_KEY, CLOCK_VALS, clockLabels, config.clockFormat);
            addKeyRows(SEC_TOPBAR_KEYS);
        } else if (currentSection == 3) {
            if (config.launcherSettingsButton) addActionRow(getString(R.string.reorder), "Open", "act:reorder");
            addKeyRows(SEC_APPS_KEYS);
        } else if (currentSection == 4) {
            addActionRow(getString(R.string.live_tv_input_label), getLiveTvInputLabel(choices.getString(Config.LIVE_TV_INPUT_ID_KEY, config.liveTvInputId)), "act:livetv");
            addActionRow(getString(R.string.open_on_start_label), openOnStartLabel(), "act:openstart");
            addKeyRows(SEC_REMOTE_KEYS);
        } else if (currentSection == 5) {
            addActionRow(getString(R.string.follow_theme), hasOnTvChoices() ? "Active" : "Default", "act:reset");
            addActionRow("Clean config & restart launcher", "Reset all", "act:clean");
            addActionRow(getString(R.string.home_settings), "Open", "act:home");
            addActionRow(getString(R.string.tv_settings), "Open", "act:tvsettings");
        }
        if (firstId != View.NO_ID) {
            // Keep D-pad Left returning cleanly to the active sidebar tab.
        }
    }

    private void addKeyRows(String[] keys) {
        for (String key : keys) {
            int[] presets = presetsFor(key);
            if (presets != null) {
                addActionRow(humanize(key), String.valueOf(config.intOf(key)), "int:" + key);
            } else {
                boolean val = config.boolOf(key);
                if ("animations".equals(key)) val = config.animations;
                else if ("advanced_effects".equals(key)) val = config.animations && config.advancedEffects;
                addToggleRow(humanize(key), key, val);
            }
        }
    }

    private void addSegmentedInt(String label, String key, int[] vals, int current, String suffix) {
        String[] labels = new String[vals.length];
        String[] strVals = new String[vals.length];
        for (int i = 0; i < vals.length; i++) {
            strVals[i] = String.valueOf(vals[i]);
            labels[i] = suffix == null ? strVals[i] : strVals[i] + suffix;
        }
        addSegmentedStr(label, key, strVals, labels, String.valueOf(current));
    }

    private void addSegmentedStr(String label, String key, String[] vals, String[] labels, String current) {
        TextView hdr = new TextView(this);
        hdr.setText(label);
        hdr.setTextColor(0xFFD0D7E2);
        hdr.setTextSize(15f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = dp(8);
        rightContainer.addView(hdr, hlp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        List<TextView> pills = new ArrayList<>();
        for (int i = 0; i < vals.length; i++) {
            TextView pill = new TextView(this);
            pill.setText(labels[i]);
            pill.setTextColor(0xFFFFFFFF);
            pill.setTextSize(16f);
            pill.setGravity(Gravity.CENTER);
            pill.setBackgroundResource(R.drawable.settings_choice_bg);
            pill.setFocusable(true);
            pill.setClickable(true);
            pill.setSelected(vals[i].equals(current));
            pill.setTag(new Object[]{"seg", key, vals[i], pills});
            pill.setOnClickListener(this);
            pill.setOnFocusChangeListener(this);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(46), 1f);
            if (i < vals.length - 1) plp.setMarginEnd(dp(8));
            row.addView(pill, plp);
            pills.add(pill);
        }
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(16);
        rightContainer.addView(row, rlp);
    }

    private TextView buildRow(String title, String badgeText, boolean badgeActive, Object tag) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), 0, dp(16), 0);
        row.setBackgroundResource(R.drawable.settings_choice_bg);
        row.setFocusable(true);
        row.setClickable(true);
        row.setTag(tag);
        row.setOnClickListener(this);
        row.setOnFocusChangeListener(this);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(0xFFFFFFFF);
        tvTitle.setTextSize(17f);
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(tvTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(this);
        badge.setText(badgeText);
        badge.setTextSize(14f);
        badge.setTextColor(badgeActive ? 0xFFB9F0CB : 0xFF9AA4B2);
        badge.setPadding(dp(12), dp(4), dp(12), dp(4));
        badge.setBackgroundResource(R.drawable.settings_badge_bg);
        badge.setSelected(badgeActive);
        badge.setSingleLine(true);
        row.addView(badge);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        lp.bottomMargin = dp(10);
        rightContainer.addView(row, lp);
        return badge;
    }

    private void addToggleRow(String title, String key, boolean val) {
        TextView badge = buildRow(title, getString(val ? R.string.on : R.string.off), val, null);
        ((View) badge.getParent()).setTag(new Object[]{"tog", key, badge});
    }

    private void addActionRow(String title, String val, String actTag) {
        TextView badge = buildRow(title, val, false, null);
        ((View) badge.getParent()).setTag(new Object[]{actTag, badge});
    }

    @Override
    public void onFocusChange(View v, boolean hasFocus) {
        v.animate().scaleX(hasFocus ? 1.015f : 1f).scaleY(hasFocus ? 1.015f : 1f).setDuration(110).start();
        if (hasFocus && v.getTag() instanceof String) {
            String tag = (String) v.getTag();
            if (tag.startsWith("tab:")) selectSection(Integer.parseInt(tag.substring(4)), true);
        }
    }

    @Override
    public void onClick(View v) {
        Object raw = v.getTag();
        if (raw instanceof String && ((String) raw).startsWith("tab:")) {
            selectSection(Integer.parseInt(((String) raw).substring(4)), true);
            return;
        }
        if (!(raw instanceof Object[])) return;
        Object[] data = (Object[]) raw;
        String kind = (String) data[0];
        if ("seg".equals(kind)) {
            String key = (String) data[1];
            String val = (String) data[2];
            @SuppressWarnings("unchecked")
            List<TextView> pills = (List<TextView>) data[3];
            for (TextView p : pills) p.setSelected(p == v);
            if (Config.CLOCK_FORMAT_KEY.equals(key)) choices.edit().putString(key, val).apply();
            else choices.edit().putInt(key, Integer.parseInt(val)).apply();
            markChanged();
            return;
        }
        if ("tog".equals(kind)) {
            String key = (String) data[1];
            TextView badge = (TextView) data[2];
            if ("advanced_effects".equals(key) && !config.advancedEffects) {
                if (!config.animations) { toast(R.string.not_available); return; }
                activeIntBadge = badge;
                dialogMode = 7;
                new AlertDialog.Builder(this)
                        .setTitle(R.string.advanced_effects)
                        .setMessage(R.string.advanced_effects_warning)
                        .setPositiveButton(R.string.enable, this)
                        .setNegativeButton(android.R.string.cancel, null).show();
                return;
            }
            boolean next = !("animations".equals(key) ? config.animations : "advanced_effects".equals(key) ? config.advancedEffects : config.boolOf(key));
            SharedPreferences.Editor ed = choices.edit().putBoolean(key, next);
            if ("animations".equals(key) && !next) ed.putBoolean("advanced_effects", false);
            if ("boot_to_live_tv".equals(key)) clearBootSkip();
            ed.apply();
            updateBadge(badge, getString(next ? R.string.on : R.string.off), next);
            markChanged();
            if ("animations".equals(key) && !next) rebuildSection();
            return;
        }
        TextView badge = (TextView) data[1];
        if (kind.startsWith("int:")) {
            String key = kind.substring(4);
            int[] presets = presetsFor(key);
            if (presets == null) return;
            activeIntKey = key;
            activeIntPresets = presets;
            activeIntBadge = badge;
            String[] labels = new String[presets.length];
            int cur = config.intOf(key);
            int checked = 0;
            for (int i = 0; i < presets.length; i++) {
                labels[i] = String.valueOf(presets[i]);
                if (presets[i] == cur) checked = i;
            }
            dialogMode = 9;
            new AlertDialog.Builder(this).setTitle(humanize(key)).setSingleChoiceItems(labels, checked, this)
                    .setNegativeButton(android.R.string.cancel, null).show();
        } else if ("act:theme".equals(kind)) {
            activeIntBadge = badge;
            showDialog(R.string.theme_label, THEMES, indexOf(THEMES, choices.getString("selected_theme", "Default")), 1, THEMES);
        } else if ("act:wallpaper".equals(kind)) {
            activeIntBadge = badge;
            startActivityForResult(new Intent(this, WallpaperPickerActivity.class), REQ_PICK_WALLPAPER);
        } else if ("act:glow".equals(kind)) {
            activeIntBadge = badge;
            String[] styles = {Config.GLOW_RADIAL, Config.GLOW_HORIZON};
            showDialog(0, styles, indexOf(styles, choices.getString(Config.GLOW_STYLE_KEY, config.glowStyle)), 4, styles, "Glow style");
        } else if ("act:glass".equals(kind)) {
            activeIntBadge = badge;
            String[] styles = {Config.GLASS_DEFAULT, Config.GLASS_RIM, Config.GLASS_HALO};
            showDialog(0, styles, indexOf(styles, choices.getString(Config.GLASS_STYLE_KEY, config.glassStyle)), 5, styles, "Glass style");
        } else if ("act:reorder".equals(kind)) {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_REORDER, true));
            finish();
        } else if ("act:livetv".equals(kind)) {
            activeIntBadge = badge;
            showLiveTvInputPicker();
        } else if ("act:openstart".equals(kind)) {
            activeIntBadge = badge;
            showOpenOnStartPicker();
        } else if ("act:reset".equals(kind)) {
            if (!hasOnTvChoices()) return;
            choices.edit().clear().commit();
            markChanged();
            updateBadge(badge, "Default", false);
            toast(R.string.follow_theme);
        } else if ("act:clean".equals(kind)) {
            dialogMode = 10;
            new AlertDialog.Builder(this)
                    .setTitle("Reset all")
                    .setMessage("Clear all settings and custom wallpapers?")
                    .setPositiveButton(android.R.string.ok, this)
                    .setNegativeButton(android.R.string.cancel, null).show();
        } else if ("act:home".equals(kind)) {
            open(new Intent(this, HomeSettingsActivity.class));
        } else if ("act:tvsettings".equals(kind)) {
            open(SystemSettings.intent(this, Settings.ACTION_SETTINGS));
        }
    }

    private void updateBadge(TextView badge, String text, boolean active) {
        if (badge == null) return;
        badge.setText(text);
        badge.setSelected(active);
        badge.setTextColor(active ? 0xFFB9F0CB : 0xFF9AA4B2);
    }

    private void markChanged() {
        config = Config.load(this);
        setResult(RESULT_OK);
        choices.edit().putLong(Config.SETTINGS_REVISION_KEY,
                choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    private void showDialog(int titleRes, String[] items, int checked, int mode, String[] values) {
        showDialog(titleRes, items, checked, mode, values, null);
    }

    private void showDialog(int titleRes, String[] items, int checked, int mode, String[] values, String title) {
        dialogMode = mode;
        dialogValues = values;
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setSingleChoiceItems(items, checked, this)
                .setNegativeButton(android.R.string.cancel, null);
        if (title != null) b.setTitle(title);
        else b.setTitle(titleRes);
        b.show();
    }

    @Override
    public void onClick(DialogInterface dialog, int which) {
        dialog.dismiss();
        if (dialogMode == 1) {
            String name = THEMES[which];
            choices.edit().putString("selected_theme", name).apply();
            File dir = Config.dir(this);
            if (dir != null) {
                File conf = new File(dir, Config.FILE_NAME);
                if (which == 0) conf.delete();
                else {
                    try (FileOutputStream out = new FileOutputStream(conf)) {
                        out.write(THEME_JSONS[which].getBytes(StandardCharsets.UTF_8));
                    } catch (IOException ignored) {}
                }
            }
            updateBadge(activeIntBadge, name, false);
            toast(R.string.theme_applied);
        } else if (dialogMode == 2) {
            String id = dialogValues[which];
            if (id.isEmpty()) choices.edit().remove(Config.LIVE_TV_INPUT_ID_KEY).apply();
            else choices.edit().putString(Config.LIVE_TV_INPUT_ID_KEY, id).putBoolean(Config.BOOT_TO_LIVE_TV_KEY, true).apply();
            clearBootSkip();
            updateBadge(activeIntBadge, getLiveTvInputLabel(id), false);
            if (!id.isEmpty()) {
                markChanged();
                rebuildSection();
                return;
            }
        } else if (dialogMode == 3) {
            if (which == 0) choices.edit().remove(OpenOnStart.KEY).apply();
            else {
                OpenOnStart.skipThisBoot(this);
                choices.edit().putString(OpenOnStart.KEY, dialogValues[which]).apply();
            }
            updateBadge(activeIntBadge, openOnStartLabel(), false);
            return;
        } else if (dialogMode == 4 || dialogMode == 5) {
            String key = dialogMode == 4 ? Config.GLOW_STYLE_KEY : Config.GLASS_STYLE_KEY;
            choices.edit().putString(key, dialogValues[which]).apply();
            updateBadge(activeIntBadge, dialogValues[which], false);
        } else if (dialogMode == 7) {
            choices.edit().putBoolean("advanced_effects", true).apply();
            updateBadge(activeIntBadge, getString(R.string.on), true);
        } else if (dialogMode == 9) {
            int v = activeIntPresets[which];
            choices.edit().putInt(activeIntKey, v).apply();
            updateBadge(activeIntBadge, String.valueOf(v), false);
        } else if (dialogMode == 10) {
            choices.edit().clear().commit();
            getSharedPreferences(OpenOnStart.BOOT_PREFS, MODE_PRIVATE).edit().clear().commit();
            File dir = Config.dir(this);
            if (dir != null) {
                File[] wp = new File(dir, "wallpapers").listFiles();
                if (wp != null) for (File f : wp) f.delete();
                new File(dir, "wallpapers").delete();
                new File(dir, Config.FILE_NAME).delete();
                new File(dir, "theme_revision").delete();
                new File(dir, Config.WALLPAPER_NAME).delete();
                new File(dir, "custom_wallpaper.jpg").delete();
            }
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finishAffinity();
            return;
        }
        markChanged();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_WALLPAPER && resultCode == RESULT_OK) {
            String wpCur = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
            String wpDisp = WallpaperRotation.CHOICE_NONE.equals(wpCur) ? getString(R.string.wallpaper_none)
                    : wpCur != null ? new File(wpCur).getName() : getString(R.string.wallpaper_theme_default);
            updateBadge(activeIntBadge, wpDisp, false);
            markChanged();
        }
    }

    private void showLiveTvInputPicker() {
        TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        List<String[]> inputList = new ArrayList<>();
        inputList.add(new String[]{getString(R.string.live_tv_input_default), ""});
        if (tim != null) {
            for (TvInputInfo info : tim.getTvInputList()) {
                if (info.isPassthroughInput()) {
                    CharSequence label = info.loadLabel(this);
                    inputList.add(new String[]{label != null ? label.toString() : info.getId(), info.getId()});
                }
            }
        }
        String[] labels = new String[inputList.size()];
        String[] values = new String[inputList.size()];
        String cur = choices.getString(Config.LIVE_TV_INPUT_ID_KEY, config.liveTvInputId);
        int checked = 0;
        for (int i = 0; i < inputList.size(); i++) {
            labels[i] = inputList.get(i)[0];
            values[i] = inputList.get(i)[1];
            if (values[i].equals(cur)) checked = i;
        }
        showDialog(R.string.live_tv_input_label, labels, checked, 2, values);
    }

    private String getLiveTvInputLabel(String id) {
        if (id == null || id.isEmpty()) return getString(R.string.live_tv_input_default);
        TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (tim != null) {
            try {
                TvInputInfo info = tim.getTvInputInfo(id);
                if (info != null && info.loadLabel(this) != null) return info.loadLabel(this).toString();
            } catch (Exception ignored) {}
        }
        int slash = id.lastIndexOf('/');
        return slash >= 0 ? id.substring(slash + 1) : id;
    }

    private void showOpenOnStartPicker() {
        PackageManager pm = getPackageManager();
        List<String[]> apps = new ArrayList<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(tv, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean seen = false;
            for (String[] a : apps) seen |= a[1].equals(pkg);
            if (!seen) apps.add(new String[]{r.loadLabel(pm).toString(), pkg});
        }
        String[] labels = new String[apps.size() + 1];
        String[] pkgs = new String[apps.size() + 1];
        labels[0] = getString(R.string.off);
        String current = choices.getString(OpenOnStart.KEY, "");
        int checked = 0;
        for (int i = 0; i < apps.size(); i++) {
            labels[i + 1] = apps.get(i)[0];
            pkgs[i + 1] = apps.get(i)[1];
            if (pkgs[i + 1].equals(current)) checked = i + 1;
        }
        showDialog(R.string.open_on_start_label, labels, checked, 3, pkgs);
    }

    private String openOnStartLabel() {
        String pkg = choices.getString(OpenOnStart.KEY, "");
        if (pkg.isEmpty()) return getString(R.string.off);
        try {
            return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private void clearBootSkip() {
        getSharedPreferences(OpenOnStart.BOOT_PREFS, MODE_PRIVATE).edit().remove(OpenOnStart.BOOT_KEY).apply();
    }

    private static int indexOf(String[] arr, String target) {
        for (int i = 0; i < arr.length; i++) {
            if (arr[i].equalsIgnoreCase(target)) return i;
        }
        return 0;
    }

    private boolean hasOnTvChoices() {
        int sz = choices.getAll().size();
        return sz > 1 || (sz == 1 && !choices.contains(Config.SETTINGS_REVISION_KEY));
    }

    private void toast(int res) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show();
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }
}
