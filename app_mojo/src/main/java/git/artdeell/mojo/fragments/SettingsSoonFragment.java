package git.artdeell.mojo.fragments;

import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/** Заглушка для вкладок, которые появятся позже */
public class SettingsSoonFragment extends Fragment {
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        TextView text = new TextView(requireContext());
        text.setText("Скоро");
        text.setTextColor(0xFF8A93A8);
        text.setTextSize(16);
        text.setGravity(Gravity.CENTER);
        return text;
    }
}
