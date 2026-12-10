package com.kdt.mcgui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.AppCompatSpinner;
import androidx.core.content.res.ResourcesCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;

import git.artdeell.mojo.MojoApplication;
import git.artdeell.mojo.PlayerSkinLoader;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.authenticator.AuthType;
import git.artdeell.mojo.authenticator.BackgroundLogin;
import git.artdeell.mojo.authenticator.accounts.Accounts;
import git.artdeell.mojo.authenticator.accounts.Account;
import git.artdeell.mojo.authenticator.listener.LoginListener;
import git.artdeell.mojo.extra.ExtraConstants;
import git.artdeell.mojo.extra.ExtraCore;
import git.artdeell.mojo.extra.ExtraListener;
import git.artdeell.mojo.progresskeeper.ProgressKeeper;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Objects;

import fr.spse.extended_view.ExtendedTextView;
import git.artdeell.mojo.R;

public class AccountSpinner extends AppCompatSpinner implements LoginListener, AdapterView.OnItemSelectedListener, ValueAnimator.AnimatorUpdateListener {
    private Adapter mAdapter;
    /* Login progress bar stuff */
    private int mMaxSteps = 5;
    private final ValueAnimator mLoginStepAnimator = ValueAnimator.ofFloat(mMaxSteps);
    private final Paint mLoginBarPaint = new Paint();
    private float mLoginStep;

    class LoginExtraListener implements ExtraListener<String> {
        private final AuthType mAuthType;

        LoginExtraListener(AuthType mAuthType) {
            this.mAuthType = mAuthType;
        }

        @Override
        public boolean onValueSet(String key, @NonNull String value) {
            mLoginBarPaint.setColor(getResources().getColor(R.color.minebutton_color));
            BackgroundLogin backgroundLogin = mAuthType.createAuth();
            backgroundLogin.createAccount(AccountSpinner.this, value);
            return false;
        }
    }

    /* Login listeners */
    private final ExtraListener<String> mMicrosoftLoginListener = new LoginExtraListener(AuthType.MICROSOFT);
    private final ExtraListener<String> mElyByLoginListener = new LoginExtraListener(AuthType.ELY_BY);
    private final ExtraListener<String[]> mMojangLoginListener = (key, value) -> {
        try {
            Account account = Accounts.create(acc-> acc.username = value[0]);
            onLoginDone(account);
        }catch (IOException e) {
            onLoginError(e);
        }
        return false;
    };

    /* Account main menu refresh listener */
    private final ExtraListener<Boolean> mRefreshAccountsListener = (k,v)->{
        reload();
        return false;
    };

    public AccountSpinner(@NonNull Context context, int mode) {
        super(context, mode);
        init();
    }

    public AccountSpinner(@NonNull Context context) {
        super(context);
        init();
    }

