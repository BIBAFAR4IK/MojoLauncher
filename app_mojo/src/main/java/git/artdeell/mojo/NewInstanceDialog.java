package git.artdeell.mojo;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.res.ResourcesCompat;
import androidx.fragment.app.FragmentActivity;

import com.kdt.mcgui.ProgressLayout;

import git.artdeell.mojo.instances.InstanceInstaller;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.modding.fabric.FabricVersion;
import git.artdeell.mojo.modding.fabric.FabriclikeUtils;
import git.artdeell.mojo.modding.forge.ForgelikeUtils;
import git.artdeell.mojo.tasks.AsyncVersionList;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Окно "Новая сборка" поверх экрана "Мои сборки".
 * Название, версия игры (плитки + поиск + снапшоты), загрузчик, кнопка "Создать".
 * Само создание делают те же куски кода, что и в старых экранах установки.
 */
public final class NewInstanceDialog {
    private static final int LOADER_VANILLA = 0;
    private static final int LOADER_FABRIC = 1;
    private static final int LOADER_QUILT = 2;
    private static final int LOADER_FORGE = 3;
    private static final int LOADER_NEOFORGE = 4;
    private static final String[] LOADER_NAMES = {"Ваниль", "Fabric", "Quilt", "Forge", "NeoForge"};

    /** Сколько плиток версий видно сначала и сколько добавляет каждое нажатие "Ещё" */
    private static final int SHOWN_FIRST = 21;
    private static final int SHOWN_STEP = 42;

    private static final int COLOR_GREEN = 0xFF5CC84E;
    private static Dialog sCurrent;

    private static final class Entry {
        final String id;
        final String type;

        Entry(String id, String type) {
            this.id = id;
            this.type = type;
        }
    }

    private final FragmentActivity mActivity;
    private final Runnable mOnCreated;
    private Dialog mDialog;

    private EditText mName;
    private EditText mSearch;
    private TextView mSelectedLabel;
    private TextView mStatus;
    private TextView mMore;
    private FlowLayout mVersionsFlow;
    private FlowLayout mLoadersFlow;
    private Button mCreate;
    private FrameLayout mSnapToggle;
    private View mSnapKnob;
    private final TextView[] mLoaderChips = new TextView[LOADER_NAMES.length];

    /** Список версий Mojang (null, пока не загрузился) */
    private List<Entry> mAllVersions;
    private boolean mVersionsFailed;
    /** Для каждого загрузчика: на каких версиях игры он работает */
    private final Map<Integer, Set<String>> mLoaderGameVersions = new HashMap<>();

    private int mLoader = LOADER_VANILLA;
    private String mSelectedVersion;
    private boolean mShowOld;
    private String mQuery = "";
    private int mShown = SHOWN_FIRST;
    private boolean mBusy;

    private NewInstanceDialog(FragmentActivity activity, Runnable onCreated) {
        mActivity = activity;
        mOnCreated = onCreated;
    }

    /**
     * @param onCreated вызывается после успешного создания сборки (например, чтобы обновить список)
     */
    public static void show(FragmentActivity activity, Runnable onCreated) {
        if (sCurrent != null && sCurrent.isShowing()) return;
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new NewInstanceDialog(activity, onCreated).open();
    }

    private void open() {
        final Dialog dialog = new Dialog(mActivity);
        mDialog = dialog;
        dialog.setOwnerActivity(mActivity);
        dialog.setOnDismissListener(d -> {
            if (sCurrent == d) sCurrent = null;
        });
        sCurrent = dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_new_instance);

        mName = dialog.findViewById(R.id.ni_name);
        mSearch = dialog.findViewById(R.id.ni_search);
        mSelectedLabel = dialog.findViewById(R.id.ni_selected);
        mStatus = dialog.findViewById(R.id.ni_status);
        mMore = dialog.findViewById(R.id.ni_more);
        mVersionsFlow = dialog.findViewById(R.id.ni_versions);
        mLoadersFlow = dialog.findViewById(R.id.ni_loaders);
        mCreate = dialog.findViewById(R.id.ni_create);
        mSnapToggle = dialog.findViewById(R.id.ni_snap_toggle);
        mSnapKnob = dialog.findViewById(R.id.ni_snap_knob);

