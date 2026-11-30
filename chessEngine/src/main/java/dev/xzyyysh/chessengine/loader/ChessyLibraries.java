package dev.xzyyysh.chessengine.loader;

import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ChessyLibraries {

    private static final String LIB_PREFIX = "lib/" + ChessyConfig.REQUIRED_ABI + "/";
    private static final int BUFFER_SIZE = 64 * 1024;

    private final CheesseyPaths paths;
    private final ChessySource source;

    public ChessyLibraries(CheesseyPaths paths, ChessySource source) {
        this.paths = paths;
        this.source = source;
    }

    public int extract() {
        File targetDir = new File(paths.getLibDir(), ChessyConfig.REQUIRED_ABI);
        if (!targetDir.isDirectory() && !targetDir.mkdirs()) {
            Cheessey.e("cannot create library dir " + targetDir.getAbsolutePath());
            return 0;
        }

        File marker = new File(paths.getLibDir(), ChessyConfig.REQUIRED_ABI + ".ready");
        String signature = signature();
        int cached = readMarker(marker, signature, targetDir);
        if (cached > 0) {
            Cheessey.i("chessy libraries reused: " + cached + " in " + targetDir.getAbsolutePath());
            return cached;
        }

        Set<String> extracted = new HashSet<>();
        extractFrom(source.getBaseApk(), targetDir, extracted);
        for (File split : source.getSplits()) {
            extractFrom(split, targetDir, extracted);
        }

        Cheessey.i("chessy libraries ready: " + extracted.size() + " in " + targetDir.getAbsolutePath());
        writeMarker(marker, signature, extracted.size());
        return extracted.size();
    }

    private String signature() {
        StringBuilder builder = new StringBuilder();
        builder.append(ChessyConfig.REQUIRED_ABI).append(':');
        builder.append(source.getBaseApk().length()).append(':');
        for (File split : source.getSplits()) {
            builder.append(split.length()).append(',');
        }
        return builder.toString();
    }

    private int readMarker(File marker, String signature, File targetDir) {
        if (!marker.isFile()) {
            return 0;
        }
        try {
            String content = new String(java.nio.file.Files.readAllBytes(marker.toPath())).trim();
            String[] parts = content.split("\\|");
            if (parts.length != 2 || !signature.equals(parts[0])) {
                return 0;
            }
            int count = Integer.parseInt(parts[1]);
            String[] files = targetDir.list();
            if (files == null || files.length < count) {
                return 0;
            }
            return count;
        } catch (Throwable throwable) {
            Cheessey.d("cannot read library marker: " + throwable);
            return 0;
        }
    }

    private void writeMarker(File marker, String signature, int count) {
        try {
            java.nio.file.Files.write(marker.toPath(), (signature + "|" + count).getBytes());
        } catch (Throwable throwable) {
            Cheessey.d("cannot write library marker: " + throwable);
        }
    }

    private void extractFrom(File apk, File targetDir, Set<String> extracted) {
        try (ZipFile zip = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String entryName = entry.getName();
                if (!entryName.startsWith(LIB_PREFIX) || !entryName.endsWith(".so")) {
                    continue;
                }
                String libraryName = entryName.substring(LIB_PREFIX.length());
                if (libraryName.contains("/") || extracted.contains(libraryName)) {
                    continue;
                }
                if (writeLibrary(zip, entry, new File(targetDir, libraryName))) {
                    extracted.add(libraryName);
                }
            }
        } catch (IOException e) {
            Cheessey.e("cannot read " + apk.getName(), e);
        }
    }

    private boolean writeLibrary(ZipFile zip, ZipEntry entry, File target) {
        if (target.isFile() && target.length() == entry.getSize()) {
            Cheessey.d("reused lib " + target.getName() + " (" + entry.getSize() + " bytes)");
            return true;
        }

        File temp = new File(target.getAbsolutePath() + ".tmp");
        try (InputStream input = zip.getInputStream(entry);
             FileOutputStream output = new FileOutputStream(temp)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            long copied = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
                copied += read;
            }
            output.flush();
            Cheessey.d("extracted lib " + target.getName() + " (" + copied + " bytes)");
        } catch (IOException e) {
            Cheessey.e("cannot extract " + entry.getName(), e);
            return false;
        }

        if (target.exists() && !target.delete()) {
            Cheessey.e("cannot replace " + target.getAbsolutePath());
            return false;
        }

        if (!temp.renameTo(target)) {
            Cheessey.e("cannot publish " + target.getAbsolutePath());
            return false;
        }

        target.setReadable(true, false);
        return true;
    }
}
