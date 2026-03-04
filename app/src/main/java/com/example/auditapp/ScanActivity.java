package com.example.auditapp;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.device.ScanManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Vibrator;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileFilter;
import java.io.FileReader;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;

public class ScanActivity extends AppCompatActivity {

    private String auditor, rack;

    private TextView tvInfo, tvLastCode, tvCount;
    private Button btnStartScan, btnStopScan, btnFinishRack, btnAddManual;
    private EditText etManualCode;
    private ListView lvScanned;

    private final ArrayList<String> scannedList = new ArrayList<>();
    private final HashSet<String> masterBarcodes = new HashSet<>();

    private ArrayAdapter<String> adapter;

    private ScanManager scanManager;
    private boolean scannerOpen = false;
    private Vibrator vibrator;

    // ================= RECEIVER =================

    private final BroadcastReceiver scanReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {

            if (!ScanManager.ACTION_DECODE.equals(intent.getAction())) return;

            String barcode = intent.getStringExtra(ScanManager.BARCODE_STRING_TAG);
            if (barcode == null) {
                byte[] data = intent.getByteArrayExtra(ScanManager.DECODE_DATA_TAG);
                if (data != null) barcode = new String(data).trim();
            }

            if (barcode != null && !barcode.isEmpty()) {
                handleBarcode(barcode.trim());
                if (vibrator != null) vibrator.vibrate(50);
            }
        }
    };

    // ================= ON CREATE =================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_scan);


        Paths.ensureDirs();


        auditor = getIntent().getStringExtra("auditor");
        rack = getIntent().getStringExtra("rack");

        tvInfo = findViewById(R.id.tvInfo);
        tvLastCode = findViewById(R.id.tvLastCode);
        tvCount = findViewById(R.id.tvCount);
        btnStartScan = findViewById(R.id.btnStartScan);
        btnStopScan = findViewById(R.id.btnStopScan);
        btnFinishRack = findViewById(R.id.btnFinishRack);
        btnAddManual = findViewById(R.id.btnAddManual);
        etManualCode = findViewById(R.id.etManualCode);
        lvScanned = findViewById(R.id.lvScannedItems);

        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);

        tvInfo.setText("Auditor: " + auditor + " | Rack: " + rack);
        tvLastCode.setText("Last scanned:");
        tvCount.setText("Total scanned: 0");

        initMasterCsv();
        setupList();
        initScanner();

        btnStartScan.setOnClickListener(v -> {
            if (scanManager != null && scannerOpen) {
                scanManager.startDecode();
                Toast.makeText(this, "Scan started", Toast.LENGTH_SHORT).show();
            }
        });

        btnStopScan.setOnClickListener(v -> {
            if (scanManager != null) scanManager.stopDecode();
            Toast.makeText(this, "Scan stopped", Toast.LENGTH_SHORT).show();
        });

        btnAddManual.setOnClickListener(v -> {
            String code = etManualCode.getText().toString().trim();
            if (!code.isEmpty()) {
                handleBarcode(code);
                etManualCode.setText("");
            }
        });

        btnFinishRack.setOnClickListener(v -> saveFile());
    }

    // ================= MASTER CSV =================

//    private void initMasterCsv() {
//        File masterDir = Paths.MASTER_DIR;
//
//        Toast.makeText(this,
//                "Master path: " + masterDir.getAbsolutePath(),
//                Toast.LENGTH_LONG).show();
//
//
//        File[] files = masterDir.listFiles(new FileFilter() {
//            @Override
//            public boolean accept(File pathname) {
//                return pathname.getName().toLowerCase().endsWith(".csv");
//            }
//        });
//
//        if (files == null || files.length == 0) {
//            Toast.makeText(this, "No master CSV found", Toast.LENGTH_LONG).show();
//            return;
//        }
//
//        Arrays.sort(files);
//
//        try (BufferedReader br = new BufferedReader(new FileReader(files[0]))) {
//            String line;
//            while ((line = br.readLine()) != null) {
//                line = line.trim();
//                if (!line.isEmpty()) masterBarcodes.add(line);
//            }
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
//    }



    /// /////////////////////////////741
