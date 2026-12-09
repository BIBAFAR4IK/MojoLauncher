package git.artdeell.mojo.fragments;

import static git.artdeell.mojo.Tools.openPath;
import static git.artdeell.mojo.Tools.shareLog;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.kdt.mcgui.ProgressLayout;
import com.kdt.mcgui.mcVersionSpinner;

import git.artdeell.mojo.CustomControlsActivity;
import git.artdeell.mojo.MojoApplication;
import git.artdeell.mojo.PlayerSkinLoader;
import git.artdeell.mojo.SkinModelView;
import git.artdeell.mojo.authenticator.accounts.Account;
import git.artdeell.mojo.authenticator.accounts.Accounts;
import git.artdeell.mojo.prefs.LauncherPreferences;
import git.artdeell.mojo.NewsBanner;
import git.artdeell.mojo.R;

import git.artdeell.mojo.Tools;
import git.artdeell.mojo.contracts.OpenDocumentWithExtension;
import git.artdeell.mojo.extra.ExtraConstants;
import git.artdeell.mojo.extra.ExtraCore;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.utils.FileUtils;

import java.io.File;

public class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";

    private mcVersionSpinner mVersionSpinner;
    private Button mPlayButton;

    /** Ключ, под которым лаунчер хранит выбранный аккаунт (тот же, что внутри Accounts) */
    private static final String SELECTED_ACCOUNT_KEY = "selected_account_file";
    private SkinModelView mSkinView;
    private int mSkinRequest;
    private String mSkinAccountKey;
    private final SharedPreferences.OnSharedPreferenceChangeListener mAccountListener = (prefs, key) -> {
        if (SELECTED_ACCOUNT_KEY.equals(key)) loadSkin();
    };

    public MainMenuFragment(){
        super(R.layout.fragment_launcher);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mSkinView = view.findViewById(R.id.skin_model);
        loadSkin();
        NewsBanner.attach(view.findViewById(R.id.card_news));
        mPlayButton = view.findViewById(R.id.play_button);
        mPlayButton.setBackgroundResource(R.drawable.play_button_background);
        mVersionSpinner = view.findViewById(R.id.mc_version_spinner);

        mPlayButton.setOnClickListener(v -> ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true));
        View.OnClickListener soon = v -> Toast.makeText(requireContext(), "Скоро", Toast.LENGTH_SHORT).show();
        view.findViewById(R.id.card_shop).setOnClickListener(soon);
        view.findViewById(R.id.card_skin).setOnClickListener(soon);
        view.findViewById(R.id.card_friends).setOnClickListener(soon);




    }

    @Override
    public void onResume() {
        super.onResume();
        // Сбрасываем "залипшее" состояние кнопки Играть после возврата с других экранов
        if (mPlayButton != null) {
            mPlayButton.setPressed(false);
            mPlayButton.setEnabled(true);
            mPlayButton.refreshDrawableState();
            mPlayButton.jumpDrawablesToCurrentState();
        }
        ExtraCore.setValue(ExtraConstants.REFRESH_ACCOUNT_SPINNER, true);
    }

    @Override
    public void onStart() {
        super.onStart();
        // Аккаунт могли сменить, пока мы были на другом экране
        String current = LauncherPreferences.DEFAULT_PREF.getString(SELECTED_ACCOUNT_KEY, "");
        if (!current.equals(mSkinAccountKey)) loadSkin();
        LauncherPreferences.DEFAULT_PREF.registerOnSharedPreferenceChangeListener(mAccountListener);
    }

    @Override
    public void onStop() {
        LauncherPreferences.DEFAULT_PREF.unregisterOnSharedPreferenceChangeListener(mAccountListener);
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        mSkinView = null;
        mSkinRequest++;
        super.onDestroyView();
    }

    /** Грузит скин выбранного аккаунта в фоне и показывает его на 3D-персонаже */
    private void loadSkin() {
        if (mSkinView == null) return;
        final int request = ++mSkinRequest;
        mSkinAccountKey = LauncherPreferences.DEFAULT_PREF.getString(SELECTED_ACCOUNT_KEY, "");
        MojoApplication.sExecutorService.execute(() -> {
            Account account = Accounts.getCurrent();
            PlayerSkinLoader.load(account, bitmap -> Tools.runOnUiThread(() -> {
                if (request != mSkinRequest || mSkinView == null) return;
                mSkinView.setSkin(bitmap);
            }));
        });
    }
}
