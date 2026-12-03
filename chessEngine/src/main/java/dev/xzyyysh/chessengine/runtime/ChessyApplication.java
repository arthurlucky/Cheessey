package dev.xzyyysh.chessengine.runtime;

import android.app.Application;
import android.content.Context;
import android.content.ContextWrapper;
import dev.xzyyysh.chessengine.Cheessey;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class ChessyApplication {

    private static final Field BASE;

    static {
        Field base = null;
        try {
            base = ContextWrapper.class.getDeclaredField("mBase");
            base.setAccessible(true);
        } catch (Throwable throwable) {
            Cheessey.e("cannot access ContextWrapper.mBase", throwable);
        }
        BASE = base;
    }

    private final Application application;

    private ChessyApplication(Application application) {
        this.application = application;
    }

    public static ChessyApplication create(ChessyContext context, ClassLoader classLoader, String className) {
        if (className == null) {
            Cheessey.e("chessy application class name missing");
            return null;
        }

        try {
            Class<?> applicationClass = classLoader.loadClass(className);
            Application application = (Application) applicationClass.getConstructor().newInstance();
            attachBaseContext(application, context);
            Cheessey.i("chessy application attached: " + className);
            return new ChessyApplication(application);
        } catch (Throwable throwable) {
            Cheessey.e("cannot create chessy application " + className, throwable);
            return null;
        }
    }

    private static void attachBaseContext(Application application, Context context) throws Exception {
        Method method = ContextWrapper.class.getDeclaredMethod("attachBaseContext", Context.class);
        method.setAccessible(true);
        if (BASE != null) {
            BASE.set(application, null);
        }
        method.invoke(application, context);
    }

    public static boolean rebase(Application application, Object activityThread, Object loadedApk) {
        if (application == null || activityThread == null || loadedApk == null) {
            return false;
        }
        Object context = appContext(activityThread, loadedApk);
        if (context == null) {
            Cheessey.e("chessy application keeps wrapper context");
            return false;
        }
        try {
            attachBaseContext(application, (Context) context);
            Cheessey.i("chessy application rebased on " + context.getClass().getName());
            return true;
        } catch (Throwable throwable) {
            Cheessey.e("cannot rebase chessy application", throwable);
            return false;
        }
    }

    private static Object appContext(Object activityThread, Object loadedApk) {
        try {
            Class<?> type = Class.forName("android.app.ContextImpl");
            for (Method method : type.getDeclaredMethods()) {
                if (!"createAppContext".equals(method.getName())) {
                    continue;
                }
                Class<?>[] parameters = method.getParameterTypes();
                if (parameters.length != 2
                        || !parameters[0].isInstance(activityThread)
                        || !parameters[1].isInstance(loadedApk)) {
                    continue;
                }
                method.setAccessible(true);
                return method.invoke(null, activityThread, loadedApk);
            }
            Cheessey.e("ContextImpl.createAppContext(thread, loadedApk) missing");
        } catch (Throwable throwable) {
            Cheessey.e("cannot create chessy app context", throwable);
        }
        return null;
    }

    public boolean onCreate() {
        try {
            application.onCreate();
            Cheessey.i("chessy application onCreate finished");
            return true;
        } catch (Throwable throwable) {
            Cheessey.e("chessy application onCreate failed", throwable);
            return false;
        }
    }

    public Application getApplication() {
        return application;
    }
}