//    private void initMasterCsv() {
//
//        File masterDir = Paths.MASTER_DIR;
//
//        Toast.makeText(this,
//                "Master path: " + masterDir.getAbsolutePath(),
//                Toast.LENGTH_LONG).show();
//
//        if (!masterDir.exists()) {
//            Toast.makeText(this, "Master folder DOES NOT exist", Toast.LENGTH_LONG).show();
//            return;
//        }
//
//        File[] allFiles = masterDir.listFiles();
//
//        if (allFiles == null) {
//            Toast.makeText(this, "listFiles() returned NULL", Toast.LENGTH_LONG).show();
//            return;
//        }
//
//        Toast.makeText(this,
//                "Total files inside folder: " + allFiles.length,
//                Toast.LENGTH_LONG).show();
//
//        for (File f : allFiles) {
//            Toast.makeText(this,
//                    "Found file: " + f.getName(),
//                    Toast.LENGTH_SHORT).show();
//        }
//
//        File[] csvFiles = masterDir.listFiles((dir, name) ->
//                name.toLowerCase().endsWith(".csv")
//        );
//
//        if (csvFiles == null || csvFiles.length == 0) {
//            Toast.makeText(this,
//                    "No CSV files found!",
//                    Toast.LENGTH_LONG).show();
//            return;
//        }
//
//        Arrays.sort(csvFiles);
//
//        masterBarcodes.clear();
//
//        try (BufferedReader br = new BufferedReader(new FileReader(csvFiles[0]))) {
//
//            String line;
//            while ((line = br.readLine()) != null) {
//                line = line.trim();
//                if (!line.isEmpty()) masterBarcodes.add(line);
//            }
//
//            Toast.makeText(this,
//                    "Loaded master items: " + masterBarcodes.size(),
//                    Toast.LENGTH_LONG).show();
//
//        } catch (Exception e) {
//            e.printStackTrace();
//            Toast.makeText(this,
//                    "Error reading CSV",
//                    Toast.LENGTH_LONG).show();
//        }
//    }
/// ////
///
///
///
///
///
///
private void initMasterCsv() {

    File masterDir = Paths.MASTER_DIR;

    File[] files = masterDir.listFiles((dir, name) ->
            name.toLowerCase().endsWith(".csv")
    );

    if (files == null || files.length == 0) {
        Toast.makeText(this, "No master CSV found", Toast.LENGTH_LONG).show();
        return;
    }

    Arrays.sort(files);

    ArrayList<String> fileNames = new ArrayList<>();

    for (File f : files) {
        fileNames.add(f.getName());
    }

    Spinner spMasterFiles = findViewById(R.id.spMasterFiles);

    ArrayAdapter<String> spinnerAdapter =
            new ArrayAdapter<>(this,
                    android.R.layout.simple_spinner_item,
                    fileNames);

    spinnerAdapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item);

    spMasterFiles.setAdapter(spinnerAdapter);

    spMasterFiles.setOnItemSelectedListener(
            new android.widget.AdapterView.OnItemSelectedListener() {

                @Override
                public void onItemSelected(
                        android.widget.AdapterView<?> parent,
                        android.view.View view,
                        int position,
                        long id) {

                    loadMasterFile(files[position]);
                }

                @Override
                public void onNothingSelected(
                        android.widget.AdapterView<?> parent) {}
            });

    // Load first by default
    loadMasterFile(files[0]);
}


    private void loadMasterFile(File file) {

        masterBarcodes.clear();

        try (BufferedReader br = new BufferedReader(new FileReader(file))) {

            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) masterBarcodes.add(line);
            }

            Toast.makeText(this,
                    "Loaded: " + file.getName(),
                    Toast.LENGTH_SHORT).show();

        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this,
                    "Error reading master",
                    Toast.LENGTH_LONG).show();
        }
    }
    // ================= HANDLE BARCODE =================

    private void handleBarcode(String code) {

        if (!masterBarcodes.contains(code)) {
            new AlertDialog.Builder(this)
                    .setTitle("ITEM NOT IN MASTER")
                    .setMessage(code)
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        scannedList.add(code);

        tvLastCode.setText("Last: " + code);
        tvCount.setText("Total scanned: " + scannedList.size());

        adapter.notifyDataSetChanged();
    }

    // ================= LIST =================

    private void setupList() {

        adapter = new ArrayAdapter<String>(this, 0, scannedList) {
            @Override
            public android.view.View getView(int position,
                                             android.view.View convertView,
                                             android.view.ViewGroup parent) {

                if (convertView == null) {
                    convertView = getLayoutInflater().inflate(
                            R.layout.row_scanned_item, parent, false);
                }

                TextView tvSerial = convertView.findViewById(R.id.tvSerial);
                TextView tvBarcode = convertView.findViewById(R.id.tvBarcode);
                ImageButton btnDelete = convertView.findViewById(R.id.btnDelete);

                tvSerial.setText(String.valueOf(position + 1));
                tvBarcode.setText(scannedList.get(position));

                btnDelete.setOnClickListener(v -> {
                    scannedList.remove(position);
                    notifyDataSetChanged();
                    tvCount.setText("Total scanned: " + scannedList.size());
                });

                return convertView;
            }
        };

        lvScanned.setAdapter(adapter);
    }

    // ================= SAVE FILE =================

    private void saveFile() {

        if (scannedList.isEmpty()) {
            Toast.makeText(this, "No items scanned", Toast.LENGTH_SHORT).show();
            return;
        }

        String ts = new SimpleDateFormat("ddMMyyyy_HHmmss",
                Locale.getDefault()).format(new Date());

        String fileName = auditor + "_" + rack + "_" + ts + ".csv";

//        File file = new File(Paths.OUTPUT_SCANNED_DIR, fileName);

        File file = new File(Paths.OUTPUT_DIR, fileName);
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(file))) {
            for (String code : scannedList) {
                bw.write(code);
                bw.newLine();
            }
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Error saving file", Toast.LENGTH_LONG).show();
            return;
        }

        Toast.makeText(this, "Saved: " + fileName, Toast.LENGTH_LONG).show();
        finish();
    }

    // ================= SCANNER =================

    private void initScanner() {
        try {
            scanManager = new ScanManager();
            scannerOpen = scanManager.openScanner();

            IntentFilter filter = new IntentFilter(ScanManager.ACTION_DECODE);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(scanReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(scanReceiver, filter);
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(scanReceiver); } catch (Exception ignored) {}
        if (scannerOpen && scanManager != null) {
            scanManager.closeScanner();
        }
    }
}