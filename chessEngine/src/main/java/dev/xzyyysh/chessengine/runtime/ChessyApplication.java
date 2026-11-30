package dev.xzyyysh.chessengine.runtime;

import android.app.Application;
import android.content.Context;
import android.content.ContextWrapper;
import dev.xzyyysh.chessengine.Cheessey;
import java.lang.reflect.Method;

public final class ChessyApplication {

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
        method.invoke(application, context);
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
