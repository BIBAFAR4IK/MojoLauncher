package git.artdeell.mojo;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.res.ResourcesCompat;

import git.artdeell.mojo.authenticator.accounts.Account;
import git.artdeell.mojo.authenticator.accounts.Accounts;

/** Экран загрузки: логотип, "С возвращением, ник" и полоска. Показывается один раз при запуске. */
public final class SplashOverlay {
    private static final int SHOW_MS = 1700;
    private static final int FADE_MS = 350;

    private SplashOverlay() {}

    public static void show(Activity activity) {
        float d = activity.getResources().getDisplayMetrics().density;

        String greeting = "Добро пожаловать";
        try {
            Account acc = Accounts.getCurrent();
            if (acc != null && acc.username != null && !acc.username.equals("0")) {
                greeting = "С возвращением, " + acc.username;
            }
        } catch (Exception ignored) {
        }

        Typeface bold = null;
        try {
            bold = ResourcesCompat.getFont(activity, R.font.noto_sans_bold);
        } catch (Exception ignored) {
        }

        FrameLayout root = new FrameLayout(activity);
        root.setBackgroundColor(Color.parseColor("#0E1320"));
        root.setClickable(true); // не пропускаем нажатия на экран под заставкой

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);

        ImageView logo = new ImageView(activity);
        logo.setImageResource(R.drawable.logo_mogger);
        column.addView(logo, new LinearLayout.LayoutParams((int) (130 * d), (int) (130 * d)));

        TextView title = new TextView(activity);
        title.setText("Mogger Launcher");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        if (bold != null) title.setTypeface(bold);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = (int) (8 * d);
        column.addView(title, tp);

        TextView hello = new TextView(activity);
        hello.setText(greeting);
        hello.setTextColor(AccentTheme.resolveLight(activity));
        hello.setTextSize(15);
        if (bold != null) hello.setTypeface(bold);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.topMargin = (int) (4 * d);
        column.addView(hello, hp);

        FrameLayout track = new FrameLayout(activity);
        track.setBackgroundColor(Color.parseColor("#26314A"));
        final View fill = new View(activity);
        fill.setBackgroundColor(AccentTheme.resolveMain(activity));
        final int trackWidth = (int) (220 * d);
        track.addView(fill, new FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(trackWidth, (int) (8 * d));
        bp.topMargin = (int) (16 * d);
        column.addView(track, bp);

        root.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        activity.addContentView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ValueAnimator bar = ValueAnimator.ofInt(0, trackWidth);
        bar.setDuration(SHOW_MS);
        bar.addUpdateListener(a -> {
            ViewGroup.LayoutParams lp = fill.getLayoutParams();
            lp.width = (int) a.getAnimatedValue();
            fill.setLayoutParams(lp);
        });
        bar.start();

        root.postDelayed(() -> root.animate().alpha(0f).setDuration(FADE_MS).withEndAction(() -> {
            ViewGroup parent = (ViewGroup) root.getParent();
            if (parent != null) parent.removeView(root);
        }).start(), SHOW_MS);
    }
}
