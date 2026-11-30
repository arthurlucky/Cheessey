package dev.xzyyysh.chessengine.loader;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class ChessyInstaller {

    private static final String ASSET_ROOT = "chessy";
    private static final String ASSET_BASE_APK = "com.chess.apk";
    private static final String ASSET_SPLITS = "splits";
    private static final int BUFFER_SIZE = 64 * 1024;

    private final Context context;
    private final CheesseyPaths paths;

    public ChessyInstaller(Context context, CheesseyPaths paths) {
        this.context = context.getApplicationContext();
        this.paths = paths;
    }

    public boolean importChessy() {
        paths.prepare();
        AssetManager assets = context.getAssets();

        if (!copyAsset(assets, ASSET_ROOT + "/" + ASSET_BASE_APK, paths.getBaseApk())) {
            Cheessey.e("no chessy base apk in assets, folder " + ASSET_ROOT + "/" + ASSET_BASE_APK);
            return false;
        }

        String[] splitAssets = listAssets(assets, ASSET_ROOT + "/" + ASSET_SPLITS);
        for (String split : splitAssets) {
            if (!split.endsWith(".apk")) {
                continue;
            }
            copyAsset(assets, ASSET_ROOT + "/" + ASSET_SPLITS + "/" + split,
                    new File(paths.getSplitsDir(), split));
        }

        return true;
    }

    private String[] listAssets(AssetManager assets, String dir) {
        try {
            String[] entries = assets.list(dir);
            return entries == null ? new String[0] : entries;
        } catch (IOException e) {
            Cheessey.e("cannot list assets " + dir, e);
            return new String[0];
        }
    }

    private boolean copyAsset(AssetManager assets, String assetPath, File target) {
        long assetLength = assetLength(assets, assetPath);
        if (assetLength > 0 && target.isFile() && target.length() == assetLength) {
            Cheessey.i("reused " + target.getName() + " (" + assetLength + " bytes)");
            return true;
        }

        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            Cheessey.e("cannot create " + parent.getAbsolutePath());
            return false;
        }

        File temp = new File(target.getAbsolutePath() + ".tmp");
        try (InputStream input = assets.open(assetPath, AssetManager.ACCESS_STREAMING);
             FileOutputStream output = new FileOutputStream(temp)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            long copied = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
                copied += read;
            }
            output.flush();
            Cheessey.i("copied " + target.getName() + " (" + copied + " bytes)");
        } catch (FileNotFoundException e) {
            Cheessey.w("asset missing: " + assetPath);
            return false;
        } catch (IOException e) {
            Cheessey.e("cannot copy asset " + assetPath, e);
            return false;
        }

        if (target.exists() && !target.delete()) {
            Cheessey.e("cannot replace " + target.getAbsolutePath());
            return false;
        }

        return temp.renameTo(target);
    }

    private long assetLength(AssetManager assets, String assetPath) {
        try (AssetFileDescriptor descriptor = assets.openFd(assetPath)) {
            return descriptor.getLength();
        } catch (IOException e) {
            return -1L;
        }
    }
}
