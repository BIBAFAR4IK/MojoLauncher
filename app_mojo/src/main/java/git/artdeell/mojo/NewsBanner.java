package git.artdeell.mojo;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Блок новостей на главном экране. Читает файл news/news.json из твоего репозитория на GitHub,
 * показывает картинку, заголовок и текст, листает новости сам и по нажатию.
 */
public final class NewsBanner {
    /** Откуда берём новости. Файл news/news.json лежит в корне ветки v3_openjdk. */
    private static final String BASE_URL =
            "https://raw.githubusercontent.com/BIBAFAR4IK/MojoLauncher/v3_openjdk/";
    private static final String NEWS_FILE = "news/news.json";
    private static final String PREF_CACHE = "news_cache_json";
    private static final int ROTATE_MS = 6000;

    private static final class Item {
        String title = "";
        String text = "";
        String imagePath = "";
        String url = "";
        /** Насколько тёмная полоска под текстом: 0 (нет полоски) ... 100 (чёрная). Было 70. */
        int darkness = 70;
        /** Цвет текста, например "#FFD95A". Пусто: как раньше (белый и светло-серый) */
        String color = "";
        /** Где стоит текст: "bottom" (снизу) или "top" (сверху) */
        String position = "bottom";
        Bitmap bitmap;
    }

    private final View mRoot;
    private final ImageView mImage;
    private final TextView mTitle;
    private final TextView mText;
    /** Тёмная полоска под текстом (родитель заголовка) */
    private final View mBar;
    private final LinearLayout mDots;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final List<Item> mItems = new ArrayList<>();
    private int mCurrent = 0;
    private boolean mAttached = true;

    private final Runnable mRotate = new Runnable() {
        @Override
        public void run() {
            if (!mAttached || mItems.size() < 2) return;
            show((mCurrent + 1) % mItems.size());
            mHandler.postDelayed(this, ROTATE_MS);
        }
    };

    private NewsBanner(View root) {
        mRoot = root;
        mImage = root.findViewById(R.id.news_image);
        mTitle = root.findViewById(R.id.news_title);
        mText = root.findViewById(R.id.news_text);
        mBar = (View) mTitle.getParent();
        // Точки лежат под карточкой, рядом с ней в той же колонке
        LinearLayout dots = root.findViewById(R.id.news_dots);
        if (dots == null && root.getParent() instanceof View) {
            dots = ((View) root.getParent()).findViewById(R.id.news_dots);
        }
        mDots = dots;
    }

