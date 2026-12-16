package dev.xzyyysh.cheessey.lspatch;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import dalvik.system.DexClassLoader;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPatch entry point.
 *
 * <p>The module is embedded into the real Chess.com APK. LSPatch preloads the module dex, so
 * this class only has to locate the module APK, extract its native libraries once, create a
 * child class loader with a native-library search path, and hand lifecycle events to the
 * implementation. Keeping the implementation behind a child class loader means the target app
 * does not need to know about this module's native libraries.</p>
 */
public final class LSPatchEntry implements IXposedHookLoadPackage {

    private static final String TARGET = "com.chess";
    private static final String IMPLEMENTATION = "dev.xzyyysh.cheessey.lspatch.LSPatchModule";
    private static final String ABI = "arm64-v8a";
    private static final String TAG = "CheesseyLSPatch";

    private static volatile Method activityMethod;
    private static volatile Method startMethod;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !TARGET.equals(lpparam.packageName)) {
            return;
        }
        try {
            HiddenApiBypass.addHiddenApiExemptions("");
        } catch (Throwable ignored) {
        }

        Log.i(TAG, "handleLoadPackage " + lpparam.packageName);
        try {
            String moduleApk = moduleApk(LSPatchEntry.class.getClassLoader());
            Log.i(TAG, "module apk " + moduleApk);
            if (moduleApk == null) {
                XposedBridge.log("LucyGreet LSPatch: module APK path not found");
                return;
            }
            File data = new File(lpparam.appInfo.dataDir);
            File cache = new File(data, "code_cache/chessy_lspatch");
            File dexOut = new File(cache, "dex");
            File libs = new File(cache, "lib/" + ABI);
            if (!dexOut.isDirectory() && !dexOut.mkdirs()) {
                XposedBridge.log("LucyGreet LSPatch: cannot create " + dexOut);
                return;
            }
            if (!libs.isDirectory() && !libs.mkdirs()) {
                XposedBridge.log("LucyGreet LSPatch: cannot create " + libs);
                return;
            }
            extractLibraries(new File(moduleApk), libs);
            Log.i(TAG, "module libraries extracted to " + libs);

            DexClassLoader loader = new DexClassLoader(moduleApk, dexOut.getAbsolutePath(),
                    libs.getAbsolutePath(), lpparam.classLoader);
            Class<?> implementation = Class.forName(IMPLEMENTATION, true, loader);
            Log.i(TAG, "implementation loaded");
            startMethod = implementation.getMethod("start", String.class, String.class);
            activityMethod = implementation.getMethod("onActivity", Activity.class, String.class);
            startMethod.invoke(null, moduleApk, libs.getAbsolutePath());
            Log.i(TAG, "implementation started");
            XposedBridge.log("LucyGreet LSPatch: module loaded from " + moduleApk);
            hookActivities();
            Log.i(TAG, "activity hooks installed");
        } catch (Throwable throwable) {
            Log.e(TAG, "startup failed", throwable);
            XposedBridge.log("LucyGreet LSPatch: startup failed");
            XposedBridge.log(throwable);
        }
    }

    private static void hookActivities() {
        XposedBridge.hookAllMethods(Activity.class, "onCreate", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                dispatch(param.thisObject, "create");
            }
        });
        XposedBridge.hookAllMethods(Activity.class, "onResume", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                dispatch(param.thisObject, "resume");
            }
        });
        XposedBridge.hookAllMethods(Activity.class, "onDestroy", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                dispatch(param.thisObject, "destroy");
            }
        });
    }

    private static void dispatch(Object activity, String phase) {
        if (!(activity instanceof Activity)) {
            return;
        }
        try {
            Method method = activityMethod;
            if (method != null) {
                method.invoke(null, activity, phase);
            }
        } catch (Throwable throwable) {
            XposedBridge.log("LucyGreet LSPatch: " + phase + " failed");
            XposedBridge.log(throwable);
        }
    }

    private static void extractLibraries(File apk, File target) {
        String prefix = "lib/" + ABI + "/";
        try (ZipFile zip = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.startsWith(prefix) || !name.endsWith(".so")) {
                    continue;
                }
                String fileName = name.substring(prefix.length());
                if (fileName.isEmpty() || fileName.contains("/")) {
                    continue;
                }
                File output = new File(target, fileName);
                if (output.isFile() && output.length() == entry.getSize()) {
                    output.setReadable(true, false);
                    output.setExecutable(true, false);
                    continue;
                }
                File temp = new File(output.getAbsolutePath() + ".tmp");
                try (InputStream input = zip.getInputStream(entry);
                     FileOutputStream stream = new FileOutputStream(temp)) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        stream.write(buffer, 0, read);
                    }
                    stream.flush();
                }
                if (output.exists() && !output.delete()) {
                    continue;
                }
                if (!temp.renameTo(output)) {
                    continue;
                }
                output.setReadable(true, false);
                output.setExecutable(true, false);
            }
        } catch (Throwable throwable) {
            Log.e(TAG, "library extraction failed", throwable);
            XposedBridge.log("LucyGreet LSPatch: library extraction failed");
            XposedBridge.log(throwable);
        }
    }

    /**
     * Find the APK that contains this module. LSPatch loads legacy modules from the original
     * module APK, but the path is not exposed through the Xposed API. The resource URL and the
     * BaseDexClassLoader path list are both checked because loader versions differ slightly.
     */
    private static String moduleApk(ClassLoader loader) {
        try {
            URL url = loader.getResource("assets/xposed_init");
            String path = apkFromUrl(url == null ? null : url.toString());
            if (path != null) {
                return path;
            }
        } catch (Throwable ignored) {
        }
        try {
            java.security.CodeSource source = LSPatchEntry.class.getProtectionDomain().getCodeSource();
            if (source != null && source.getLocation() != null) {
                String path = apkFromUrl(source.getLocation().toString());
                if (path != null) {
                    return path;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Field pathListField = Class.forName("dalvik.system.BaseDexClassLoader", false, loader)
                    .getDeclaredField("pathList");
            pathListField.setAccessible(true);
            Object pathList = pathListField.get(loader);
            Field elementsField = pathList.getClass().getDeclaredField("dexElements");
            elementsField.setAccessible(true);
            Object[] elements = (Object[]) elementsField.get(pathList);
            for (Object element : elements) {
                try {
                    Field dexFileField = element.getClass().getDeclaredField("dexFile");
                    dexFileField.setAccessible(true);
                    Object dexFile = dexFileField.get(element);
                    if (dexFile == null) {
                        continue;
                    }
                    Method getName = dexFile.getClass().getMethod("getName");
                    Object value = getName.invoke(dexFile);
                    String path = apkFromUrl(value == null ? null : value.toString());
                    if (path != null) {
                        return path;
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String apkFromUrl(String value) {
        if (value == null) {
            return null;
        }
        String text = value;
        if (text.startsWith("jar:file:")) {
            text = text.substring("jar:file:".length());
        } else if (text.startsWith("file:")) {
            text = text.substring("file:".length());
        } else if (text.startsWith("zipfile:")) {
            text = text.substring("zipfile:".length());
        } else {
            return null;
        }
        int end = text.indexOf("!/");
        if (end >= 0) {
            text = text.substring(0, end);
        }
        int query = text.indexOf('?');
        if (query >= 0) {
            text = text.substring(0, query);
        }
        try {
            String decoded = java.net.URLDecoder.decode(text, "UTF-8");
            File file = new File(decoded);
            return file.isFile() ? file.getAbsolutePath() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
