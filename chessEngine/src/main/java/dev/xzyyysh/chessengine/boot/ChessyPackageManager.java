package dev.xzyyysh.chessengine.boot;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ServiceInfo;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import dev.xzyyysh.chessengine.Cheessey;

public final class ChessyPackageManager implements InvocationHandler {

    private final Object original;
    private final PackageManager packageManager;
    private final String frameworkPackage;
    private final ApplicationInfo applicationInfo;
    private final PackageInfo packageInfo;

    private ChessyPackageManager(Object original, PackageManager packageManager, String frameworkPackage,
                                 ApplicationInfo applicationInfo, PackageInfo packageInfo) {
        this.original = original;
        this.packageManager = packageManager;
        this.frameworkPackage = frameworkPackage;
        this.applicationInfo = applicationInfo;
        this.packageInfo = packageInfo;
    }

    public static void install(Context host, String guestApk, ApplicationInfo applicationInfo) {
        try {
            PackageManager packageManager = host.getPackageManager();
            PackageInfo archive = packageManager.getPackageArchiveInfo(guestApk,
                    PackageManager.GET_ACTIVITIES | PackageManager.GET_SERVICES
                            | PackageManager.GET_RECEIVERS | PackageManager.GET_PROVIDERS
                            | PackageManager.GET_PERMISSIONS | PackageManager.GET_META_DATA);
            if (archive == null) {
                Cheessey.e("cannot read chessy package for package manager proxy");
                return;
            }
            archive.packageName = host.getPackageName();
            archive.applicationInfo = applicationInfo;

            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Field field = activityThread.getDeclaredField("sPackageManager");
            field.setAccessible(true);
            Object current = field.get(null);
            if (current == null) {
                Cheessey.e("package manager binder missing");
                return;
            }

            Object proxy = Proxy.newProxyInstance(
                    activityThread.getClassLoader(),
                    new Class<?>[]{Class.forName("android.content.pm.IPackageManager")},
                    new ChessyPackageManager(current, packageManager, host.getPackageName(), applicationInfo, archive));
            field.set(null, proxy);
            replaceCachedBinder(host.getPackageManager(), proxy);
            clearCachedPackageManager(host);
            Cheessey.i("chessy package manager proxy installed for " + host.getPackageName());
        } catch (Throwable throwable) {
            Cheessey.e("cannot install chessy package manager proxy", throwable);
        }
    }

    private static void replaceCachedBinder(PackageManager packageManager, Object proxy) {
        Class<?> current = packageManager.getClass();
        while (current != null) {
            for (Field field : current.getDeclaredFields()) {
                if (!field.getName().startsWith("mPM") && !field.getName().contains("PackageManager")) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    field.set(packageManager, proxy);
                    Cheessey.i("cached binder replaced: " + current.getSimpleName() + "." + field.getName());
                    return;
                } catch (Throwable throwable) {
                    Cheessey.e("cannot replace binder " + field.getName(), throwable);
                }
            }
            current = current.getSuperclass();
        }
        Cheessey.w("no cached binder field found on " + packageManager.getClass().getName());
    }

    private static void clearCachedPackageManager(Context context) {
        Class<?> current = context.getClass();
        while (current != null) {
            try {
                Field field = current.getDeclaredField("mPackageManager");
                field.setAccessible(true);
                field.set(context, null);
                Cheessey.i("cached package manager cleared on " + current.getSimpleName());
                return;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            } catch (Throwable throwable) {
                Cheessey.e("cannot clear cached package manager", throwable);
                return;
            }
        }
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String name = method.getName();
        if (isComponentStateCall(name) && refersToFramework(args)) {
            return method.getReturnType() == int.class ? Integer.valueOf(0) : null;
        }
        if (args != null && args.length > 0 && args[0] instanceof String && frameworkPackage.equals(args[0])) {
            Object answer = answer(name, method, args);
            if (answer != null) {
                return answer;
            }
        }
        if (args != null && args.length > 0 && args[0] instanceof ComponentName
                && frameworkPackage.equals(((ComponentName) args[0]).getPackageName())) {
            Object answer = answerComponent(name, args);
            if (answer != null) {
                return answer;
            }
        }
        try {
            return method.invoke(original, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private Object answer(String name, Method method, Object[] args) {
        switch (name) {
            case "getApplicationInfo":
                return applicationInfo;
            case "getPackageInfo":
                return packageInfo;
            case "getPackageUid":
                return android.os.Process.myUid();
            case "getPackagesForUid":
                return new String[]{frameworkPackage};
            case "getInstallerPackageName":
                return "com.android.vending";
            case "getInstallSourceInfo":
                return null;
            case "isPackageAvailable":
                return true;
            case "getPackageGids":
                return new int[0];
            default:
                return null;
        }
    }

    private boolean refersToFramework(Object[] args) {
        if (args == null || args.length == 0) {
            return false;
        }
        if (args[0] instanceof String) {
            return frameworkPackage.equals(args[0]);
        }
        if (args[0] instanceof ComponentName) {
            return frameworkPackage.equals(((ComponentName) args[0]).getPackageName());
        }
        return false;
    }

    private static boolean isComponentStateCall(String name) {
        return name.startsWith("setComponentEnabledSetting")
                || name.startsWith("getComponentEnabledSetting")
                || name.startsWith("setApplicationEnabledSetting")
                || name.startsWith("getApplicationEnabledSetting")
                || name.startsWith("setSplashScreenTheme");
    }

    private Object answerComponent(String name, Object[] args) {
        ComponentName component = (ComponentName) args[0];
        switch (name) {
            case "getServiceInfo":
                return findService(component.getClassName());
            case "getActivityInfo":
                return findActivity(component.getClassName());
            case "getReceiverInfo":
                return findReceiver(component.getClassName());
            case "getProviderInfo":
                return findProvider(component.getClassName());
            default:
                return null;
        }
    }

    private ServiceInfo findService(String className) {
        if (packageInfo.services == null) {
            return null;
        }
        for (ServiceInfo service : packageInfo.services) {
            if (className.equals(service.name)) {
                service.applicationInfo = applicationInfo;
                return service;
            }
        }
        return null;
    }

    private ActivityInfo findActivity(String className) {
        if (packageInfo.activities == null) {
            return null;
        }
        for (ActivityInfo activity : packageInfo.activities) {
            if (className.equals(activity.name)) {
                activity.applicationInfo = applicationInfo;
                return activity;
            }
        }
        return null;
    }

    private ActivityInfo findReceiver(String className) {
        if (packageInfo.receivers == null) {
            return null;
        }
        for (ActivityInfo receiver : packageInfo.receivers) {
            if (className.equals(receiver.name)) {
                receiver.applicationInfo = applicationInfo;
                return receiver;
            }
        }
        return null;
    }

    private ProviderInfo findProvider(String className) {
        if (packageInfo.providers == null) {
            return null;
        }
        for (ProviderInfo provider : packageInfo.providers) {
            if (className.equals(provider.name)) {
                provider.applicationInfo = applicationInfo;
                return provider;
            }
        }
        return null;
    }

}
