package dev.xzyyysh.cheesseyloader.shell;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import dev.xzyyysh.cheesseyloader.BuildConfig;
import dev.xzyyysh.cheesseyloader.R;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SettingsFragment extends Fragment {

    private static final double BYTES_PER_MB = 1048576d;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView sizeText;
    private Button clearButton;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        sizeText = view.findViewById(R.id.app_data_size);
        clearButton = view.findViewById(R.id.app_data_clear);
        clearButton.setOnClickListener(clicked -> confirmClear());
        view.findViewById(R.id.source_repo).setOnClickListener(clicked -> openRepository());
        TextView sourceVersion = view.findViewById(R.id.source_version);
        // fnow hardcoded cuz yes, will add an update checker later
        sourceVersion.setText(getString(R.string.source_version,
                BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE));
        refresh();
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        executor.shutdownNow();
        super.onDestroy();
    }

    private void refresh() {
        if (sizeText == null) {
            return;
        }
        sizeText.setText(R.string.app_data_loading);
        executor.execute(() -> {
            long bytes = AppData.size(requireContext());
            String label = getString(R.string.app_data_size,
                    String.format(Locale.US, "%.1f", bytes / BYTES_PER_MB));
            handler.post(() -> {
                if (sizeText != null) {
                    sizeText.setText(label);
                }
            });
        });
    }

    private void openRepository() {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.source_repo_url)));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException missing) {
            Toast.makeText(requireContext(), R.string.source_repo_missing, Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmClear() {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.app_data_clear_title)
                .setMessage(R.string.app_data_clear_message)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> clear())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void clear() {
        clearButton.setEnabled(false);
        executor.execute(() -> {
            AppData.clear(requireContext());
            long bytes = AppData.size(requireContext());
            String label = getString(R.string.app_data_size,
                    String.format(Locale.US, "%.1f", bytes / BYTES_PER_MB));
            handler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                if (sizeText != null) {
                    sizeText.setText(label);
                }
                if (clearButton != null) {
                    clearButton.setEnabled(true);
                }
                Toast.makeText(requireContext(), R.string.app_data_cleared, Toast.LENGTH_SHORT).show();
            });
        });
    }
}
