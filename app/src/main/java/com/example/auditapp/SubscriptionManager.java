package com.example.auditapp;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

public class SubscriptionManager {

    private static final String PREF_NAME = "secure_subscription";
    private static final String KEY_ACTIVATED = "activated";
    private static final String KEY_SUB = "sub_key";
    private static final String KEY_DEVICE = "device_id";

    private SharedPreferences prefs;

    public SubscriptionManager(Context context) {

        try {
            MasterKey masterKey = new MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();

            prefs = EncryptedSharedPreferences.create(
                    context,
                    PREF_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void saveSubscription(String key, Context context) {
        String deviceId = Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.ANDROID_ID
        );

        prefs.edit()
                .putBoolean(KEY_ACTIVATED, true)
                .putString(KEY_SUB, key)
                .putString(KEY_DEVICE, deviceId)
                .apply();
    }

    public boolean isActivated(Context context) {

        if (!prefs.getBoolean(KEY_ACTIVATED, false))
            return false;

        String savedDevice = prefs.getString(KEY_DEVICE, "");
        String currentDevice = Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.ANDROID_ID
        );

        return savedDevice.equals(currentDevice);
    }

    public String getSavedKey() {
        return prefs.getString(KEY_SUB, null);
    }

    public void clear() {
        prefs.edit().clear().apply();
    }
}