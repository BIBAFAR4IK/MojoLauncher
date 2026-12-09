package git.artdeell.mojo;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import android.util.Log;

import androidx.annotation.Nullable;

import git.artdeell.mojo.authenticator.AuthType;
import git.artdeell.mojo.authenticator.accounts.Account;
import git.artdeell.mojo.utils.FileUtils;

import org.apache.commons.io.IOUtils;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Достаёт целый скин игрока (для 3D-модели на главном экране).
 * Сначала отдаёт сохранённый в кэше (быстро, без интернета), потом ищет свежий.
 * Скин ищется по нику на нескольких сайтах по очереди, пока какой-то не отдаст картинку.
 */
public final class PlayerSkinLoader {
    private static final String TAG = "PlayerSkinLoader";
    private static final int TIMEOUT_MS = 6000;
    /** Если сохранённый скин моложе этого, интернет не трогаем (чтобы не упереться в лимиты сайтов) */
    private static final long CACHE_FRESH_MS = 30L * 60L * 1000L;

    private static final String ELYBY_URL = "http://skinsystem.ely.by/skins/%s.png";
    private static final String MINOTAR_URL = "https://minotar.net/skin/%s";
    private static final String MOJANG_PROFILE_URL = "https://api.mojang.com/users/profiles/minecraft/%s";
    private static final String MOJANG_SESSION_URL = "https://sessionserver.mojang.com/session/minecraft/profile/%s";

    private PlayerSkinLoader() {}

    public interface Callback {
        /** Вызывается из фонового потока. bitmap == null значит "своего скина нет" */
        void onSkin(@Nullable Bitmap bitmap);
    }

    /** Один способ найти скин по нику */
    private interface Source {
        byte[] fetch(String username) throws IOException;
    }

    /**
     * Загружает скин аккаунта в фоне. Callback может вызваться дважды: сначала с кэшем, потом со свежим.
     * Если скина нет совсем (нигде не нашли, нет интернета и кэша), вызовется один раз с null.
     */
    public static void load(@Nullable final Account account, final Callback callback) {
        MojoApplication.sExecutorService.execute(() -> {
            if (account == null || account.username == null || account.username.isEmpty()) {
                callback.onSkin(null);
                return;
            }
            File cacheFile = cacheFile(account);
            boolean gotCached = false;
            if (cacheFile.isFile()) {
                Bitmap cached = decodeValid(readFile(cacheFile));
                if (cached != null) {
                    gotCached = true;
                    callback.onSkin(cached);
                    if (System.currentTimeMillis() - cacheFile.lastModified() < CACHE_FRESH_MS) return;
                }
            }

            for (Source source : sourcesFor(account)) {
                try {
                    byte[] bytes = source.fetch(account.username);
                    Bitmap fresh = decodeValid(bytes);
                    if (fresh != null) {
                        saveCache(cacheFile, bytes);
                        callback.onSkin(fresh);
                        return;
                    }
                } catch (IOException | RuntimeException e) {
                    // Сайт не знает такой ник, лежит или заблокирован: пробуем следующий
                    Log.w(TAG, "Skin source failed: " + e);
                }
            }
            if (!gotCached) callback.onSkin(null);
        });
    }

    /** Список сайтов по порядку: сначала свой сервис аккаунта (если есть), потом общие */
    private static List<Source> sourcesFor(Account account) {
        String own = account.authType != null ? account.authType.skinUrl : null;

        List<Source> sources = new ArrayList<>();
        if (own != null) sources.add(template(own));
        // Mojang: если ника нет, честно отвечает "не найдено", поэтому идёт раньше сайтов, которые отдают Стива
        sources.add(PlayerSkinLoader::fetchFromMojang);
        // Ely.by: тоже отвечает "не найдено", если скина нет
        if (!ELYBY_URL.equals(own)) sources.add(template(ELYBY_URL));
        // Эти два при неизвестном нике могут отдать стандартного Стива, поэтому они в конце
        String mineskin = AuthType.MICROSOFT.skinUrl;
        if (mineskin != null && !mineskin.equals(own)) sources.add(template(mineskin));
        if (!MINOTAR_URL.equals(own)) sources.add(template(MINOTAR_URL));
        return sources;
    }

    private static Source template(final String urlTemplate) {
        return username -> download(String.format(urlTemplate, URLEncoder.encode(username, "UTF-8")));
    }

    /** Mojang: ник -> UUID -> профиль -> ссылка на скин -> картинка */
    private static byte[] fetchFromMojang(String username) throws IOException {
        try {
            String profile = new String(download(String.format(MOJANG_PROFILE_URL,
                    URLEncoder.encode(username, "UTF-8"))), "UTF-8");
            String uuid = new JSONObject(profile).getString("id");

            String session = new String(download(String.format(MOJANG_SESSION_URL, uuid)), "UTF-8");
            JSONArray properties = new JSONObject(session).getJSONArray("properties");
            for (int i = 0; i < properties.length(); i++) {
                JSONObject property = properties.getJSONObject(i);
                if (!"textures".equals(property.optString("name"))) continue;
                String decoded = new String(Base64.decode(property.getString("value"), Base64.DEFAULT), "UTF-8");
                String skinUrl = new JSONObject(decoded).getJSONObject("textures")
                        .getJSONObject("SKIN").getString("url");
                return download(skinUrl);
            }
            throw new IOException("No skin in Mojang profile");
        } catch (JSONException e) {
            throw new IOException("Mojang answer is not understood", e);
        }
    }

    private static File cacheFile(Account account) {
        String type = account.authType != null ? account.authType.name() : "LOCAL";
        String name = account.username.replaceAll("[^A-Za-z0-9_]", "_");
        return new File(Tools.DIR_CACHE, "skin-full-" + type + "-" + name + ".png");
    }

    private static byte[] download(String url) throws IOException {
        URLConnection connection = new URL(url).openConnection();
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) MoggerLauncher");
        try (InputStream in = connection.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            IOUtils.copy(in, out);
            return out.toByteArray();
        }
    }

    private static byte[] readFile(File file) {
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            IOUtils.copy(in, out);
            return out.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    private static void saveCache(File file, byte[] bytes) {
        try {
            FileUtils.ensureParentDirectory(file);
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(bytes);
            }
        } catch (IOException e) {
            Log.w(TAG, "Could not save skin cache", e);
        }
    }

    /** Картинка подходит как скин: ширина кратна 64, высота равна ширине или вдвое меньше */
    private static Bitmap decodeValid(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return null;
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (bitmap == null) return null;
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        if (w >= 64 && w % 64 == 0 && (h == w || h * 2 == w)) return bitmap;
        bitmap.recycle();
        return null;
    }
}
