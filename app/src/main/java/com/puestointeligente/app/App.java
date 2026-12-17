package com.puestointeligente.app;

import android.app.Application;

public class App extends Application {
    /** Marca si la cámara privada quedó en segundo plano para volver a pedir el candado. */
    public static boolean cameraBackgrounded = false;

    @Override
    public void onCreate() {
        super.onCreate();
        Prefs.init(this);
        Store.init(this);
    }
}
