package git.artdeell.mojo;

import android.content.Context;
import android.content.res.Configuration;

import androidx.preference.PreferenceManager;

/**
 * Размер интерфейса лаунчера (настройка «Вид», раздел «Доступность»): 100, 115, 130 или 150%.
 * Как у Милиды, увеличиваются только тексты. Кнопки и карточки остаются на своих местах, поэтому
 * раскладка не ломается. Работает через масштаб шрифта окна лаунчера.
 */
public final class UiScale {
    public static final String PREF_KEY = "uiScalePercent";
    public static final int[] OPTIONS = {100, 115, 130, 150};

    private UiScale() {}

    public static int getPercent(Context context) {
        int percent = PreferenceManager.getDefaultSharedPreferences(context).getInt(PREF_KEY, 100);
        for (int option : OPTIONS) {
            if (option == percent) return percent;
        }
        return 100;
    }

    public static void setPercent(Context context, int percent) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putInt(PREF_KEY, percent).apply();
    }

    /** Вызывать в attachBaseContext окна лаунчера */
    public static Context wrap(Context base) {
        int percent = getPercent(base);
        if (percent == 100) return base;
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.fontScale = config.fontScale * percent / 100f;
        return base.createConfigurationContext(config);
    }
}
