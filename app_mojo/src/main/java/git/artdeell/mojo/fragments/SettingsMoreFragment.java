package git.artdeell.mojo.fragments;

import static git.artdeell.mojo.Tools.openPath;
import static git.artdeell.mojo.Tools.shareLog;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.kdt.mcgui.ProgressLayout;

import git.artdeell.mojo.CustomControlsActivity;
import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.contracts.OpenDocumentWithExtension;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.utils.FileUtils;

import java.io.File;

/** Вкладка «Ещё»: кнопки, которые раньше были на главном экране */
public class SettingsMoreFragment extends Fragment {
    private final ActivityResultLauncher<Object> mModInstallerLauncher =
            registerForActivityResult(new OpenDocumentWithExtension("jar"), (data) -> {
                if (data != null) Tools.launchModInstaller(requireContext(), data);
            });

    public SettingsMoreFragment() {
        super(R.layout.fragment_settings_more);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        View news = view.findViewById(R.id.news_button);
        news.setOnClickListener(v -> Tools.openURL(requireActivity(), Tools.URL_HOME));
        news.setOnLongClickListener(v -> {
            Tools.swapFragment(requireActivity(), GamepadMapperFragment.class, GamepadMapperFragment.TAG, null);
            return true;
        });
        view.findViewById(R.id.social_media_button).setOnClickListener(
                v -> Tools.openURL(requireActivity(), getString(R.string.social_media_invite)));
        view.findViewById(R.id.custom_control_button).setOnClickListener(
                v -> startActivity(new Intent(requireContext(), CustomControlsActivity.class)));
        view.findViewById(R.id.install_jar_button).setOnClickListener(v -> {
            if (!ProgressLayout.ensureNoOngoingTasks(requireContext())) return;
            mModInstallerLauncher.launch(null);
        });
        view.findViewById(R.id.share_logs_button).setOnClickListener(v -> shareLog(requireContext()));
        view.findViewById(R.id.open_files_button).setOnClickListener(v -> openGameDirectory(v.getContext()));
    }

    private void openGameDirectory(Context context) {
        Instance instance = Instances.loadSelectedInstance();
        if (instance == null) {
            Toast.makeText(context, R.string.no_instance, Toast.LENGTH_LONG).show();
            return;
        }
        File gameDirectory = instance.getGameDirectory();
        if (FileUtils.ensureDirectorySilently(gameDirectory)) {
            openPath(context, gameDirectory, false);
        } else {
            Toast.makeText(context, R.string.gamedir_open_failed, Toast.LENGTH_LONG).show();
        }
    }
}
