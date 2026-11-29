package com.gathin.tvhome;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** TV-remote-friendly native wallpaper file manager with live preview. */
public final class WallpaperPickerActivity extends Activity
        implements View.OnClickListener, View.OnFocusChangeListener {

    private static final int REQ_STORAGE = 2001;
    private static final int K_PERM = 0, K_DEF = 1, K_NONE = 2, K_UP = 3, K_DIR = 4, K_IMG = 5, K_CLEAR = 6;
    private static final java.util.Comparator<File> BY_NAME = (a, b) -> a.getName().compareToIgnoreCase(b.getName());

    private SharedPreferences choices;
    private LinearLayout listBox;
    private ScrollView listScroll;
    private TextView pathSubtitle, previewPlaceholder, previewTitle, previewMeta;
    private ImageView previewImage;

    private File currentDir, rootDir;
    private Bitmap previewBitmap;
    private int previewSeq;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(0xFF0B0E14);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setPadding(dp(48), dp(32), dp(48), dp(32));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setPadding(0, 0, dp(24), 0);

        TextView header = new TextView(this);
        header.setText(R.string.wallpaper_label);
        header.setTextColor(0xFFFFFFFF);
        header.setTextSize(26f);
        left.addView(header);

        pathSubtitle = new TextView(this);
        pathSubtitle.setTextColor(0xFF9AA4B2);
        pathSubtitle.setTextSize(13f);
        pathSubtitle.setSingleLine(true);
        pathSubtitle.setEllipsize(TextUtils.TruncateAt.START);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(16);
        left.addView(pathSubtitle, subLp);

        listScroll = new ScrollView(this);
        listScroll.setPadding(dp(4), dp(4), dp(4), dp(4));
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listScroll.addView(listBox);
        left.addView(listScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(left, new LinearLayout.LayoutParams(dp(380), -1));

        View div = new View(this);
        div.setBackgroundColor(0x1AFFFFFF);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(dp(1), -1);
        divLp.setMarginEnd(dp(28));
        root.addView(div, divLp);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundResource(R.drawable.glass_panel);
        previewImage = new ImageView(this);
        previewImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(previewImage, new FrameLayout.LayoutParams(-1, -1));

        previewPlaceholder = new TextView(this);
        previewPlaceholder.setGravity(Gravity.CENTER);
        previewPlaceholder.setPadding(dp(24), dp(24), dp(24), dp(24));
        previewPlaceholder.setTextColor(0xFF9AA4B2);
        previewPlaceholder.setTextSize(16f);
        frame.addView(previewPlaceholder, new FrameLayout.LayoutParams(-1, -1));
        right.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1f));

        previewTitle = new TextView(this);
        previewTitle.setTextColor(0xFFFFFFFF);
        previewTitle.setTextSize(18f);
        previewTitle.setSingleLine(true);
        previewTitle.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(-1, -2);
        tLp.topMargin = dp(16);
        right.addView(previewTitle, tLp);

        previewMeta = new TextView(this);
        previewMeta.setTextColor(0xFF9AA4B2);
        previewMeta.setTextSize(13f);
        previewMeta.setSingleLine(true);
        previewMeta.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(-1, -2);
        mLp.topMargin = dp(2);
        right.addView(previewMeta, mLp);
        root.addView(right, new LinearLayout.LayoutParams(0, -1, 1f));
        setContentView(root);

        if (getResources().getBoolean(R.bool.rtl_menu_bar)) {
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        }
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        loadDirectory(null);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        clearPreviewBitmap();
    }

    @Override
    public void onBackPressed() {
        if (currentDir != null) {
            loadDirectory(currentDir.equals(rootDir) ? null : currentDir.getParentFile());
        } else {
            super.onBackPressed();
        }
    }

    private static String storagePerm() {
        return Build.VERSION.SDK_INT >= 33
                ? "android.permission.READ_MEDIA_IMAGES" : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_STORAGE) loadDirectory(currentDir);
    }

    private void loadDirectory(File dir) {
        currentDir = dir;
        listBox.removeAllViews();
        listScroll.scrollTo(0, 0);
        String activePath = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        File appDir = Config.dir(this);

        if (dir == null) {
            pathSubtitle.setText("Quick access");
            if (checkSelfPermission(storagePerm()) != PackageManager.PERMISSION_GRANTED) {
                addRow(K_PERM, getString(R.string.wallpaper_grant_storage), "Permission", null);
            }
            addRow(K_DEF, getString(R.string.wallpaper_theme_default), activePath == null ? "Active" : "", null);
            addRow(K_NONE, getString(R.string.wallpaper_none),
                    WallpaperRotation.CHOICE_NONE.equals(activePath) ? "Active" : "", null);
            if (appDir != null) {
                File saved = new File(appDir, "wallpapers");
                if (saved.isDirectory() && !WallpaperRotation.images(saved).isEmpty()) {
                    addRow(K_DIR, "Saved wallpapers", "DIR", saved);
                }
                File single = new File(appDir, Config.WALLPAPER_NAME);
                if (single.isFile()) {
                    addRow(K_IMG, "Theme wallpaper",
                            single.getAbsolutePath().equals(activePath) ? "Active" : formatSize(single.length()), single);
                }
            }
            String[] rootNames = {"Downloads", "Pictures", "DCIM", "Storage"};
            File[] rootDirs = {new File("/sdcard/Download"), new File("/sdcard/Pictures"),
                    new File("/sdcard/DCIM"), Environment.getExternalStorageDirectory()};
            for (int i = 0; i < rootDirs.length; i++) {
                if (rootDirs[i] != null && rootDirs[i].isDirectory() && rootDirs[i].canRead()) {
                    addRow(K_DIR, rootNames[i], "DIR", rootDirs[i]);
                }
            }
            File[] vols = new File("/storage").listFiles();
            if (vols != null) {
                Arrays.sort(vols, BY_NAME);
                for (File v : vols) {
                    String n = v.getName();
                    if (!"emulated".equals(n) && !"self".equals(n) && v.isDirectory() && v.canRead()) {
                        addRow(K_DIR, "USB: " + n, "DIR", v);
                    }
                }
            }
            if (appDir != null && !getCustomWallpapers(new File(appDir, "wallpapers")).isEmpty()) {
                addRow(K_CLEAR, getString(R.string.wallpaper_clear_all), "", null);
            }
        } else {
            pathSubtitle.setText(dir.getAbsolutePath());
            addRow(K_UP, "..  Parent folder", "", null);
            File[] raw = dir.listFiles();
            if (raw != null) {
                List<File> dirs = new ArrayList<>();
                for (File f : raw) {
                    if (!f.getName().startsWith(".") && f.isDirectory() && f.canRead()) dirs.add(f);
                }
                dirs.sort(BY_NAME);
                for (File d : dirs) addRow(K_DIR, d.getName(), "DIR", d);
            }
            for (File img : WallpaperRotation.images(dir)) {
                boolean active = img.getAbsolutePath().equals(activePath);
                addRow(K_IMG, img.getName(), active ? "Active" : formatSize(img.length()), img);
            }
        }

        if (listBox.getChildCount() > 0) {
            listBox.getChildAt(0).requestFocus();
        }
    }

    private void addRow(int kind, String title, String badgeText, File file) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), 0, dp(14), 0);
        row.setBackgroundResource(R.drawable.settings_choice_bg);
        row.setFocusable(true);
        row.setClickable(true);
        row.setTag(new Object[]{kind, title, file});
        row.setOnClickListener(this);
        row.setOnFocusChangeListener(this);

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(0xFFFFFFFF);
        tv.setTextSize(16f);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(0, 0, dp(10), 0);
        row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));

        if (badgeText != null && !badgeText.isEmpty()) {
            TextView badge = new TextView(this);
            badge.setText(badgeText);
            badge.setBackgroundResource(R.drawable.settings_badge_bg);
            badge.setPadding(dp(10), dp(3), dp(10), dp(3));
            badge.setSingleLine(true);
            badge.setTextSize(12f);
            boolean active = "Active".equals(badgeText);
            badge.setSelected(active);
            badge.setTextColor(active ? 0xFFB9F0CB : 0xFF9AA4B2);
            row.addView(badge);
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.bottomMargin = dp(8);
        listBox.addView(row, lp);
    }

    @Override
    public void onFocusChange(View v, boolean hasFocus) {
        if (hasFocus && v.getTag() instanceof Object[]) {
            Object[] d = (Object[]) v.getTag();
            showPreview((int) d[0], (String) d[1], (File) d[2]);
        }
    }

    @Override
    public void onClick(View v) {
        if (!(v.getTag() instanceof Object[])) return;
        Object[] d = (Object[]) v.getTag();
        onRowClick((int) d[0], (File) d[2]);
    }

    private void showPreview(int kind, String title, File file) {
        int seq = ++previewSeq;
        previewTitle.setText(title);
        if (kind == K_IMG && file != null) {
            previewMeta.setText(formatSize(file.length()));
            previewPlaceholder.setVisibility(View.VISIBLE);
            previewPlaceholder.setText("Loading…");
            decodePreviewAsync(file, seq);
            return;
        }
        clearPreviewBitmap();
        previewPlaceholder.setVisibility(View.VISIBLE);
        if (kind == K_DEF) {
            File appDir = Config.dir(this);
            File themeWp = appDir != null ? new File(appDir, Config.WALLPAPER_NAME) : null;
            if (themeWp != null && themeWp.isFile()) {
                previewMeta.setText(title);
                decodePreviewAsync(themeWp, seq);
            } else {
                previewMeta.setText(title);
                previewPlaceholder.setText(title);
            }
        } else if (kind == K_DIR && file != null) {
            File[] c = file.listFiles();
            previewMeta.setText(file.getAbsolutePath());
            previewPlaceholder.setText((c == null ? 0 : c.length) + " items");
        } else {
            previewMeta.setText(kind == K_PERM ? "Browse local and USB images" : title);
            previewPlaceholder.setText(title);
        }
    }

    private void decodePreviewAsync(File file, int seq) {
        new Thread(() -> {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            int w = opts.outWidth, h = opts.outHeight;
            Bitmap bmp = null;
            if (w > 0 && h > 0) {
                opts.inJustDecodeBounds = false;
                opts.inSampleSize = WallpaperSize.sampleSize(w, h, 960, 540);
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                bmp = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            }
            Bitmap result = bmp;
            runOnUiThread(() -> {
                if (seq != previewSeq || isFinishing()) {
                    if (result != null) result.recycle();
                    return;
                }
                if (result == null) {
                    clearPreviewBitmap();
                    previewPlaceholder.setVisibility(View.VISIBLE);
                    previewPlaceholder.setText("Cannot preview");
                    return;
                }
                Bitmap old = previewBitmap;
                previewBitmap = result;
                previewImage.setImageBitmap(result);
                previewPlaceholder.setVisibility(View.GONE);
                previewMeta.setText(w + " × " + h + " • " + formatSize(file.length()));
                if (old != null && old != result) old.recycle();
            });
        }).start();
    }

    private void clearPreviewBitmap() {
        previewImage.setImageDrawable(null);
        if (previewBitmap != null) {
            previewBitmap.recycle();
            previewBitmap = null;
        }
    }

    private void onRowClick(int kind, File file) {
        if (kind == K_PERM) {
            requestPermissions(new String[]{storagePerm()}, REQ_STORAGE);
        } else if (kind == K_DEF) {
            choices.edit().remove(Config.WALLPAPER_CHOICE_KEY).apply();
            finishWithSuccess(R.string.wallpaper_theme_default);
        } else if (kind == K_NONE) {
            choices.edit().putString(Config.WALLPAPER_CHOICE_KEY, WallpaperRotation.CHOICE_NONE).apply();
            finishWithSuccess(R.string.wallpaper_applied);
        } else if (kind == K_UP) {
            loadDirectory(currentDir != null && !currentDir.equals(rootDir) ? currentDir.getParentFile() : null);
        } else if (kind == K_DIR && file != null) {
            if (currentDir == null) rootDir = file;
            loadDirectory(file);
        } else if (kind == K_IMG && file != null) {
            File appDir = Config.dir(this);
            if (appDir != null && file.getAbsolutePath().startsWith(appDir.getAbsolutePath())) {
                choices.edit().putString(Config.WALLPAPER_CHOICE_KEY, file.getAbsolutePath()).apply();
                finishWithSuccess(R.string.wallpaper_applied);
                return;
            }
            copyAndApply(file);
        } else if (kind == K_CLEAR) {
            File dir = Config.dir(this);
            if (dir != null) {
                File[] files = new File(dir, "wallpapers").listFiles();
                if (files != null) for (File f : files) f.delete();
                new File(dir, "custom_wallpaper.jpg").delete();
            }
            choices.edit().remove(Config.WALLPAPER_CHOICE_KEY).remove("wallpaper_counter")
                    .putLong(Config.SETTINGS_REVISION_KEY, choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
            setResult(RESULT_OK);
            Toast.makeText(this, R.string.wallpaper_clear_all, Toast.LENGTH_SHORT).show();
            loadDirectory(null);
        }
    }

    private void copyAndApply(File source) {
        File dir = Config.dir(this);
        if (dir == null) return;
        File wallDir = new File(dir, "wallpapers");
        wallDir.mkdirs();
        int count = choices.getInt("wallpaper_counter", 0) + 1;
        File dest = new File(wallDir, "wallpaper_" + count + ".jpg");
        try (InputStream in = new FileInputStream(source);
             FileOutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } catch (IOException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
            return;
        }
        List<File> list = getCustomWallpapers(wallDir);
        while (list.size() > 5) {
            File oldest = list.get(0);
            for (File f : list) if (f.lastModified() < oldest.lastModified()) oldest = f;
            oldest.delete();
            list.remove(oldest);
        }
        new File(dir, "custom_wallpaper.jpg").delete();
        choices.edit().putInt("wallpaper_counter", count)
                .putString(Config.WALLPAPER_CHOICE_KEY, dest.getAbsolutePath()).apply();
        finishWithSuccess(R.string.wallpaper_applied);
    }

    private void finishWithSuccess(int toastRes) {
        choices.edit().putLong(Config.SETTINGS_REVISION_KEY,
                choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
        Toast.makeText(this, toastRes, Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }

    private static List<File> getCustomWallpapers(File wallDir) {
        List<File> list = new ArrayList<>();
        File[] files = wallDir == null ? null : wallDir.listFiles();
        if (files != null) for (File f : files) if (f.isFile() && f.getName().startsWith("wallpaper_")) list.add(f);
        return list;
    }

    private static String formatSize(long bytes) {
        if (bytes >= 1048576) {
            long tenths = bytes * 10 / 1048576;
            return (tenths / 10) + "." + (tenths % 10) + " MB";
        }
        return Math.max(1, bytes / 1024) + " KB";
    }
}
