package dev.xzyyysh.cheesseyloader.shell;

import android.content.Context;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class AppData {

    private static final Set<String> KEEP = new HashSet<>(Arrays.asList("code_cache", "lib"));

    private AppData() {
    }

    public static long size(Context context) {
        long total = walk(context.getDataDir());
        for (File dir : externalRoots(context)) {
            total += walk(dir);
        }
        return total;
    }

    public static void clear(Context context) {
        deleteChildren(context.getDataDir());
        for (File dir : externalRoots(context)) {
            deleteChildren(dir);
        }
    }

    private static File[] externalRoots(Context context) {
        File[] files = context.getExternalFilesDirs(null);
        File[] roots = new File[files.length];
        for (int index = 0; index < files.length; index++) {
            roots[index] = files[index] == null ? null : files[index].getParentFile();
        }
        return roots;
    }

    private static long walk(File file) {
        if (file == null || !file.exists()) {
            return 0L;
        }
        if (file.isFile()) {
            return file.length();
        }
        File[] children = file.listFiles();
        if (children == null) {
            return 0L;
        }
        long total = 0L;
        for (File child : children) {
            total += walk(child);
        }
        return total;
    }

    private static void deleteChildren(File dir) {
        if (dir == null) {
            return;
        }
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (KEEP.contains(child.getName())) {
                continue;
            }
            delete(child);
        }
    }

    private static void delete(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    delete(child);
                }
            }
        }
        file.delete();
    }
}
