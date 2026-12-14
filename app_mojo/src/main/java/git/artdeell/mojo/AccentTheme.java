package git.artdeell.mojo;

import android.app.Activity;
import android.content.Context;
import android.util.TypedValue;

import androidx.core.graphics.ColorUtils;
import androidx.preference.PreferenceManager;

/**
 * Цвет кнопок. Выбранный в настройках набор оттенков накладывается на тему окна:
 * все зелёные пиксельные кнопки берут цвет из него (см. play_button_background.xml).
 */
public final class AccentTheme {
    public static final String PREF_KEY = "accentColorIndex";

    /** Цвета для кружков палитры в настройках (основной оттенок) */
    private static final int[] MAIN = {
        0xFF2FD16B,
        0xFF9CD629,
        0xFF22C7A9,
        0xFF2CB6E7,
        0xFF4C8EFF,
        0xFF6B6BFF,
        0xFF9B6BFF,
        0xFFFF6AAA,
        0xFFFF6B5F,
        0xFFF6923C,
        0xFFF6C93C,
        0xFF2BB673,
        0xFF5EE0B0,
        0xFF6FC3FF,
        0xFF3A6FDF,
        0xFFB69CFF,
        0xFFE8457A,
        0xFFFF8A66,
        0xFFFFB020,
        0xFFD9B26F,
        0xFFBFC8CF,
        0xFFF6BC2C,
        0xFF51B8FD
    };

    /** Наборы оттенков из res/values/accent.xml, в том же порядке */
    private static final int[] STYLES = {
        R.style.AccentC0,
        R.style.AccentC1,
        R.style.AccentC2,
        R.style.AccentC3,
        R.style.AccentC4,
        R.style.AccentC5,
        R.style.AccentC6,
        R.style.AccentC7,
        R.style.AccentC8,
        R.style.AccentC9,
        R.style.AccentC10,
        R.style.AccentC11,
        R.style.AccentC12,
        R.style.AccentC13,
        R.style.AccentC14,
        R.style.AccentC15,
        R.style.AccentC16,
        R.style.AccentC17,
        R.style.AccentC18,
        R.style.AccentC19,
        R.style.AccentC20,
        R.style.AccentC21,
        R.style.AccentC22
    };

    private AccentTheme() {}

    public static int count() {
        return STYLES.length;
    }

    public static int mainColor(int index) {
        return MAIN[index];
    }

    public static int getSelected(Context context) {
        int index = PreferenceManager.getDefaultSharedPreferences(context).getInt(PREF_KEY, 0);
        return (index >= 0 && index < STYLES.length) ? index : 0;
    }

    public static void setSelected(Context context, int index) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putInt(PREF_KEY, index).apply();
    }

    /** Вызывать в onCreate окна ДО setContentView */
    public static void apply(Activity activity) {
        activity.getTheme().applyStyle(STYLES[getSelected(activity)], true);
    }

    /** Цвет из набора оттенков в теме окна; если не нашёлся, берём запасной */
    private static int resolveAttr(Context context, int attr, int fallback) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, value, true)) return value.data;
        return fallback;
    }

    /** Основной цвет акцента (переключатели, выбранные вкладки и плитки) */
    public static int resolveMain(Context context) {
        return resolveAttr(context, R.attr.accentMain, MAIN[0]);
    }

    /** Светлый оттенок акцента (подписи) */
    public static int resolveLight(Context context) {
        return resolveAttr(context, R.attr.accentLight, 0xFF7DF0A8);
    }

    /** Приглушённый тон акцента: фон выбранных плиток в окне "Новая сборка" */
    public static int resolveSoft(Context context) {
        return ColorUtils.blendARGB(resolveMain(context), 0xFF3C3E48, 0.5f);
    }

    /** Тёмный фон выбранной карточки сборки: чуть акцента на тёмной основе */
    public static int resolveCardTint(Context context) {
        return ColorUtils.blendARGB(resolveMain(context), 0xFF23283A, 0.78f);
    }
}
