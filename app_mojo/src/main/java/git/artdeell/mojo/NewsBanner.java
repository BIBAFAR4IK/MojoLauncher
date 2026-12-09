package git.artdeell.mojo;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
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
        Bitmap bitmap;
    }

    private final View mRoot;
    private final ImageView mImage;
    private final TextView mTitle;
    private final TextView mText;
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
            out.add(item);
        }
        return out;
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

    private void show(int index) {
        mCurrent = index;
        Item item = mItems.get(index);
        mTitle.setText(item.title);
        mText.setText(item.text);
        mText.setVisibility(item.text.isEmpty() ? View.GONE : View.VISIBLE);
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