    public AccountSpinner(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public AccountSpinner(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    public AccountSpinner(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr, int mode) {
        super(context, attrs, defStyleAttr, mode);
        init();
    }

    public AccountSpinner(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr, int mode, Resources.Theme popupTheme) {
        super(context, attrs, defStyleAttr, mode, popupTheme);
        init();
    }



    private void init() {
        mAdapter = new Adapter(getContext());
        setAdapter(mAdapter);
        setOnItemSelectedListener(this);
        reload();

        setBackgroundResource(R.drawable.account_panel_bg);
        mLoginBarPaint.setColor(getResources().getColor(R.color.minebutton_color));
        mLoginBarPaint.setStrokeWidth(getResources().getDimensionPixelOffset(R.dimen._2sdp));
        mLoginStepAnimator.addUpdateListener(this);
        mLoginStep = mMaxSteps;

        ExtraCore.addExtraListener(ExtraConstants.MOJANG_LOGIN_TODO, mMojangLoginListener);
        ExtraCore.addExtraListener(ExtraConstants.MICROSOFT_LOGIN_TODO, mMicrosoftLoginListener);
        ExtraCore.addExtraListener(ExtraConstants.ELYBY_LOGIN_TODO, mElyByLoginListener);
        ExtraCore.addExtraListener(ExtraConstants.REFRESH_ACCOUNT_SPINNER, mRefreshAccountsListener);
    }

    private void reload() {
        MojoApplication.sExecutorService.execute(()->{
            try {
                Accounts accounts = Accounts.load();
                Tools.runOnUiThread(()->refresh(accounts));
            } catch (IOException e) {
                 throw new RuntimeException(e);
            }
        });
    }

    private void refresh(Accounts accounts) {
        mAdapter.setNotifyOnChange(false);
        mAdapter.clear();
        mAdapter.add(null);
        mAdapter.setNotifyOnChange(true);
        mAdapter.addAll(accounts.accounts);

        if(accounts.accounts.isEmpty()) {
            setSelection(0);
        } else {
            setSelection(accounts.selectionIndex + 1);
            refreshAccount(Objects.requireNonNull((Account) getSelectedItem()));
        }
    }

    private void refreshAccount(Account account) {
        // Wait until all tasks (including other possible login tasks) are done before
        // attempting to refresh the account.
        ProgressKeeper.waitUntilDone(()->{
            // Reload the account data before attempting to refresh (what if it was already refreshed in the background?)
            Account refreshAccount = account.reload();
            if(refreshAccount == null) return;
            AuthType authType = refreshAccount.authType;
            if(authType.requiresLogin() && System.currentTimeMillis() > refreshAccount.expiresAt) {
                authType.createAuth().refreshAccount(this, refreshAccount);
            }
        });
    }

    private void dismissPopup() {
        onDetachedFromWindow();
        onAttachedToWindow();
    }

    private void createAccount() {
        setSelection(0);
        dismissPopup();
        ExtraCore.setValue(ExtraConstants.SELECT_AUTH_METHOD, true);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        // The login progress line is drawn only while logging in (or after an error)
        if(mLoginStep >= mMaxSteps && mLoginBarPaint.getColor() != Color.RED) return;
        float bottom = getHeight() - mLoginBarPaint.getStrokeWidth()/2;
        float lineFillPercent = (mLoginStep / mMaxSteps);
        canvas.drawLine(0, bottom, lineFillPercent * getWidth(), bottom, mLoginBarPaint);
    }

    @Override
    public void onLoginDone(Account account) {
        mLoginStep = mMaxSteps;
        invalidate();

        Toast.makeText(getContext(), R.string.main_login_done, Toast.LENGTH_SHORT).show();
        Accounts.setCurrent(account);
        reload();
    }


    @Override
    public void onLoginError(Throwable errorMessage) {
        mLoginBarPaint.setColor(Color.RED);
        invalidate();

        Context context = getContext();
        if(!(context instanceof Activity)) return;
        if(context instanceof LifecycleOwner) {
            LifecycleOwner lifecycleOwner = (LifecycleOwner) context;
            Lifecycle.State state = lifecycleOwner.getLifecycle().getCurrentState();
            if(state != Lifecycle.State.RESUMED) return;
        }

        Tools.showErrorRemote(errorMessage);
    }

    @Override
    public void onLoginProgress(int step) {
        mLoginStepAnimator.cancel();
        mLoginStepAnimator.setFloatValues(mLoginStep, step);
        mLoginStepAnimator.start();
    }

    @Override
    public void setMaxLoginProgress(int max) {
        mMaxSteps = max;
    }

    @Override
    public void onItemSelected(AdapterView<?> adapterView, View view, int i, long l) {
        Account account = mAdapter.getItem(i);
        if(account == null) {
            if(i == 0) {
                createAccount();
            }else {
                Tools.showError(adapterView.getContext(), new NullPointerException());
            }
            return;
        }
        Accounts.setCurrent(account);
        refreshAccount(account);
        dismissPopup();
    }

    @Override
    public void onNothingSelected(AdapterView<?> adapterView) {}

    @Override
    public void onAnimationUpdate(@NonNull ValueAnimator valueAnimator) {
        mLoginStep = (float)valueAnimator.getAnimatedValue();
        invalidate();
    }

    private class Adapter extends ArrayAdapter<Account> {
        // Flat faces of the accounts, cut from the full skin (the same skin the 3D model on the main screen uses)
        private final HashMap<String, BitmapDrawable> mHeads = new HashMap<>();
        private final HashSet<String> mHeadRequested = new HashSet<>();
        private final LayoutInflater mInflater;


        public Adapter(@NonNull Context context) {
            super(context, R.layout.item_account);
            mInflater = LayoutInflater.from(context);
        }

        /* The closed button: avatar, name and account type */
        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            if(convertView == null || convertView.getId() != R.id.account_chip_root) {
                convertView = mInflater.inflate(R.layout.item_account, parent, false);
            }
            populateChip(convertView, position);
            return convertView;
        }

        /* A row of the opened list */
        @Override
        public View getDropDownView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            if(convertView == null || convertView.getId() != R.id.account_row_root) {
                convertView = mInflater.inflate(R.layout.item_account_row, parent, false);
            }
            populateRow(convertView, position);
            return convertView;
        }

        private void populateChip(View view, int position) {
            ImageView head = view.findViewById(R.id.account_head);
            TextView name = view.findViewById(R.id.account_name);
            TextView subtitle = view.findViewById(R.id.account_subtitle);

            if(position == 0) {
                // "Add account" button
                head.setImageDrawable(getPlusDrawable());
                name.setText("Добавить аккаунт");
                subtitle.setVisibility(View.GONE);
                // React to clicks directly only when there are no accounts yet
                if(getCount() == 1) view.setOnClickListener(v -> createAccount());
                else clearClick(view);
                return;
            }

            Account account = Objects.requireNonNull(getItem(position));
            head.setImageDrawable(getHead(account));
            name.setText(account.username);
            subtitle.setText(getTypeLabel(account));
            subtitle.setVisibility(View.VISIBLE);
            clearClick(view);
        }

        private void populateRow(View view, int position) {
            ImageView head = view.findViewById(R.id.account_head);
            TextView name = view.findViewById(R.id.account_name);
            TextView subtitle = view.findViewById(R.id.account_subtitle);
            TextView selected = view.findViewById(R.id.account_selected);
            ImageView deleteButton = view.findViewById(R.id.delete_account_button);

            if(position == 0) {
                // "Add account" row
                head.setImageDrawable(getPlusDrawable());
                name.setText("Добавить аккаунт");
                subtitle.setVisibility(View.GONE);
                selected.setVisibility(View.GONE);
                deleteButton.setVisibility(View.GONE);
                view.setOnClickListener(v -> createAccount());
                return;
            }

            Account account = Objects.requireNonNull(getItem(position));
            head.setImageDrawable(getHead(account));
            name.setText(account.username);
            subtitle.setText(getTypeLabel(account));
            subtitle.setVisibility(View.VISIBLE);
            selected.setVisibility(position == AccountSpinner.this.getSelectedItemPosition()
                    ? View.VISIBLE : View.GONE);
            deleteButton.setVisibility(View.VISIBLE);
            deleteButton.setOnClickListener((v)->showDeleteDialog(v.getContext(), position));
            clearClick(view);
        }

        /* Rows are reused, so a click listener from the "Add account" row must not survive */
        private void clearClick(View view) {
            view.setOnClickListener(null);
            view.setClickable(false);
        }

        private Drawable getPlusDrawable() {
            return ResourcesCompat.getDrawable(getResources(), R.drawable.ic_add, getContext().getTheme());
        }

        @Nullable
        private Drawable getHead(Account account) {
            String key = account.authType + ":" + account.username;
            BitmapDrawable head = mHeads.get(key);
            if(head != null) return head;

            // The face appears as soon as the skin is loaded (it is saved, so next time it is instant)
            requestHead(account, key);
            return null;
        }

        private BitmapDrawable putHead(String key, Bitmap bitmap) {
            BitmapDrawable drawable = new BitmapDrawable(getResources(), bitmap);
            drawable.setFilterBitmap(false);
            mHeads.put(key, drawable);
            return drawable;
        }

        private void requestHead(Account account, String key) {
            if(!mHeadRequested.add(key)) return;
            PlayerSkinLoader.load(account, skin -> {
                Bitmap face = skin != null ? makeFlatFace(skin) : null;
                if(skin != null) skin.recycle();
                // No skin anywhere: fall back to the head the launcher saved earlier, if there is one
                if(face == null) face = account.getSkinFace();
                if(face == null) return;
                final Bitmap result = face;
                Tools.runOnUiThread(() -> {
                    putHead(key, result);
                    notifyDataSetChanged();
                });
            });
        }

        /* Flat face: the front of the head plus the hat layer on top, like in the game */
        @Nullable
        private Bitmap makeFlatFace(Bitmap skin) {
            int scale = skin.getWidth() / 64; // HD skins are 128, 256...
            if(scale < 1) return null;
            int size = 8 * scale;
            Bitmap face = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(face);
            Rect target = new Rect(0, 0, size, size);
            canvas.drawBitmap(skin, new Rect(8 * scale, 8 * scale, 16 * scale, 16 * scale), target, null);
            canvas.drawBitmap(skin, new Rect(40 * scale, 8 * scale, 48 * scale, 16 * scale), target, null);
            return face;
        }

        private String getTypeLabel(Account account) {
            switch (account.authType) {
                case MICROSOFT: return "Лицензия";
                case ELY_BY: return "Ely.by";
                default: return "Офлайн";
            }
        }

        private void showDeleteDialog(Context context, int position) {
            new AlertDialog.Builder(context)
                    .setMessage(R.string.warning_remove_account)
                    .setPositiveButton(android.R.string.cancel, null)
                    .setNeutralButton(R.string.global_delete, (dialog, which) -> {
                        Account account = getItem(position);
                        Accounts.delete(account);
                        reload();
                    })
                    .show();
        }
    }
}
