package dev.xzyyysh.cheesseyloader.update;

import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import java.io.File;
import java.util.Locale;

import dev.xzyyysh.cheesseyloader.BuildConfig;
import dev.xzyyysh.cheesseyloader.R;

public final class UpdatePrompt {

    private UpdatePrompt() {
    }

    public static AlertDialog show(Fragment fragment, UpdateChecker.Info info, TextView status) {
        AlertDialog dialog = new AlertDialog.Builder(fragment.requireContext())
                .setTitle(R.string.update_available)
                .setMessage(fragment.getString(R.string.update_release_notes, BuildConfig.VERSION_NAME,
                        info.version, info.notes))
                .setNegativeButton(R.string.action_later, (closed, which) -> {
                    UpdateChecker.dismiss(fragment.requireContext(), info);
                    closed.dismiss();
                })
                .setPositiveButton(R.string.action_download, null)
                .create();
        dialog.setOnShowListener(shown -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(clicked -> download(fragment, dialog, info, status)));
        dialog.show();
        return dialog;
    }

    private static void download(Fragment fragment, AlertDialog dialog, UpdateChecker.Info info,
                                 TextView status) {
        Button button = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        button.setEnabled(false);
        dialog.setMessage(fragment.getString(R.string.update_downloading));
        UpdateChecker.download(fragment.requireContext(), info, new UpdateChecker.DownloadCallback() {
            @Override
            public void onProgress(long bytes, long total, long speed) {
                if (!fragment.isAdded() || !dialog.isShowing()) {
                    return;
                }
                String text = total > 0L
                        ? fragment.getString(R.string.update_progress, formatBytes(bytes),
                        formatBytes(total))
                        : formatBytes(bytes);
                if (speed > 0L) {
                    text = fragment.getString(R.string.update_progress_speed, formatBytes(bytes),
                            formatBytes(total), formatSpeed(speed));
                }
                dialog.setMessage(text);
            }

            @Override
            public void onDone(File file) {
                if (!fragment.isAdded()) {
                    return;
                }
                dialog.dismiss();
                if (!UpdateChecker.install(fragment.requireContext(), file)) {
                    message(status, fragment.getString(R.string.update_no_installer));
                }
            }

            @Override
            public void onError(String text) {
                if (!fragment.isAdded()) {
                    return;
                }
                message(status, text);
                if (dialog.isShowing()) {
                    dialog.setMessage(text);
                    button.setEnabled(true);
                }
            }
        });
    }

    private static void message(TextView status, CharSequence text) {
        if (status != null) {
            status.setText(text);
        }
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
}
