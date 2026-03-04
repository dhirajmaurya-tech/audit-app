package com.example.auditapp;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class SubscriptionActivity extends AppCompatActivity {

    private EditText etKey;
    private Button btnActivate;
    private TextView tvStatus, tvDeviceId;

    private SubscriptionManager manager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_subscription);


        manager = new SubscriptionManager(this);

        // If already activated → skip screen
        if (manager.isActivated(this)) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }

        // Initialize views AFTER setContentView
        etKey = findViewById(R.id.etKey);
        btnActivate = findViewById(R.id.btnActivate);
        tvStatus = findViewById(R.id.tvStatus);
        tvDeviceId = findViewById(R.id.tvDeviceId);

        // Show device ID
        String deviceId = Settings.Secure.getString(
                getContentResolver(),
                Settings.Secure.ANDROID_ID
        );
        tvDeviceId.setText(deviceId);

        btnActivate.setOnClickListener(v -> activate());
    }

    private void activate() {

        String key = etKey.getText().toString().trim();

        if (key.isEmpty()) {
            tvStatus.setText("Please enter subscription key");
            return;
        }

        tvStatus.setText("Validating...");
        btnActivate.setEnabled(false);

        String deviceId = Settings.Secure.getString(
                getContentResolver(),
                Settings.Secure.ANDROID_ID
        );

        new Thread(() -> {

            boolean valid = ServerApi.validateKey(key, deviceId);

            runOnUiThread(() -> {

                btnActivate.setEnabled(true);

                if (valid) {
                    manager.saveSubscription(key, this);
                    tvStatus.setText("Activation successful");

                    startActivity(new Intent(this, MainActivity.class));
                    finish();
                } else {
                    tvStatus.setText("Invalid or already used key");
                }
            });

        }).start();
    }
}