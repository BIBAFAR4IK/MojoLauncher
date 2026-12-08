package git.artdeell.mojo;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.kdt.mcgui.ProgressLayout;

import git.artdeell.mojo.fragments.ElyByLoginFragment;
import git.artdeell.mojo.fragments.LocalLoginFragment;
import git.artdeell.mojo.fragments.MicrosoftLoginFragment;

/**
 * Окно "Добавить аккаунт". Заменяет полноэкранный выбор способа входа:
 * сами способы входа не менялись, это те же экраны, что открывал SelectAuthFragment.
 */
public final class AddAccountDialog {
    private static Dialog sCurrent;

    private AddAccountDialog() {}

    public static void show(FragmentActivity activity) {
        // The "add account" request can arrive twice in a row, so never stack two windows
        if(sCurrent != null && sCurrent.isShowing() && sCurrent.getOwnerActivity() == activity) return;
        if(activity.isFinishing() || activity.isDestroyed()) return;

        final Dialog dialog = new Dialog(activity);
        dialog.setOwnerActivity(activity);
        dialog.setOnDismissListener(d -> {
            if(sCurrent == d) sCurrent = null;
        });
        sCurrent = dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_add_account);

        View license = dialog.findViewById(R.id.add_account_license);
        View offline = dialog.findViewById(R.id.add_account_offline);
        View elyBy = dialog.findViewById(R.id.add_account_elyby);
        View close = dialog.findViewById(R.id.add_account_close);

        // Лицензия = вход через Microsoft, Офлайн = локальный вход по нику
        license.setOnClickListener(v -> launch(dialog, activity,
                MicrosoftLoginFragment.class, MicrosoftLoginFragment.TAG));
        offline.setOnClickListener(v -> launch(dialog, activity,
                LocalLoginFragment.class, LocalLoginFragment.TAG));
        elyBy.setOnClickListener(v -> launch(dialog, activity,
                ElyByLoginFragment.class, ElyByLoginFragment.TAG));
        close.setOnClickListener(v -> dialog.dismiss());

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
            window.setLayout((int) (metrics.widthPixels * 0.6f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
    }

    private static void launch(Dialog dialog, FragmentActivity activity,
                               Class<? extends Fragment> fragmentClass, String fragmentTag) {
        dialog.dismiss();
        if (!ProgressLayout.ensureNoOngoingTasks(activity, ProgressLayout.AUTHENTICATE)) return;
        Tools.swapFragment(activity, fragmentClass, fragmentTag, null);
    }
}
