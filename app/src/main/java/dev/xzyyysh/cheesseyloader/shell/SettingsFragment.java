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
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import dev.xzyyysh.cheessey.CheesseyDebug;
import dev.xzyyysh.cheesseyloader.BuildConfig;
import dev.xzyyysh.cheesseyloader.R;
import dev.xzyyysh.cheesseyloader.update.UpdateChecker;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;

import java.io.File;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SettingsFragment extends Fragment {

    private static final double BYTES_PER_MB = 1048576d;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView sizeText;
    private TextView updateText;
    private Button clearButton;
    private Button checkButton;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        sizeText = view.findViewById(R.id.app_data_size);
        updateText = view.findViewById(R.id.source_update);
        clearButton = view.findViewById(R.id.app_data_clear);
        checkButton = view.findViewById(R.id.source_check);
        clearButton.setOnClickListener(clicked -> confirmClear());
        checkButton.setOnClickListener(clicked -> checkForUpdates());
        view.findViewById(R.id.source_repo).setOnClickListener(clicked -> openRepository());
        Switch debug = view.findViewById(R.id.dev_debug_logs);
        File marker = new File(CheesseyPaths.of(requireContext()).getRoot(), "debug_logs");
        debug.setChecked(CheesseyDebug.enabled(marker));
        debug.setOnCheckedChangeListener((buttonView, checked) -> CheesseyDebug.set(marker, checked));
        Spinner theme = view.findViewById(R.id.appearance_theme);
        ArrayAdapter<CharSequence> themes = ArrayAdapter.createFromResource(requireContext(),
                R.array.chessy_theme_entries, R.layout.chessy_spinner_item);
        themes.setDropDownViewResource(R.layout.chessy_spinner_dropdown_item);
        theme.setAdapter(themes);
        theme.setSelection(ChessyTheme.index(requireContext()), false);
        theme.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View selected, int position, long id) {
                ChessyTheme.saveAndFade(requireActivity(), ChessyTheme.mode(position));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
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

    private void checkForUpdates() {
        if (checkButton == null || updateText == null) {
            return;
        }
        checkButton.setEnabled(false);
        checkButton.setText(R.string.source_checking);
        updateText.setText(R.string.source_checking);
        UpdateChecker.checkNow(requireContext(), new UpdateChecker.CheckCallback() {
            @Override
            public void onUpdate(UpdateChecker.Info info) {
                if (!isAdded()) {
                    return;
                }
                checkButton.setText(R.string.source_check);
                checkButton.setEnabled(true);
                updateText.setText(getString(R.string.source_update_available, info.version));
                showUpdateDialog(info);
            }

            @Override
            public void onLatest() {
                if (!isAdded()) {
                    return;
                }
                checkButton.setText(R.string.source_check);
                checkButton.setEnabled(true);
                updateText.setText(R.string.source_up_to_date);
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) {
                    return;
                }
                checkButton.setText(R.string.source_check);
                checkButton.setEnabled(true);
                updateText.setText(message);
            }
        });
    }

    private void showUpdateDialog(UpdateChecker.Info info) {
        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.update_available)
                .setMessage(getString(R.string.update_release_notes, BuildConfig.VERSION_NAME,
                        info.version, info.notes))
                .setNegativeButton(R.string.action_later, (closed, which) -> {
                    UpdateChecker.dismiss(requireContext(), info);
                    closed.dismiss();
                })
                .setPositiveButton(R.string.action_download, null)
                .create();
        dialog.setOnShowListener(shown -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(clicked -> startDownload(dialog, info)));
        dialog.show();
    }

    private void startDownload(AlertDialog dialog, UpdateChecker.Info info) {
        Button download = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        download.setEnabled(false);
        dialog.setMessage(getString(R.string.update_downloading));
        UpdateChecker.download(requireContext(), info, new UpdateChecker.DownloadCallback() {
            @Override
            public void onProgress(long bytes, long total, long speed) {
                if (!isAdded() || !dialog.isShowing()) {
                    return;
                }
                String text = total > 0L
                        ? getString(R.string.update_progress, formatBytes(bytes), formatBytes(total))
                        : formatBytes(bytes);
                if (speed > 0L) {
                    text = getString(R.string.update_progress_speed, formatBytes(bytes),
                            formatBytes(total), formatSpeed(speed));
                }
                dialog.setMessage(text);
            }

            @Override
            public void onDone(File file) {
                if (!isAdded()) {
                    return;
                }
                dialog.dismiss();
                if (!UpdateChecker.install(requireContext(), file) && updateText != null) {
                    updateText.setText(R.string.update_no_installer);
                }
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) {
                    return;
                }
                updateText.setText(message);
                if (dialog.isShowing()) {
                    dialog.setMessage(message);
                    download.setEnabled(true);
                }
            }
        });
    }

    private static String formatBytes(long value) {
        if (value < 1024L) {
            return value + " B";
        }
        if (value < 1024L * 1024L) {
            return String.format(Locale.US, "%.1f KB", value / 1024d);
        }
        return String.format(Locale.US, "%.1f MB", value / (1024d * 1024d));
    }

    private static String formatSpeed(long value) {
        return formatBytes(value) + "/s";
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
