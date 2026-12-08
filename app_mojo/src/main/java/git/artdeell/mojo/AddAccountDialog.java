package git.artdeell.mojo;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.kdt.mcgui.ProgressLayout;

import git.artdeell.mojo.extra.ExtraConstants;
import git.artdeell.mojo.extra.ExtraCore;
import git.artdeell.mojo.fragments.ElyByLoginFragment;
import git.artdeell.mojo.fragments.MicrosoftLoginFragment;

import java.util.regex.Pattern;

/**
 * Окно "Добавить аккаунт" поверх главного экрана.
 * Страница 1: Лицензия (Microsoft), Офлайн, Ely.by. Страница 2: создание офлайн-аккаунта по нику.
 */
public final class AddAccountDialog {
    private static final Pattern NICK_PATTERN = Pattern.compile("^[a-zA-Z0-9_]{3,16}$");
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

        final View pageMethods = dialog.findViewById(R.id.page_methods);
        final View pageOffline = dialog.findViewById(R.id.page_offline);
        final EditText nick = dialog.findViewById(R.id.offline_nick);

        final View pageLicense = dialog.findViewById(R.id.page_license);
        final View pageElyBy = dialog.findViewById(R.id.page_elyby);
        final View[] pages = {pageMethods, pageOffline, pageLicense, pageElyBy};

        // Страница 1: выбор способа входа
        dialog.findViewById(R.id.add_account_license).setOnClickListener(v -> showPage(pages, pageLicense));
        dialog.findViewById(R.id.add_account_elyby).setOnClickListener(v -> showPage(pages, pageElyBy));
        dialog.findViewById(R.id.add_account_offline).setOnClickListener(v -> {
            showPage(pages, pageOffline);
            nick.requestFocus();
        });
        dialog.findViewById(R.id.add_account_close).setOnClickListener(v -> dialog.dismiss());

        // Лицензия (Microsoft) и Ely.by: "Назад", "Закрыть" и кнопка входа
        dialog.findViewById(R.id.license_back).setOnClickListener(v -> showPage(pages, pageMethods));
        dialog.findViewById(R.id.license_close).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.license_login).setOnClickListener(v -> launch(dialog, activity,
                MicrosoftLoginFragment.class, MicrosoftLoginFragment.TAG));
        dialog.findViewById(R.id.elyby_back).setOnClickListener(v -> showPage(pages, pageMethods));
        dialog.findViewById(R.id.elyby_close).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.elyby_login).setOnClickListener(v -> launch(dialog, activity,
                ElyByLoginFragment.class, ElyByLoginFragment.TAG));

        // Страница 2
        dialog.findViewById(R.id.offline_back).setOnClickListener(v -> showPage(pages, pageMethods));
        dialog.findViewById(R.id.offline_close).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.offline_create).setOnClickListener(v -> {
            String name = nick.getText().toString();
            if(!NICK_PATTERN.matcher(name).matches()) {
                Tools.dialog(activity,
                        activity.getString(R.string.local_login_bad_username_title),
                        activity.getString(R.string.local_login_bad_username_text));
                return;
            }
            if (!ProgressLayout.ensureNoOngoingTasks(activity, ProgressLayout.AUTHENTICATE)) return;
            ExtraCore.setValue(ExtraConstants.MOJANG_LOGIN_TODO, new String[]{name, ""});
            dialog.dismiss();
        });

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
            window.setLayout((int) (metrics.widthPixels * 0.6f), ViewGroup.LayoutParams.WRAP_CONTENT);
            // Не возвращаем системные панели, пока окно открыто
            window.getDecorView().setSystemUiVisibility(
                    activity.getWindow().getDecorView().getSystemUiVisibility());
        }
        dialog.show();
    }

    /** Показывает одну страницу окна, остальные прячет */
    private static void showPage(View[] pages, View target) {
        for (View page : pages) page.setVisibility(page == target ? View.VISIBLE : View.GONE);
    }

    private static void launch(Dialog dialog, FragmentActivity activity,
                               Class<? extends Fragment> fragmentClass, String fragmentTag) {
        dialog.dismiss();
        if (!ProgressLayout.ensureNoOngoingTasks(activity, ProgressLayout.AUTHENTICATE)) return;
        Tools.swapFragment(activity, fragmentClass, fragmentTag, null);
    }
}
