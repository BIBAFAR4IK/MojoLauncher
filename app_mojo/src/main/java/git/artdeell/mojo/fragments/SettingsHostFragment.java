package git.artdeell.mojo.fragments;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import git.artdeell.mojo.AccentTheme;
import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.prefs.screens.LauncherPreferenceControlFragment;
import git.artdeell.mojo.prefs.screens.LauncherPreferenceFragment;

/** Экран настроек со вкладками (Вид, Звук, Игра, Файлы, Аккаунт, Лаунчер, Ещё) */
public class SettingsHostFragment extends Fragment {
    public static final String TAG = "SettingsHostFragment";
    private static final String KEY_TAB = "settings_tab";

    private static final int[] TAB_IDS = {
            R.id.tab_0, R.id.tab_1, R.id.tab_2, R.id.tab_3, R.id.tab_4, R.id.tab_5, R.id.tab_6
    };

    private int mTab = 0;

    public SettingsHostFragment() {
        super(R.layout.fragment_settings_host);
    }

    private static Class<? extends Fragment> fragmentForTab(int tab) {
        switch (tab) {
            case 0: return SettingsLookFragment.class;              // Вид (оформление и анимации)
            case 2: return LauncherPreferenceControlFragment.class; // Игра (управление)
            case 5: return LauncherPreferenceFragment.class;        // Лаунчер (видео, Java, прочее, эксперименты)
            case 6: return SettingsMoreFragment.class;              // Ещё
            default: return SettingsSoonFragment.class;             // Звук, Файлы, Аккаунт - скоро
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        view.findViewById(R.id.settings_back).setOnClickListener(v -> Tools.backToMainMenu(requireActivity()));
        for (int i = 0; i < TAB_IDS.length; i++) {
            final int index = i;
            view.findViewById(TAB_IDS[i]).setOnClickListener(v -> selectTab(index, true));
        }
        if (savedInstanceState != null) mTab = savedInstanceState.getInt(KEY_TAB, 0);
        selectTab(mTab, savedInstanceState == null);
    }

    private void selectTab(int tab, boolean loadContent) {
        mTab = tab;
        View root = getView();
        if (root == null) return;
        final int accent = AccentTheme.resolveMain(root.getContext());
        for (int i = 0; i < TAB_IDS.length; i++) {
            TextView t = root.findViewById(TAB_IDS[i]);
            t.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    i == tab ? accent : 0xFF26314A));
        }
        if (!loadContent || getChildFragmentManager().isStateSaved()) return;
        getChildFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.settings_content, fragmentForTab(tab), null)
                .commit();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_TAB, mTab);
    }
}
