package git.artdeell.mojo.fragments;

import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;
import androidx.preference.PreferenceManager;

import git.artdeell.mojo.R;
import git.artdeell.mojo.SkinModelView;

/**
 * Вкладка «Вид»: оформление. Сейчас здесь «Персонаж танцует».
 * Новые настройки добавляются так же: строка в fragment_settings_look.xml + запись в SharedPreferences.
 */
public class SettingsLookFragment extends Fragment {

    public SettingsLookFragment() {
        super(R.layout.fragment_settings_look);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());

        SwitchCompat dance = view.findViewById(R.id.look_dance_switch);
        styleSwitch(dance);
        dance.setChecked(prefs.getBoolean(SkinModelView.PREF_DANCES, true));
        dance.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean(SkinModelView.PREF_DANCES, checked).apply());
        // Нажатие на всю строку тоже переключает
        view.findViewById(R.id.look_dance_row).setOnClickListener(v -> dance.toggle());
    }

    /** Зелёный, когда включено, серый, когда выключено */
    private static void styleSwitch(SwitchCompat toggle) {
        int[][] states = {{android.R.attr.state_checked}, {}};
        toggle.setTrackTintList(new ColorStateList(states, new int[]{0xFF2FD16B, 0xFF55607A}));
        toggle.setThumbTintList(new ColorStateList(states, new int[]{0xFFFFFFFF, 0xFFC9D2E0}));
    }
}
