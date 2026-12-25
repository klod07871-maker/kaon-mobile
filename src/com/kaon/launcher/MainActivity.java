package com.kaon.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;

public class MainActivity extends Activity {
    static final int BG = 0xFF0E1014, CARD = 0xE61A1E27, LINE = 0xFF303644,
            TEXT = 0xFFF2F3F5, MUTED = 0xFF8A92A3, ACCENT = 0xFF3D7BFF, OK = 0xFF35C27A, BAD = 0xFFE5534B;

    private SharedPreferences prefs;
    private FrameLayout root;
    private View overlay;
    private boolean onServers;
    private volatile boolean fetched;
    private TextView updateText, updateInfo;
    private ProgressBar updateBar;
    private Button updateButton;
    /** Общий список серверов для всех игроков. */
    private static final String SERVERS_URL =
            "https://raw.githubusercontent.com/klod07871-maker/kaon-mobile/main/servers.json";
    private boolean loading;
    private int screen;
    private final android.os.Handler timer = new android.os.Handler();
    private EditText first, last, search;
    private LinearLayout grid;
    private TextView chipName, chipState;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        setContentView(root);
        loadRemote();
        showIntro();
    }

    @Override protected void onDestroy() {
        timer.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (loading) super.onBackPressed();
        else if (overlay != null) closeForm();
        else if (onServers) showMain();
        else super.onBackPressed();
    }

    // ---------- главный экран ----------

    private void showMain() {
        hideKeyboard();
        onServers = false;
        loading = false;
        screen++;
        overlay = null;
        root.removeAllViews();
        addBackground();

        TextView logo = label("KAON MOBILE", 22, TEXT, true);
        logo.setLetterSpacing(0.3f);
        place(logo, -2, -2, Gravity.TOP | Gravity.LEFT);

        PlaneButton channel = new PlaneButton(this);
        channel.setContentDescription("Telegram-канал");
        channel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            openChannel();
        } });
        LinearLayout icons = box(LinearLayout.HORIZONTAL);
        Icon news = new Icon(this, true);
        news.setContentDescription("Новости");
        news.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            saveNick(false);
            showNews();
        } });
        Icon gear = new Icon(this, false);
        gear.setContentDescription("Настройки");
        gear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            saveNick(false);
            showSettings();
        } });
        icons.addView(news, new LinearLayout.LayoutParams(dp(40), dp(40)));
        icons.addView(gear, size(dp(40), dp(40), 4, 0));
        icons.addView(channel, size(dp(40), dp(40), 4, 0));
        place(icons, -2, -2, Gravity.TOP | Gravity.RIGHT);

        String[] nick = prefs.getString("nick", "").split("_", 2);
        LinearLayout fields = box(LinearLayout.VERTICAL);
        first = field("Имя", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, 20);
        last = field("Фамилия", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, 20);
        first.setText(nick[0]);
        last.setText(nick.length > 1 ? nick[1] : "");
        fields.addView(first, new LinearLayout.LayoutParams(-1, dp(48)));
        fields.addView(last, size(-1, dp(48), 0, 10));
        place(fields, dp(250), -2, Gravity.CENTER_VERTICAL | Gravity.LEFT);

        LinearLayout chip = box(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        final Emblem emblem = new Emblem(this);
        chip.addView(emblem, size(dp(44), dp(44), 0, 0));
        LinearLayout info = box(LinearLayout.VERTICAL);
        info.setPadding(dp(10), 0, 0, 0);
        chipState = label("Сервер", 12, MUTED, false);
        chipName = label("Не выбран", 18, TEXT, true);
        chipName.setSingleLine();
        chipName.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(chipState);
        info.addView(chipName);
        chip.addView(info, new LinearLayout.LayoutParams(dp(170), -2));
        Button change = button("⇄", CARD);
        change.setTextSize(20);
        change.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            saveNick(false);
            showServers();
        } });
        chip.addView(change, size(dp(48), dp(48), 10, 0));
        place(chip, -2, -2, Gravity.BOTTOM | Gravity.LEFT);

        Button play = button("ИГРАТЬ", 0xF23A3F4A);
        play.setTextColor(ACCENT);
        play.setTextSize(17);
        play.setTypeface(Typeface.DEFAULT_BOLD);
        play.setLetterSpacing(0.1f);
        play.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { play(); } });
        place(play, dp(150), dp(50), Gravity.BOTTOM | Gravity.RIGHT);

        JSONObject cur = current();
        if (cur != null) {
            chipName.setText(cur.optString("name"));
            emblem.setName(cur.optString("name"));
            status(cur, chipState);
        }
    }

    private boolean saveNick(boolean strict) {
        String f = first.getText().toString().trim(), l = last.getText().toString().trim();
        String nick = l.isEmpty() ? f : f + "_" + l;
        if (strict) {
            if (!f.matches("[A-Za-z]{2,}")) { first.setError("Латинские буквы, минимум 2"); return false; }
            if (!l.matches("[A-Za-z]{2,}")) { last.setError("Латинские буквы, минимум 2"); return false; }
            if (nick.length() > 24) { last.setError("Имя и фамилия слишком длинные"); return false; }
        }
        prefs.edit().putString("nick", nick).apply();
        return true;
    }

    private void play() {
        if (!saveNick(true)) return;
        hideKeyboard();
        JSONObject cur = current();
        if (cur == null) { showServers(); toast("Сначала выбери сервер"); return; }
        status(cur, chipState);
        toast("Игровой клиент пока не подключён: проверяю только сервер");
    }

    // ---------- заставка и загрузка ----------

    /** Темнота, из неё проявляется название и растворяется в тумане. */
    private void showIntro() {
        loading = true;
        root.removeAllViews();
        root.setBackgroundColor(0xFF000000);
        final View dark = new View(this);
        dark.setBackgroundColor(0xFF0A0B0F);
        dark.setAlpha(0);
        root.addView(dark, new FrameLayout.LayoutParams(-1, -1));

        final LinearLayout name = box(LinearLayout.VERTICAL);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView a = label("KAON", 58, ACCENT, true), b = label("MOBILE", 30, ACCENT, true);
        a.setLetterSpacing(0.18f);
        b.setLetterSpacing(0.42f);
        a.setShadowLayer(dp(14), 0, 0, 0x883D7BFF);
        name.addView(a, new LinearLayout.LayoutParams(-2, -2));
        name.addView(b, new LinearLayout.LayoutParams(-2, -2));
        name.setAlpha(0);
        root.addView(name, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        final View fog = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setGradientRadius(dp(320));
        g.setColors(new int[]{0xCC8C96AD, 0x00000000});
        fog.setBackground(g);
        fog.setAlpha(0);
        root.addView(fog, new FrameLayout.LayoutParams(-1, -1));

        dark.animate().alpha(1).setStartDelay(300).setDuration(700);
        name.animate().alpha(1).setStartDelay(1100).setDuration(1100);
        timer.postDelayed(new Runnable() { public void run() {
            name.animate().alpha(0).scaleX(1.18f).scaleY(1.18f).setStartDelay(0).setDuration(1200);
            fog.animate().alpha(1).setDuration(600).withEndAction(new Runnable() { public void run() {
                fog.animate().alpha(0).setDuration(600);
            } });
        } }, 3600);
        timer.postDelayed(new Runnable() { public void run() { route(0); } }, 5000);
    }

    /** Полоска идёт до 75%, стоит 3 секунды, доходит до 100% и ждёт ещё 3 секунды. */
    private void showLoading() {
        root.removeAllViews();
        root.setBackgroundColor(BG);
        addBackground();
        LinearLayout box = box(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        final TextView text = label("Загрузка... 0%", 16, TEXT, false);
        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(TEXT));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x66FFFFFF));
        box.addView(text, new LinearLayout.LayoutParams(-2, -2));
        box.addView(bar, size(dp(360), dp(12), 0, 8));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = dp(28);
        root.addView(box, p);

        progress(bar, text, 0, 750, 2200);
        timer.postDelayed(new Runnable() { public void run() { progress(bar, text, 750, 1000, 900); } }, 2200 + 3000);
        timer.postDelayed(new Runnable() { public void run() { showMain(); } }, 2200 + 3000 + 900 + 3000);
    }

    private void progress(final ProgressBar bar, final TextView text, int from, int to, int ms) {
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofInt(from, to);
        a.setDuration(ms);
        a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator v) {
                int x = (Integer) v.getAnimatedValue();
                bar.setProgress(x);
                text.setText("Загрузка... " + x / 10 + "%");
            }
        });
        a.start();
    }

    private void addBackground() {
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.bg);
        back.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(back, new FrameLayout.LayoutParams(-1, -1));
    }

    // ---------- новости и настройки ----------

    /** Открывает отдельную страницу с заголовком и кнопкой «назад», возвращает место для содержимого. */
    private LinearLayout page(String heading) {
        hideKeyboard();
        onServers = true; // «назад» ведёт на главную
        screen++;
        overlay = null;
        root.removeAllViews();
        LinearLayout page = box(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(16), dp(24), 0);
        LinearLayout bar = box(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        Button back = button("‹", CARD);
        back.setTextSize(24);
        back.setPadding(0, 0, 0, 0);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showMain(); } });
        bar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView t = label(heading, 20, TEXT, true);
        t.setPadding(dp(14), 0, 0, 0);
        bar.addView(t);
        page.addView(bar);
        LinearLayout content = box(LinearLayout.VERTICAL);
        content.setPadding(0, 0, 0, dp(16));
        ScrollView sv = new ScrollView(this);
        sv.addView(content);
        page.addView(sv, size(-1, -1, 0, 14));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));
        return content;
    }

    private void openChannel() {
        try {
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://t.me/kaonmobile")));
        } catch (android.content.ActivityNotFoundException e) { toast("Нечем открыть ссылку"); }
    }

    private void showSettings() {
        LinearLayout c = page("Настройки");
        Button channel = button("Наш Telegram-канал", CARD);
        channel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openChannel(); } });
        c.addView(channel, new LinearLayout.LayoutParams(-1, dp(50)));
        Button clear = button("Очистить ник и список серверов", CARD);
        clear.setTextColor(BAD);
        clear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            new android.app.AlertDialog.Builder(MainActivity.this, android.R.style.Theme_Material_Dialog_Alert)
                .setMessage("Удалить ник и все серверы?")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Удалить", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        prefs.edit().clear().apply();
                        toast("Данные очищены");
                    }
                }).show();
        } });
        c.addView(clear, size(-1, dp(50), 0, 10));
        c.addView(label("Kaon Mobile, версия 12.0", 12, MUTED, false), size(-2, -2, 0, 16));
    }

    private void showNews() {
        final LinearLayout c = page("Новости");
        final int mine = screen;
        c.addView(label("Загружаю посты из канала…", 14, MUTED, false));
        new Thread(new Runnable() { public void run() {
            final java.util.List<String[]> posts = new java.util.ArrayList<String[]>();
            boolean ok = true;
            try {
                HttpURLConnection h = (HttpURLConnection) new URL("https://t.me/s/kaonmobile").openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                java.io.InputStream in = h.getInputStream();
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0 && out.size() < 2000000; ) out.write(buf, 0, n);
                in.close();
                String html = out.toString("UTF-8");
                java.util.regex.Pattern body = java.util.regex.Pattern.compile(
                        "class=\"tgme_widget_message_text js-message_text[^>]*>(.*?)</div>", java.util.regex.Pattern.DOTALL);
                java.util.regex.Pattern date = java.util.regex.Pattern.compile("datetime=\"(\\d{4})-(\\d\\d)-(\\d\\d)");
                for (String part : html.split("tgme_widget_message_wrap")) {
                    java.util.regex.Matcher t = body.matcher(part), d = date.matcher(part);
                    if (!t.find()) continue;
                    String when = d.find() ? d.group(3) + "." + d.group(2) + "." + d.group(1) : "";
                    posts.add(0, new String[]{when, t.group(1)});
                }
            } catch (Exception e) { ok = false; }
            final boolean loaded = ok;
            runOnUiThread(new Runnable() { public void run() {
                if (mine != screen) return;
                c.removeAllViews();
                for (String[] post : posts) {
                    LinearLayout card = box(LinearLayout.VERTICAL);
                    card.setBackground(shape(CARD, LINE));
                    card.setPadding(dp(14), dp(12), dp(14), dp(12));
                    card.addView(label(post[0], 12, ACCENT, true));
                    TextView text = label("", 14, TEXT, false);
                    text.setText(Html.fromHtml(post[1]).toString().trim());
                    card.addView(text, size(-1, -2, 0, 6));
                    c.addView(card, size(-1, -2, 0, c.getChildCount() == 0 ? 0 : 10));
                }
                if (posts.isEmpty()) c.addView(label(loaded ? "Постов с текстом пока не видно."
                        : "Не удалось загрузить. Проверь интернет.", 14, MUTED, false));
                Button open = button("Открыть канал", CARD);
                open.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openChannel(); } });
                c.addView(open, size(-1, dp(48), 0, 12));
            } });
        } }).start();
    }

    // ---------- экран серверов ----------

    private void showServers() {
        hideKeyboard();
        onServers = true;
        screen++;
        overlay = null;
        root.removeAllViews();
        LinearLayout page = box(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(16), dp(24), 0);

        LinearLayout bar = box(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        Button back = button("‹", CARD);
        back.setTextSize(24);
        back.setPadding(0, 0, 0, 0);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showMain(); } });
        bar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView t = label("Выбор сервера", 20, TEXT, true);
        t.setPadding(dp(14), 0, 0, 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        search = field("Поиск", InputType.TYPE_CLASS_TEXT, 60);
        bar.addView(search, new LinearLayout.LayoutParams(dp(200), dp(48)));
        Button add = button("+", ACCENT);
        add.setTextSize(24);
        add.setPadding(0, 0, 0, 0);
        add.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showForm(); } });
        bar.addView(add, size(dp(48), dp(48), 10, 0));
        page.addView(bar);

        grid = box(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.addView(grid);
        page.addView(sv, size(-1, -1, 0, 14));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { drawGrid(); }
            public void afterTextChanged(Editable e) { }
        });
        drawGrid();
        loadRemote();
    }

    private void drawGrid() {
        grid.removeAllViews();
        JSONArray all = allServers();
        String q = search.getText().toString().trim().toLowerCase();
        LinearLayout row = null;
        int shown = 0;
        for (int i = 0; i < all.length(); i++) {
            final int index = i;
            final JSONObject o = all.optJSONObject(i);
            if (!o.optString("name").toLowerCase().contains(q)) continue;
            if (shown % 4 == 0) {
                row = box(LinearLayout.HORIZONTAL);
                grid.addView(row, size(-1, -2, 0, shown == 0 ? 0 : 10));
            }
            LinearLayout card = box(LinearLayout.VERTICAL);
            boolean selected = key(o).equals(prefs.getString("selected", ""));
            card.setBackground(shape(CARD, selected ? ACCENT : LINE));
            card.setPadding(dp(12), dp(10), dp(12), dp(10));
            card.addView(label("# " + (i + 1) + (selected ? "  •  Текущий" : ""), 13, selected ? ACCENT : MUTED, true));
            TextView name = label(o.optString("name"), 16, TEXT, true);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout line = box(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);
            Emblem icon = new Emblem(this);
            icon.setName(o.optString("name"));
            line.addView(icon, size(dp(28), dp(28), 0, 0));
            name.setPadding(dp(8), 0, 0, 0);
            line.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            card.addView(line, size(-1, -2, 0, 10));
            TextView st = label("Проверка…", 12, MUTED, false);
            st.setSingleLine();
            card.addView(st, size(-1, -2, 0, 4));
            status(o, st);
            card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                prefs.edit().putString("selected", key(o)).apply();
                showMain();
            } });
            card.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) {
                if (o.optBoolean("remote")) toast("Это сервер из общего списка");
                else confirmDelete(index - remoteServers().length());
                return true;
            } });
            row.addView(card, column(shown % 4));
            shown++;
        }
        // пустые ячейки, чтобы карточки в последнем ряду не растягивались
        for (int c = shown % 4; c > 0 && c < 4; c++) row.addView(new View(this), column(c));
        if (shown == 0) grid.addView(label(all.length() == 0 ? "Список пуст. Нажми «+», чтобы добавить сервер." : "Ничего не найдено", 14, MUTED, false));
    }

    private LinearLayout.LayoutParams column(int c) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.leftMargin = c == 0 ? 0 : dp(10);
        return p;
    }

    private void confirmDelete(final int index) {
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setMessage("Удалить сервер?")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Удалить", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    JSONArray a = servers();
                    a.remove(index);
                    prefs.edit().putString("servers", a.toString()).apply();
                    drawGrid();
                }
            }).show();
    }

    // ---------- окно добавления ----------

    private void showForm() {
        FrameLayout shade = new FrameLayout(this);
        shade.setBackgroundColor(0xCC000000);
        shade.setClickable(true);
        LinearLayout form = box(LinearLayout.VERTICAL);
        form.setBackground(shape(0xFF1A1E27, LINE));
        form.setPadding(dp(18), dp(14), dp(18), dp(14));
        form.addView(label("Новый сервер", 18, TEXT, true));
        final EditText ip = field("IP или домен", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, 100);
        final EditText port = field("Порт", InputType.TYPE_CLASS_NUMBER, 5);
        final EditText name = field("Название сервера", InputType.TYPE_CLASS_TEXT, 40);
        LinearLayout row = box(LinearLayout.HORIZONTAL);
        row.addView(ip, new LinearLayout.LayoutParams(0, dp(48), 3));
        row.addView(port, column2(1));
        form.addView(row, size(-1, -2, 0, 12));
        form.addView(name, size(-1, dp(48), 0, 10));

        LinearLayout buttons = box(LinearLayout.HORIZONTAL);
        Button cancel = button("Отмена", LINE);
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closeForm(); } });
        Button save = button("Сохранить", ACCENT);
        save.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String h = ip.getText().toString().trim(), n = name.getText().toString().trim();
            int p = -1;
            try { p = Integer.parseInt(port.getText().toString().trim()); } catch (NumberFormatException ignored) { }
            if (h.isEmpty()) { ip.setError("Введи адрес"); return; }
            if (p < 1 || p > 65535) { port.setError("От 1 до 65535"); return; }
            if (n.isEmpty()) { name.setError("Введи название"); return; }
            JSONArray a = servers();
            try { a.put(new JSONObject().put("name", n).put("ip", h).put("port", p)); } catch (Exception ignored) { }
            prefs.edit().putString("servers", a.toString()).apply();
            closeForm();
            search.setText("");
            drawGrid();
        } });
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, dp(46), 1));
        buttons.addView(save, column2(1));
        form.addView(buttons, size(-1, -2, 0, 12));

        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(dp(420), -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        fp.topMargin = dp(16);
        ScrollView sv = new ScrollView(this);
        sv.addView(form);
        shade.addView(sv, fp);
        overlay = shade;
        root.addView(shade, new FrameLayout.LayoutParams(-1, -1));
    }

    private LinearLayout.LayoutParams column2(int weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), weight);
        p.leftMargin = dp(10);
        return p;
    }

    private void closeForm() {
        hideKeyboard();
        root.removeView(overlay);
        overlay = null;
    }

    // ---------- данные ----------

    private JSONArray servers() {
        try { return new JSONArray(prefs.getString("servers", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    private static String key(JSONObject o) { return o.optString("ip") + ":" + o.optInt("port"); }

    private JSONArray remoteServers() {
        try { return new JSONArray(prefs.getString("remote", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    /** Сначала серверы из интернета, потом добавленные вручную. */
    private JSONArray allServers() {
        JSONArray all = remoteServers(), mine = servers();
        for (int i = 0; i < mine.length(); i++) {
            JSONObject o = mine.optJSONObject(i);
            if (!o.has("name")) try { o.put("name", o.optString("ip")); } catch (Exception ignored) { }
            all.put(o);
        }
        return all;
    }

    private JSONObject current() {
        JSONArray all = allServers();
        String selected = prefs.getString("selected", "");
        for (int i = 0; i < all.length(); i++)
            if (key(all.optJSONObject(i)).equals(selected)) return all.optJSONObject(i);
        return null;
    }

    /** Качает servers.json. Если не вышло, остаётся прошлый сохранённый вариант. */
    private void loadRemote() {
        new Thread(new Runnable() { public void run() {
            try {
                String text = download(SERVERS_URL).trim();
                // можно присылать и просто список серверов
                JSONObject config = text.startsWith("[") ? new JSONObject().put("servers", new JSONArray(text)) : new JSONObject(text);
                JSONArray in = config.optJSONArray("servers");
                final JSONArray out = new JSONArray();
                for (int i = 0; in != null && i < in.length(); i++) {
                    JSONObject o = in.optJSONObject(i);
                    if (o == null) continue;
                    String name = o.optString("name").trim(), ip = o.optString("ip").trim();
                    int port = o.optInt("port");
                    if (name.isEmpty() || ip.isEmpty() || port < 1 || port > 65535) continue;
                    out.put(new JSONObject().put("name", name).put("ip", ip).put("port", port)
                            .put("max", o.optInt("max")).put("remote", true));
                }
                prefs.edit().putString("remote", out.toString()).putString("config", config.toString()).apply();
                runOnUiThread(new Runnable() { public void run() {
                    if (grid != null && grid.isAttachedToWindow()) drawGrid();
                } });
            } catch (Exception ignored) {
            } finally { fetched = true; }
        } }).start();
    }

    private JSONObject config() {
        try { return new JSONObject(prefs.getString("config", "{}")); }
        catch (Exception e) { return new JSONObject(); }
    }

    private int versionCode() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; }
        catch (Exception e) { return 0; }
    }

    /** После заставки: обновление, техработы или обычная загрузка. */
    private void route(final int waited) {
        if (!fetched && waited < 6000) {
            timer.postDelayed(new Runnable() { public void run() { route(waited + 250); } }, 250);
            return;
        }
        JSONObject config = config(), update = config.optJSONObject("update");
        if (update != null && update.optInt("version") > versionCode() && update.optString("url").startsWith("https://"))
            showUpdate(update.optString("url"));
        else if (config.optBoolean("maintenance")) showMaintenance(config);
        else showLoading();
    }

    // ---------- техработы ----------

    private void showMaintenance(JSONObject config) {
        root.removeAllViews();
        root.setBackgroundColor(0xFF000000);
        LinearLayout page = box(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(24), dp(14), dp(24), dp(16));
        TextView note = label(config.optString("message", "Сервера лаунчера пока не доступны, идёт обновление"), 13, MUTED, false);
        note.setGravity(Gravity.CENTER);
        page.addView(note, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout shots = box(LinearLayout.HORIZONTAL);
        shots.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(shots);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        JSONArray urls = config.optJSONArray("screenshots");
        for (int i = 0; urls != null && i < Math.min(urls.length(), 6); i++) {
            final ImageView shot = new ImageView(this);
            shot.setScaleType(ImageView.ScaleType.CENTER_CROP);
            shot.setBackground(shape(CARD, LINE));
            shot.setPadding(dp(1), dp(1), dp(1), dp(1));
            shots.addView(shot, size(dp(300), dp(170), i == 0 ? 0 : 10, 0));
            loadImage(urls.optString(i), shot);
        }

        Button news = button("Новости в Telegram", 0xF23A3F4A);
        news.setTextColor(ACCENT);
        news.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openChannel(); } });
        page.addView(news, new LinearLayout.LayoutParams(dp(230), dp(48)));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));
    }

    private void loadImage(final String address, final ImageView target) {
        new Thread(new Runnable() { public void run() {
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(address).openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                java.io.InputStream in = h.getInputStream();
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 2; // экономим память на больших скриншотах
                final Bitmap b = BitmapFactory.decodeStream(in, null, o);
                in.close();
                runOnUiThread(new Runnable() { public void run() { target.setImageBitmap(b); } });
            } catch (Exception ignored) { }
        } }).start();
    }

    // ---------- обновление лаунчера ----------

    private void showUpdate(final String address) {
        root.removeAllViews();
        root.setBackgroundColor(BG);
        addBackground();
        updateText = label("Вышло обновление", 28, TEXT, true);
        updateText.setShadowLayer(dp(8), 0, dp(2), 0xFF000000);
        updateButton = button("ОБНОВИТЬ", 0xF23A3F4A);
        updateButton.setTextColor(ACCENT);
        updateButton.setTextSize(17);
        updateButton.setTypeface(Typeface.DEFAULT_BOLD);
        updateButton.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startUpdate(address); } });
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        tp.topMargin = dp(32);
        root.addView(updateText, tp);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(dp(170), dp(50), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bp.bottomMargin = dp(30);
        root.addView(updateButton, bp);

        FrameLayout progress = new FrameLayout(this);
        updateBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        updateBar.setMax(1000);
        updateBar.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        updateBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x66FFFFFF));
        updateBar.setScaleY(5f); // толстая полоска, чтобы внутри поместились мегабайты
        updateInfo = label("", 12, TEXT, true);
        updateInfo.setShadowLayer(dp(3), 0, 0, 0xFF000000);
        progress.addView(updateBar, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        progress.addView(updateInfo, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        progress.setVisibility(View.INVISIBLE);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, dp(30), Gravity.BOTTOM);
        p.setMargins(dp(40), 0, dp(40), dp(26));
        root.addView(progress, p);
    }

    /** Качает APK прямо в установщик Android и показывает мегабайты. */
    private void startUpdate(final String address) {
        updateButton.setVisibility(View.INVISIBLE);
        updateText.setText("Идёт обновление");
        ((View) updateBar.getParent()).setVisibility(View.VISIBLE);
        updateBar.setProgress(0);
        updateInfo.setText("Подключаюсь…");
        new Thread(new Runnable() { public void run() {
            android.content.pm.PackageInstaller.Session session = null;
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(address).openConnection();
                h.setConnectTimeout(10000);
                h.setReadTimeout(20000);
                h.setRequestProperty("Accept-Encoding", "identity");
                if (h.getResponseCode() != 200) throw new java.io.IOException("HTTP " + h.getResponseCode());
                final long total = h.getContentLength();
                android.content.pm.PackageInstaller installer = getPackageManager().getPackageInstaller();
                android.content.pm.PackageInstaller.SessionParams params = new android.content.pm.PackageInstaller.SessionParams(
                        android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(getPackageName());
                int id = installer.createSession(params);
                session = installer.openSession(id);
                java.io.OutputStream out = session.openWrite("launcher.apk", 0, -1);
                java.io.InputStream in = h.getInputStream();
                byte[] buf = new byte[16384];
                long done = 0;
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    done += n;
                    final long got = done;
                    runOnUiThread(new Runnable() { public void run() {
                        if (total > 0) updateBar.setProgress((int) (got * 1000 / total));
                        updateInfo.setText(total > 0 ? megabytes(got) + " / " + megabytes(total) + " МБ" : megabytes(got) + " МБ");
                    } });
                }
                if (total > 0 && done != total) throw new java.io.IOException("файл скачан не полностью");
                session.fsync(out);
                out.close();
                in.close();
                android.content.Intent result = new android.content.Intent(MainActivity.this, MainActivity.class).setAction("INSTALL");
                android.app.PendingIntent pending = android.app.PendingIntent.getActivity(
                        MainActivity.this, id, result, android.app.PendingIntent.FLAG_UPDATE_CURRENT);
                session.commit(pending.getIntentSender());
                session.close();
            } catch (Exception e) {
                if (session != null) session.abandon();
                runOnUiThread(new Runnable() { public void run() { updateFailed(); } });
            }
        } }).start();
    }

    private static String megabytes(long bytes) { return String.format(java.util.Locale.US, "%.2f", bytes / 1048576.0); }

    private void updateFailed() {
        if (updateButton == null) return;
        updateText.setText("Не удалось обновить");
        updateButton.setText("ПОВТОРИТЬ");
        updateButton.setVisibility(View.VISIBLE);
    }

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        if (!"INSTALL".equals(intent.getAction())) return;
        int status = intent.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999);
        if (status == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
            android.content.Intent confirm = intent.getParcelableExtra(android.content.Intent.EXTRA_INTENT);
            startActivity(confirm);
        } else if (status != android.content.pm.PackageInstaller.STATUS_SUCCESS) updateFailed();
    }

    private static String download(String address) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(address).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(8000);
        java.io.InputStream in = h.getInputStream();
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0 && out.size() < 2000000; ) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } finally { in.close(); }
    }

    /** Опрашивает сервер в фоне и пишет результат в указанную надпись. */
    private void status(JSONObject server, final TextView target) {
        final String h = server.optString("ip");
        final int p = server.optInt("port");
        final int slots = server.optInt("max");
        target.setText("Проверка…");
        target.setTextColor(MUTED);
        new Thread(new Runnable() { public void run() {
            String result = "● Онлайн 0 / " + slots;
            int color = BAD;
            try {
                ByteBuffer d = ByteBuffer.wrap(query(h, p)).order(ByteOrder.LITTLE_ENDIAN);
                d.position(12);
                int online = d.getShort() & 0xFFFF, max = d.getShort() & 0xFFFF;
                result = "● Онлайн " + online + " / " + (slots > 0 ? slots : max);
                color = OK;
            } catch (Exception ignored) { }
            final String r = result;
            final int c = color;
            runOnUiThread(new Runnable() { public void run() { target.setText(r); target.setTextColor(c); } });
        } }).start();
    }

    /** Запрос информации по протоколу SA-MP / open.mp (UDP, опкод 'i'). */
    private static byte[] query(String host, int port) throws Exception {
        InetAddress address = null;
        for (InetAddress a : InetAddress.getAllByName(host)) if (a instanceof Inet4Address) { address = a; break; }
        if (address == null) throw new UnknownHostException(host);
        ByteBuffer q = ByteBuffer.allocate(11).order(ByteOrder.LITTLE_ENDIAN);
        q.put("SAMP".getBytes("US-ASCII")).put(address.getAddress()).putShort((short) port).put((byte) 'i');
        DatagramSocket s = new DatagramSocket();
        try {
            s.setSoTimeout(3000);
            s.connect(address, port);
            s.send(new DatagramPacket(q.array(), 11));
            DatagramPacket in = new DatagramPacket(new byte[2048], 2048);
            s.receive(in);
            byte[] out = new byte[in.getLength()];
            System.arraycopy(in.getData(), 0, out, 0, out.length);
            return out;
        } finally { s.close(); }
    }

    private static String text(ByteBuffer d) {
        int n = d.getInt();
        if (n < 0 || n > d.remaining()) throw new IllegalStateException("bad packet");
        byte[] b = new byte[n];
        d.get(b);
        return new String(b, Charset.forName("windows-1251"));
    }

    // ---------- оформление ----------

    /** Значок сервера: цветной шестиугольник с первой буквой названия. */
    static class Emblem extends View {
        private static final int[] COLORS = {0xFF8B4DFF, 0xFFE5484D, 0xFF2F9BFF, 0xFF27B36A, 0xFFF08A24, 0xFFD9468F};
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private String name = "";
        Emblem(Context c) { super(c); }
        void setName(String n) { name = n; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y);
            Path hex = new Path();
            for (int i = 0; i < 6; i++) {
                double an = Math.PI / 3 * i - Math.PI / 2;
                float px = x + (float) Math.cos(an) * r, py = y + (float) Math.sin(an) * r;
                if (i == 0) hex.moveTo(px, py); else hex.lineTo(px, py);
            }
            hex.close();
            paint.setColor(name.isEmpty() ? 0xFF4A5160 : COLORS[(name.hashCode() & 0x7fffffff) % COLORS.length]);
            c.drawPath(hex, paint);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(r);
            String letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
            c.drawText(letter, x, y - (paint.ascent() + paint.descent()) / 2, paint);
        }
    }

    /** Кнопка с бумажным самолётиком без фона. */
    static class PlaneButton extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        PlaneButton(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight());
            paint.setColor(Color.WHITE);
            // без круга: самолётик увеличен вокруг центра кнопки
            c.scale(.8f, .8f, s * .5f, s * .5f);
            Path body = new Path();
            body.moveTo(s * .20f, s * .48f);
            body.lineTo(s * .76f, s * .26f);
            body.lineTo(s * .64f, s * .73f);
            body.lineTo(s * .48f, s * .61f);
            body.lineTo(s * .39f, s * .70f);
            body.lineTo(s * .38f, s * .55f);
            body.close();
            c.drawPath(body, paint);
        }
    }

    /** Значки: маленький телевизор (новости) или шестерёнка (настройки). */
    static class Icon extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean tv;
        Icon(Context c, boolean tv) { super(c); this.tv = tv; }
        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight());
            paint.setColor(Color.WHITE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            c.scale(.6f, .6f, s / 2, s / 2);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s * .07f);
            if (tv) {
                c.drawRoundRect(new RectF(s * .16f, s * .34f, s * .84f, s * .82f), s * .08f, s * .08f, paint);
                c.drawLine(s * .34f, s * .14f, s * .50f, s * .32f, paint);
                c.drawLine(s * .66f, s * .14f, s * .50f, s * .32f, paint);
            } else {
                c.drawCircle(s / 2, s / 2, s * .23f, paint);
                c.drawCircle(s / 2, s / 2, s * .07f, paint);
                paint.setStrokeWidth(s * .11f);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    float x = (float) Math.cos(a), y = (float) Math.sin(a);
                    c.drawLine(s / 2 + x * s * .27f, s / 2 + y * s * .27f, s / 2 + x * s * .35f, s / 2 + y * s * .35f, paint);
                }
            }
        }
    }

    private void place(View v, int w, int h, int gravity) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h, gravity);
        p.setMargins(dp(32), dp(22), dp(32), dp(22));
        root.addView(v, p);
    }

    private void hideKeyboard() {
        View f = getCurrentFocus();
        if (f != null) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private LinearLayout box(int o) { LinearLayout l = new LinearLayout(this); l.setOrientation(o); return l; }

    private GradientDrawable shape(int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); g.setCornerRadius(dp(10)); g.setStroke(dp(1), stroke);
        return g;
    }

    private TextView label(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String s, int fill) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextColor(TEXT); b.setTextSize(14);
        b.setBackground(shape(fill, fill == ACCENT ? ACCENT : LINE)); b.setStateListAnimator(null); b.setGravity(Gravity.CENTER);
        return b;
    }

    private EditText field(String hint, int type, int max) {
        EditText e = new EditText(this);
        e.setSingleLine(); e.setInputType(type); e.setHint(hint); e.setTextSize(15);
        e.setTextColor(TEXT); e.setHintTextColor(0xFF687083);
        e.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        e.setBackground(shape(CARD, LINE)); e.setPadding(dp(14), 0, dp(14), 0);
        return e;
    }

    private LinearLayout.LayoutParams size(int w, int h, int left, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.leftMargin = dp(left);
        p.topMargin = dp(top);
        return p;
    }
}
