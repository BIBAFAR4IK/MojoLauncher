package git.artdeell.mojo.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import git.artdeell.mojo.AccentTheme;
import git.artdeell.mojo.MojoApplication;
import git.artdeell.mojo.NewInstanceDialog;
import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.instances.DisplayInstance;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.instances.InstanceIconProvider;
import git.artdeell.mojo.instances.Instances;

import java.io.IOException;
import java.util.Locale;

/**
 * Экран "Мои сборки": открывается по нажатию на кнопку выбора версии.
 * Показывает карточки всех сборок, нажатие выбирает сборку и возвращает в лобби.
 */
public class InstanceLibraryFragment extends Fragment {
    public static final String TAG = "InstanceLibraryFragment";

    private LibraryAdapter mAdapter;

    public InstanceLibraryFragment() {
        super(R.layout.fragment_instance_library);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mAdapter = new LibraryAdapter();

        GridView grid = view.findViewById(R.id.library_grid);
        grid.setAdapter(mAdapter);
        grid.setOnItemClickListener((parent, v, position, id) -> {
            if (position == 0) {
                openNewInstance();
                return;
            }
            DisplayInstance instance = mAdapter.getInstance(position);
            if (instance == null) return;
            Instances.setSelectedInstance(instance);
            Tools.backToMainMenu(requireActivity());
        });

        view.findViewById(R.id.library_back).setOnClickListener(v -> Tools.backToMainMenu(requireActivity()));
        view.findViewById(R.id.library_new_build).setOnClickListener(v -> openNewInstance());
    }

    @Override
    public void onResume() {
        super.onResume();
        reload();
    }

    /** Читаем список сборок в фоне, как это делает выбор версии */
    private void reload() {
        MojoApplication.sExecutorService.execute(() -> {
            try {
                final Instances instances = Instances.loadDisplay();
                Tools.runOnUiThread(() -> {
                    if (mAdapter != null) mAdapter.setInstances(instances);
                });
            } catch (IOException e) {
                Tools.runOnUiThread(() -> {
                    if (getContext() != null) Tools.showError(getContext(), e);
                });
            }
        });
    }

    /** Открываем окно "Новая сборка"; после создания обновляем список */
    private void openNewInstance() {
        NewInstanceDialog.show(requireActivity(), this::reload);
    }

    /** Кнопка "...": открываем существующий редактор этой сборки */
    private void openInstanceMenu(DisplayInstance instance) {
        Instances.setSelectedInstance(instance);
        Tools.swapFragment(requireActivity(), InstanceEditorFragment.class,
                InstanceEditorFragment.TAG, null);
    }

    /** Подпись вида "Fabric · 26.3" или "Ваниль · 1.21". Только для показа на карточке. */
    private String describeVersion(String versionId) {
        if (versionId == null) return "";
        String lower = versionId.toLowerCase(Locale.ROOT);
        if (Instance.VERSION_LATEST_RELEASE.equalsIgnoreCase(versionId)) {
            return "Ваниль · последний релиз";
        }
        if (Instance.VERSION_LATEST_SNAPSHOT.equalsIgnoreCase(versionId)) {
            return "Ваниль · последний снапшот";
        }
        if (lower.startsWith("fabric-loader-")) return "Fabric · " + lastPart(versionId);
        if (lower.startsWith("quilt-loader-")) return "Quilt · " + lastPart(versionId);
        if (lower.contains("forge") || lower.contains("optifine")) return versionId;
        return "Ваниль · " + versionId;
    }

    private static String lastPart(String versionId) {
        int dash = versionId.lastIndexOf('-');
        return dash >= 0 && dash < versionId.length() - 1 ? versionId.substring(dash + 1) : versionId;
    }

    private class LibraryAdapter extends BaseAdapter {
        private static final int TYPE_NEW = 0;
        private static final int TYPE_INSTANCE = 1;

        private Instances mInstances;

        void setInstances(Instances instances) {
            mInstances = instances;
            notifyDataSetChanged();
        }

        /** Позиция 0 занята карточкой "Новая сборка", сборки идут дальше */
        DisplayInstance getInstance(int position) {
            if (mInstances == null) return null;
            int index = position - 1;
            if (index < 0 || index >= mInstances.list.size()) return null;
            return mInstances.list.get(index);
        }

        @Override
        public int getCount() {
            return 1 + (mInstances == null ? 0 : mInstances.list.size());
        }

        @Override
        public Object getItem(int position) {
            return getInstance(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int position) {
            return position == 0 ? TYPE_NEW : TYPE_INSTANCE;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (position == 0) {
                if (convertView == null) {
                    convertView = inflater.inflate(R.layout.item_library_new, parent, false);
                }
                return convertView;
            }

            if (convertView == null) {
                convertView = inflater.inflate(R.layout.item_library_instance, parent, false);
            }
            final DisplayInstance instance = getInstance(position);
            if (instance == null) return convertView;

            ImageView icon = convertView.findViewById(R.id.library_card_icon);
            TextView name = convertView.findViewById(R.id.library_card_name);
            TextView subtitle = convertView.findViewById(R.id.library_card_subtitle);
            TextView menu = convertView.findViewById(R.id.library_card_menu);
            View bottom = convertView.findViewById(R.id.library_card_bottom);

            icon.setImageDrawable(InstanceIconProvider.fetchIcon(convertView.getResources(), instance));

            String title = Tools.validOrNullString(instance.name);
            if (title == null) title = Tools.validOrNullString(instance.versionId);
            name.setText(title == null ? "" : title);
            subtitle.setText(describeVersion(Tools.validOrNullString(instance.versionId)));

            boolean selected = (position - 1) == mInstances.selectedIndex;
            bottom.setBackgroundColor(selected ? AccentTheme.resolveCardTint(convertView.getContext()) : 0xFF23283A);

            menu.setOnClickListener(v -> openInstanceMenu(instance));
            return convertView;
        }
    }
    }
