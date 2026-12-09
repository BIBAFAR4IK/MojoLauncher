package git.artdeell.mojo;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import androidx.annotation.Nullable;

import git.artdeell.mojo.authenticator.AuthType;
import git.artdeell.mojo.authenticator.accounts.Account;
import git.artdeell.mojo.utils.FileUtils;

import org.apache.commons.io.IOUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLEncoder;

/**
 * Достаёт целый скин игрока (для 3D-модели на главном экране).
 * Сначала отдаёт сохранённый в кэше (быстро, без интернета), потом пробует скачать свежий.
 * Ссылки те же, что лаунчер уже использует для аватарки аккаунта.
 */
public final class PlayerSkinLoader {
    private static final String TAG = "PlayerSkinLoader";

    private PlayerSkinLoader() {}

    public interface Callback {
        /** Вызывается из фонового потока. bitmap == null значит "своего скина нет" */
        void onSkin(@Nullable Bitmap bitmap);
    }

    /**
     * Загружает скин аккаунта в фоне. Callback может вызваться дважды: сначала с кэшем, потом со свежим.
     * Если скина нет совсем (оффлайн-ник без скина, нет интернета и кэша), вызовется один раз с null.
     */
    public static void load(@Nullable final Account account, final Callback callback) {
        MojoApplication.sExecutorService.execute(() -> {
            if (account == null) {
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
                }
            }

            // Для аккаунтов без своего сервиса скинов (оффлайн) ищем скин по нику, как для лицензии
            String template = account.authType != null ? account.authType.skinUrl : null;
            if (template == null) template = AuthType.MICROSOFT.skinUrl;
            if (template == null || account.username == null || account.username.isEmpty()) {
                if (!gotCached) callback.onSkin(null);
                return;
            }

            try {
                String url = String.format(template, URLEncoder.encode(account.username, "UTF-8"));
                byte[] bytes = download(url);
                Bitmap fresh = decodeValid(bytes);
                if (fresh != null) {
                    saveCache(cacheFile, bytes);
                    callback.onSkin(fresh);
                } else if (!gotCached) {
                    callback.onSkin(null);
                }
            } catch (IOException e) {
                // Нет интернета, лимит запросов и т.п.: остаёмся на том, что есть
                Log.w(TAG, "Could not download skin", e);
                if (!gotCached) callback.onSkin(null);
            }
        });
    }

    private static File cacheFile(Account account) {
        String type = account.authType != null ? account.authType.name() : "LOCAL";
        String name = account.username == null ? "" : account.username.replaceAll("[^A-Za-z0-9_]", "_");
        return new File(Tools.DIR_CACHE, "skin-full-" + type + "-" + name + ".png");
    }

    private static byte[] download(String url) throws IOException {
        URLConnection connection = new URL(url).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        try (InputStream in = connection.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            IOUtils.copy(in, out);
            return out.toByteArray();
        }
    }

    private static byte[] readFile(File file) {
        try (InputStream in = new java.io.FileInputStream(file)) {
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