    public static void attach(View cardRoot) {
        if (cardRoot == null) return;
        NewsBanner banner = new NewsBanner(cardRoot);
        cardRoot.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                banner.mAttached = true;
                banner.restartRotation();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                banner.mAttached = false;
                banner.mHandler.removeCallbacksAndMessages(null);
            }
        });
        banner.load();
    }

    private void load() {
        // Сначала показываем то, что скачали в прошлый раз (работает без интернета)
        try {
            String cached = prefs().getString(PREF_CACHE, null);
            if (cached != null) apply(parse(cached), false);
        } catch (Exception ignored) {
        }
        MojoApplication.sExecutorService.submit(() -> {
            try {
                String json = new String(download(BASE_URL + NEWS_FILE), "UTF-8");
                List<Item> items = parse(json);
                for (Item item : items) {
                    if (!item.imagePath.isEmpty()) item.bitmap = loadBitmap(item.imagePath);
                }
                prefs().edit().putString(PREF_CACHE, json).apply();
                Tools.runOnUiThread(() -> apply(items, true));
            } catch (Exception e) {
                // нет сети или файла: остаётся кэш или заглушка
            }
        });
    }

    private SharedPreferences prefs() {
        return mRoot.getContext().getSharedPreferences("news", Context.MODE_PRIVATE);
    }

    private List<Item> parse(String json) {
        List<Item> out = new ArrayList<>();
        JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
        JsonArray arr = obj.getAsJsonArray("items");
        if (arr == null) return out;
        for (JsonElement el : arr) {
            JsonObject o = el.getAsJsonObject();
            Item item = new Item();
            item.title = str(o, "title");
            item.text = str(o, "text");
            item.imagePath = str(o, "image");
            item.url = str(o, "url");
            item.darkness = Math.max(0, Math.min(100, num(o, "darkness", 70)));
            item.color = str(o, "color");
            String position = str(o, "position").trim();
            if (!position.isEmpty()) item.position = position;
            out.add(item);
        }
        return out;
    }

    private static int num(JsonObject o, String key, int fallback) {
        JsonElement e = o.get(key);
        if (e == null || e.isJsonNull()) return fallback;
        try {
            return e.getAsInt();
        } catch (Exception ex) {
            return fallback;
        }
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return (e == null || e.isJsonNull()) ? "" : e.getAsString();
    }

    private static byte[] download(String address) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    private static Bitmap loadBitmap(String path) {
        try {
            String address = path.startsWith("http") ? path : BASE_URL + path;
            byte[] data = download(address);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= 1024) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        } catch (Exception e) {
            return null;
        }
    }

    private void apply(List<Item> items, boolean fresh) {
        if (items.isEmpty()) return;
        // Картинки из кэша не хранятся, поэтому старые, уже загруженные, берём из предыдущего списка
        if (!fresh) {
            for (Item old : mItems) {
                for (Item n : items) {
                    if (old.imagePath.equals(n.imagePath) && old.bitmap != null) n.bitmap = old.bitmap;
                }
            }
        }
        mItems.clear();
        mItems.addAll(items);
        buildDots();
        show(Math.min(mCurrent, mItems.size() - 1));
        restartRotation();
        mRoot.setOnClickListener(v -> {
            Item item = mItems.get(mCurrent);
            if (!item.url.isEmpty() && v.getContext() instanceof Activity) {
                Tools.openURL((Activity) v.getContext(), item.url);
            } else if (mItems.size() > 1) {
                show((mCurrent + 1) % mItems.size());
                restartRotation();
            }
        });
    }

    private void restartRotation() {
        mHandler.removeCallbacksAndMessages(null);
        if (mAttached && mItems.size() > 1) mHandler.postDelayed(mRotate, ROTATE_MS);
    }

    private void buildDots() {
        if (mDots == null) return;
        mDots.removeAllViews();
        if (mItems.size() < 2) return;
        float d = mRoot.getResources().getDisplayMetrics().density;
        for (int i = 0; i < mItems.size(); i++) {
            View dot = new View(mRoot.getContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (6 * d), (int) (6 * d));
            lp.setMarginStart((int) (3 * d));
            mDots.addView(dot, lp);
        }
    }

    /** Настройки полоски с заголовком и текстом: тёмность, цвет текста, место. Надпись НОВОСТИ не трогаем. */
    private void styleBar(Item item) {
        int alpha = Math.round(item.darkness * 255f / 100f);
        mBar.setBackgroundColor(Color.argb(alpha, 0, 0, 0));

        int titleColor = Color.WHITE;
        int textColor = Color.parseColor("#DDDDDD");
        if (!item.color.trim().isEmpty()) {
            try {
                int custom = Color.parseColor(item.color.trim());
                titleColor = custom;
                textColor = custom;
            } catch (IllegalArgumentException ignored) {
                // непонятный цвет: оставляем обычные
            }
        }
        mTitle.setTextColor(titleColor);
        mText.setTextColor(textColor);

        if (mBar.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mBar.getLayoutParams();
            boolean top = "top".equalsIgnoreCase(item.position.trim());
            lp.gravity = top ? Gravity.TOP : Gravity.BOTTOM;
            // Сверху оставляем место под надпись НОВОСТИ, чтобы текст под ней не прятался
            lp.topMargin = top ? (int) (22 * mRoot.getResources().getDisplayMetrics().density) : 0;
            mBar.setLayoutParams(lp);
        }
    }

    private void show(int index) {
        mCurrent = index;
        Item item = mItems.get(index);
        mTitle.setText(item.title);
        mText.setText(item.text);
        mText.setVisibility(item.text.isEmpty() ? View.GONE : View.VISIBLE);
        // Нет ни заголовка, ни текста: тёмную полоску не показываем
        boolean hasText = !item.title.trim().isEmpty() || !item.text.trim().isEmpty();
        mBar.setVisibility(hasText ? View.VISIBLE : View.GONE);
        styleBar(item);
        if (item.bitmap != null) {
            mImage.setImageBitmap(item.bitmap);
            mImage.setVisibility(View.VISIBLE);
        } else {
            mImage.setImageDrawable(null);
            mImage.setVisibility(View.INVISIBLE);
        }
        if (mDots == null) return;
        for (int i = 0; i < mDots.getChildCount(); i++) {
            mDots.getChildAt(i).setBackgroundColor(i == index ? Color.WHITE : Color.parseColor("#80FFFFFF"));
        }
    }
}