        // Плитки загрузчиков
        for (int i = 0; i < LOADER_NAMES.length; i++) {
            final int loader = i;
            TextView chip = makeChip(LOADER_NAMES[i]);
            chip.setOnClickListener(v -> selectLoader(loader));
            mLoadersFlow.addView(chip);
            mLoaderChips[i] = chip;
        }
        styleLoaderChips();

        // Переключатель "Снапшоты и старые"
        mSnapToggle.setOnClickListener(v -> {
            if (mBusy) return;
            mShowOld = !mShowOld;
            mShown = SHOWN_FIRST;
            styleToggle();
            refresh();
        });
        styleToggle();

        // Поиск версии
        mSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                mQuery = s.toString().trim().toLowerCase(Locale.ROOT);
                mShown = SHOWN_FIRST;
                refresh();
            }
        });

        // "Ещё N": добавляем следующую порцию плиток
        mMore.setOnClickListener(v -> {
            mShown += SHOWN_STEP;
            refresh();
        });

        mCreate.setOnClickListener(v -> onCreateClicked());

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            DisplayMetrics metrics = mActivity.getResources().getDisplayMetrics();
            window.setLayout((int) (metrics.widthPixels * 0.54f), (int) (metrics.heightPixels * 0.94f));
            // Не возвращаем системные панели, пока окно открыто
            window.getDecorView().setSystemUiVisibility(
                    mActivity.getWindow().getDecorView().getSystemUiVisibility());
        }

        refresh();
        loadVersions();
        dialog.show();
    }

    // ---------------------------------------------------------------- плитки

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                mActivity.getResources().getDisplayMetrics());
    }

    private TextView makeChip(String text) {
        TextView chip = new TextView(mActivity);
        chip.setText(text);
        chip.setTypeface(ResourcesCompat.getFont(mActivity, R.font.noto_sans_bold));
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(14), dp(9), dp(14), dp(9));
        chip.setBackgroundResource(R.drawable.pixel_panel);
        return chip;
    }

    private void styleChip(TextView chip, boolean selected) {
        chip.setBackgroundTintMode(PorterDuff.Mode.MULTIPLY);
        chip.setBackgroundTintList(ColorStateList.valueOf(selected ? AccentTheme.resolveSoft(mActivity) : 0xFF5A5B64));
        chip.setTextColor(selected ? AccentTheme.resolveMain(mActivity) : 0xFFE6E7EC);
    }

    private void styleLoaderChips() {
        for (int i = 0; i < mLoaderChips.length; i++) {
            styleChip(mLoaderChips[i], i == mLoader);
        }
    }

    private void styleToggle() {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mSnapKnob.getLayoutParams();
        lp.gravity = Gravity.CENTER_VERTICAL | (mShowOld ? Gravity.END : Gravity.START);
        mSnapKnob.setLayoutParams(lp);
        mSnapKnob.setBackgroundColor(mShowOld ? COLOR_GREEN : 0xFFC9C9CF);
    }

    // ---------------------------------------------------------------- список версий

    /** Перерисовывает плитки версий, подпись выбранной версии, статус и кнопку "Создать" */
    private void refresh() {
        boolean loaderLoading = mLoader != LOADER_VANILLA && !mLoaderGameVersions.containsKey(mLoader);

        // Все подходящие версии (без учёта поиска)
        List<String> base = new ArrayList<>();
        if (mAllVersions != null && !loaderLoading) {
            Set<String> supported = mLoader == LOADER_VANILLA ? null : mLoaderGameVersions.get(mLoader);
            for (Entry e : mAllVersions) {
                if (!mShowOld && !"release".equals(e.type)) continue;
                if (supported != null && !supported.contains(e.id)) continue;
                base.add(e.id);
            }
        }
        if (mSelectedVersion == null || !base.contains(mSelectedVersion)) {
            mSelectedVersion = base.isEmpty() ? null : base.get(0);
        }

        // Версии с учётом поиска
        List<String> visible;
        if (mQuery.isEmpty()) {
            visible = base;
        } else {
            visible = new ArrayList<>();
            for (String id : base) {
                if (id.toLowerCase(Locale.ROOT).contains(mQuery)) visible.add(id);
            }
        }

        mSelectedLabel.setText(mSelectedVersion == null ? "—" : mSelectedVersion);

        mVersionsFlow.removeAllViews();
        int count = Math.min(mShown, visible.size());
        for (int i = 0; i < count; i++) {
            final String id = visible.get(i);
            TextView chip = makeChip(id);
            styleChip(chip, id.equals(mSelectedVersion));
            chip.setOnClickListener(v -> {
                if (mBusy) return;
                mSelectedVersion = id;
                refresh();
            });
            mVersionsFlow.addView(chip);
        }

        int rest = visible.size() - count;
        mMore.setVisibility(rest > 0 ? View.VISIBLE : View.GONE);
        mMore.setText("▾  Ещё " + rest);

        String status = null;
        if (mAllVersions == null) {
            status = mVersionsFailed
                    ? "Не удалось загрузить список версий. Проверь интернет и открой окно заново."
                    : "Загружаю список версий…";
        } else if (loaderLoading) {
            status = "Загружаю версии для " + LOADER_NAMES[mLoader] + "…";
        } else if (visible.isEmpty()) {
            status = "Ничего не найдено";
        }
        mStatus.setVisibility(status == null ? View.GONE : View.VISIBLE);
        if (status != null) mStatus.setText(status);

        mCreate.setEnabled(!mBusy && mSelectedVersion != null && !loaderLoading);
    }

    private void loadVersions() {
        new AsyncVersionList().getVersionList(list -> Tools.runOnUiThread(() -> {
            if (!mDialog.isShowing()) return;
            if (list == null || list.versions == null) {
                mVersionsFailed = true;
            } else {
                List<Entry> entries = new ArrayList<>(list.versions.length);
                for (JVersionList.Version v : list.versions) {
                    if (v != null && v.id != null) entries.add(new Entry(v.id, v.type));
                }
                mAllVersions = entries;
            }
            refresh();
        }));
    }

    // ---------------------------------------------------------------- загрузчики

    private void selectLoader(int loader) {
        if (mBusy || loader == mLoader) return;
        mLoader = loader;
        mShown = SHOWN_FIRST;
        styleLoaderChips();
        refresh();
        if (loader != LOADER_VANILLA && !mLoaderGameVersions.containsKey(loader)) {
            loadLoaderVersions(loader);
        }
    }

    /** Узнаём, на каких версиях игры работает загрузчик, и оставляем в списке только их */
    private void loadLoaderVersions(final int loader) {
        MojoApplication.sExecutorService.execute(() -> {
            Set<String> result = null;
            try {
                result = fetchSupported(loader);
            } catch (IOException | RuntimeException e) {
                e.printStackTrace();
            }
            final Set<String> finalResult = result;
            Tools.runOnUiThread(() -> {
                if (!mDialog.isShowing()) return;
                if (finalResult == null) {
                    Toast.makeText(mActivity, "Не удалось загрузить версии для " + LOADER_NAMES[loader],
                            Toast.LENGTH_LONG).show();
                    if (mLoader == loader) {
                        mLoader = LOADER_VANILLA;
                        styleLoaderChips();
                    }
                } else {
                    mLoaderGameVersions.put(loader, finalResult);
                }
                refresh();
            });
        });
    }

    private static Set<String> fetchSupported(int loader) throws IOException {
        Set<String> set = new HashSet<>();
        switch (loader) {
            case LOADER_FABRIC:
            case LOADER_QUILT: {
                FabriclikeUtils utils = loader == LOADER_FABRIC
                        ? FabriclikeUtils.FABRIC_UTILS : FabriclikeUtils.QUILT_UTILS;
                FabricVersion[] versions = utils.downloadGameVersions();
                if (versions == null) return null;
                for (FabricVersion v : versions) {
                    if (v != null && v.version != null) set.add(v.version);
                }
                return set;
            }
            case LOADER_FORGE:
            case LOADER_NEOFORGE: {
                ForgelikeUtils utils = forgelike(loader);
                List<String> raw = utils.downloadVersions();
                if (raw == null) return null;
                for (String v : raw) {
                    try {
                        if (utils.shouldSkipVersion(v)) continue;
                        set.add(utils.processVersionString(v));
                    } catch (RuntimeException ignored) {
                        // странная строка версии: пропускаем
                    }
                }
                return set;
            }
            default:
                return null;
        }
    }

    private static ForgelikeUtils forgelike(int loader) {
        return loader == LOADER_FORGE ? ForgelikeUtils.FORGE_UTILS : ForgelikeUtils.NEOFORGE_UTILS;
    }

    // ---------------------------------------------------------------- создание

    private void onCreateClicked() {
        if (mBusy) return;
        final String version = mSelectedVersion;
        if (version == null) return;
        if (!ProgressLayout.ensureNoOngoingTasks(mActivity)) return;

        final int loader = mLoader;
        final String name = mName.getText().toString().trim();

        mBusy = true;
        mCreate.setText("Создаю…");
        refresh();

        MojoApplication.sExecutorService.execute(() -> {
            try {
                doCreate(loader, version, name);
                Tools.runOnUiThread(() -> {
                    mBusy = false;
                    if (mDialog.isShowing()) mDialog.dismiss();
                    if (mOnCreated != null) mOnCreated.run();
                });
            } catch (IOException | RuntimeException e) {
                Tools.runOnUiThread(() -> {
                    mBusy = false;
                    mCreate.setText("+  Создать");
                    refresh();
                    if (!mActivity.isFinishing()) Tools.showError(mActivity, e);
                });
            }
        });
    }

    private void doCreate(int loader, String gameVersion, String name) throws IOException {
        switch (loader) {
            case LOADER_VANILLA:
                Instances.createInstance(instance -> {
                    if (!name.isEmpty()) instance.name = name;
                    instance.sharedData = true;
                    instance.versionId = gameVersion;
                }, null);
                break;
            case LOADER_FABRIC:
            case LOADER_QUILT:
                createFabricLike(loader == LOADER_FABRIC
                        ? FabriclikeUtils.FABRIC_UTILS : FabriclikeUtils.QUILT_UTILS, gameVersion, name);
                break;
            case LOADER_FORGE:
            case LOADER_NEOFORGE:
                createForgeLike(forgelike(loader), gameVersion, name);
                break;
            default:
                throw new IOException("Unknown loader " + loader);
        }
    }

    private static void createFabricLike(FabriclikeUtils utils, String gameVersion, String name) throws IOException {
        FabricVersion[] loaders = utils.downloadLoaderVersions(gameVersion);
        if (loaders == null || loaders.length == 0) {
            throw new IOException("Нет версий " + utils.getName() + " для " + gameVersion);
        }
        // Список приходит от новых к старым: берём первую стабильную, а если таких нет, самую новую
        String loaderVersion = loaders[0].version;
        for (FabricVersion v : loaders) {
            if (v != null && v.stable) {
                loaderVersion = v.version;
                break;
            }
        }
        final String versionId = utils.install(gameVersion, loaderVersion);
        if (versionId == null) {
            throw new IOException("Не удалось прочитать данные " + utils.getName());
        }
        Instances.createInstance(instance -> {
            instance.name = name.isEmpty() ? utils.getName() : name;
            instance.icon = utils.getIconName();
            instance.versionId = versionId;
        }, versionId);
    }

    private static void createForgeLike(ForgelikeUtils utils, String gameVersion, String name) throws IOException {
        List<String> raw = utils.downloadVersions();
        if (raw == null) throw new IOException("Не удалось загрузить список " + utils.getName());
        // В списке версии идут от старых к новым: берём последнюю подходящую
        String fullVersion = null;
        for (String v : raw) {
            try {
                if (utils.shouldSkipVersion(v)) continue;
                if (gameVersion.equals(utils.processVersionString(v))) fullVersion = v;
            } catch (RuntimeException ignored) {
                // странная строка версии: пропускаем
            }
        }
        if (fullVersion == null) {
            throw new IOException("Нет версий " + utils.getName() + " для " + gameVersion);
        }
        final String selected = fullVersion;
        InstanceInstaller installer;
        ProgressLayout.setProgress(ProgressLayout.INSTALL_MODPACK, 0);
        try {
            installer = utils.createInstaller(selected);
            final InstanceInstaller finalInstaller = installer;
            Instances.createInstance(instance -> {
                instance.name = name.isEmpty() ? utils.getName() : name;
                instance.icon = utils.getIconName();
                instance.installer = finalInstaller;
            }, selected);
        } finally {
            ProgressLayout.clearProgress(ProgressLayout.INSTALL_MODPACK);
        }
        installer.start();
    }
  }
