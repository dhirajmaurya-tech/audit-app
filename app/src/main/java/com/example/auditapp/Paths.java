package com.example.auditapp;

import android.os.Environment;
import java.io.File;

public class Paths {

    private static final String BASE_FOLDER = "audit_app";

    public static final File BASE_DIR =
            new File(Environment.getExternalStorageDirectory(), BASE_FOLDER);

    public static final File MASTER_DIR =
            new File(BASE_DIR, "master");

    public static final File OUTPUT_DIR =
            new File(BASE_DIR, "output");

    public static void ensureDirs() {

        if (!BASE_DIR.exists()) {
            BASE_DIR.mkdirs();
        }

        if (!MASTER_DIR.exists()) {
            MASTER_DIR.mkdirs();
        }

        if (!OUTPUT_DIR.exists()) {
            OUTPUT_DIR.mkdirs();
        }
    }
}