package git.artdeell.mojo.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.fragment.app.Fragment;
import androidx.preference.PreferenceManager;

import git.artdeell.mojo.AccentTheme;
import git.artdeell.mojo.R;
import git.artdeell.mojo.SkinModelView;
import git.artdeell.mojo.UiScale;

/**
 * Вкладка «Вид»: оформление. Сейчас здесь «Персонаж танцует» и «Цвет кнопок».
 * Новые настройки добавляются так же: секция в fragment_settings_look.xml + запись в SharedPreferences.
 */
public class SettingsLookFragment extends Fragment {
    private static final int MAX_SWATCHES_PER_ROW = 16;

    public SettingsLookFragment() {
        super(R.layout.fragment_settings_look);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        final Context context = requireContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);

        // --- Персонаж танцует
        SwitchCompat dance = view.findViewById(R.id.look_dance_switch);
        styleSwitch(dance, AccentTheme.resolveMain(context));
        dance.setChecked(prefs.getBoolean(SkinModelView.PREF_DANCES, true));
        dance.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean(SkinModelView.PREF_DANCES, checked).apply());
        // Нажатие на всю строку тоже переключает
        view.findViewById(R.id.look_dance_row).setOnClickListener(v -> dance.toggle());

        // --- Цвет кнопок
        buildPalette((LinearLayout) view.findViewById(R.id.look_palette), context);

        // --- Размер интерфейса
        buildScaleRow((LinearLayout) view.findViewById(R.id.look_scale_row), context);
    }

    /**
     * Кружки с цветами, как у Милиды: ряды на всю ширину, до 16 в ряду. Если места мало, в ряду их меньше.
     * Нажатие выбирает цвет и пересоздаёт окно, чтобы кнопки перекрасились.
     */
    private void buildPalette(LinearLayout palette, Context context) {
        palette.post(() -> {
            int available = palette.getWidth() - palette.getPaddingLeft() - palette.getPaddingRight();
            if (available <= 0) return;
            final int gap = dp(context, 8);
            int perRow = MAX_SWATCHES_PER_ROW;
            while (perRow > 4 && (available - gap * (perRow - 1)) / perRow < dp(context, 30)) perRow -= 2;
            final int size = (available - gap * (perRow - 1)) / perRow;
            final int selected = AccentTheme.getSelected(context);

            palette.removeAllViews();
            LinearLayout row = null;
            for (int i = 0; i < AccentTheme.count(); i++) {
                if (i % perRow == 0) {
                    row = new LinearLayout(context);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rowParams.topMargin = i == 0 ? 0 : gap;
                    palette.addView(row, rowParams);
                }
                View swatch = new View(context);
                swatch.setBackground(makeSwatch(context, AccentTheme.mainColor(i), i == selected));
                LinearLayout.LayoutParams swatchParams = new LinearLayout.LayoutParams(size, size);
                if (i % perRow != perRow - 1) swatchParams.rightMargin = gap;
                row.addView(swatch, swatchParams);

                final int index = i;
                swatch.setOnClickListener(v -> {
                    if (index == AccentTheme.getSelected(context)) return;
                    AccentTheme.setSelected(context, index);
                    requireActivity().recreate();
                });
            }
        });
    }

    /** Кнопки размера интерфейса: 100, 115, 130, 150%. Нажатие сохраняет и пересоздаёт окно. */
    private void buildScaleRow(LinearLayout row, Context context) {
        final int current = UiScale.getPercent(context);
        final int accent = AccentTheme.resolveMain(context);
        for (int i = 0; i < UiScale.OPTIONS.length; i++) {
            final int percent = UiScale.OPTIONS[i];
            final boolean selected = percent == current;
            TextView chip = new TextView(context);
            chip.setText(percent + "%");
            chip.setGravity(Gravity.CENTER);
            chip.setTypeface(ResourcesCompat.getFont(context, R.font.noto_sans_bold));
            chip.setTextSize(14);
            chip.setTextColor(selected ? 0xFF0B2610 : 0xFFFFFFFF);
            chip.setBackgroundResource(R.drawable.pixel_panel);
            chip.setBackgroundTintMode(PorterDuff.Mode.MULTIPLY);
            chip.setBackgroundTintList(ColorStateList.valueOf(selected ? accent : 0xFF26314A));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(context, 44), 1f);
            if (i < UiScale.OPTIONS.length - 1) params.rightMargin = dp(context, 8);
            row.addView(chip, params);
            chip.setOnClickListener(v -> {
                if (percent == UiScale.getPercent(context)) return;
                UiScale.setPercent(context, percent);
                requireActivity().recreate();
            });
        }
    }

    private static GradientDrawable makeSwatch(Context context, int color, boolean selected) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(context, 6));
        drawable.setColor(color);
        int darker = Color.rgb((int) (Color.red(color) * 0.6f), (int) (Color.green(color) * 0.6f), (int) (Color.blue(color) * 0.6f));
        drawable.setStroke(dp(context, selected ? 3 : 2), selected ? Color.WHITE : darker);
        return drawable;
    }

    private static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Цвет акцента, когда включено, серый, когда выключено */
    private static void styleSwitch(SwitchCompat toggle, int accent) {
        int[][] states = {{android.R.attr.state_checked}, {}};
        toggle.setTrackTintList(new ColorStateList(states, new int[]{accent, 0xFF55607A}));
        toggle.setThumbTintList(new ColorStateList(states, new int[]{0xFFFFFFFF, 0xFFC9D2E0}));
    }
}
