package com.example.auditapp;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.device.ScanManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.text.Editable;
import android.text.TextWatcher;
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
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;

import static android.content.Context.RECEIVER_EXPORTED;

public class ScanActivity extends AppCompatActivity {

    // From MainActivity
    private String auditor;
    private String rack;
    private boolean continueExisting;

    // UI
    private TextView tvInfo, tvLastCode, tvCount;
    private Button btnStartScan, btnStopScan, btnFinishRack, btnAddManual;
    private Spinner spMasterFiles, spDelay;
    private EditText etManualCode, etCustomDelay, etSearch;
    private ListView lvScanned;

    // Master CSV: barcode -> list of prices
    private final HashMap<String, ArrayList<String>> masterMap = new HashMap<>();
    private final HashSet<String> masterBarcodes = new HashSet<>();
    private String currentMasterFileName = null;

    // Scanned data: full list + filtered list (for search)
    private final ArrayList<ScannedItem> allItems = new ArrayList<>();
    private final ArrayList<ScannedItem> visibleItems = new ArrayList<>();
    private ArrayAdapter<ScannedItem> itemAdapter;

    // Scanner / auto-scan settings
    private ScanManager scanManager;
    private boolean scannerOpen = false;
    private Vibrator vibrator;

    private boolean autoScanEnabled = false;
    private boolean scanningInProgress = false;

    private long autoDelayMs = 1000;          // default 1 second
    private static final long SCAN_TIMEOUT_MS = 8000; // max 8 sec per scan

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable stopScanRunnable;

    // Receiver to get scan result from hardware
    private final BroadcastReceiver scanReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!ScanManager.ACTION_DECODE.equals(intent.getAction())) return;

            String barcode = intent.getStringExtra(ScanManager.BARCODE_STRING_TAG);
            if (barcode == null) {
                byte[] data = intent.getByteArrayExtra(ScanManager.DECODE_DATA_TAG);
                if (data != null) barcode = new String(data).trim();
            }

            stopScanTimeout();
            scanningInProgress = false;

            if (barcode != null && !barcode.isEmpty()) {
                handleBarcode(barcode.trim(), true);  // from scanner
                if (vibrator != null) vibrator.vibrate(50);
            } else {
                safeStopDecode();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_scan);

        // Get extras
        auditor = getIntent().getStringExtra("auditor");
        rack = getIntent().getStringExtra("rack");
        continueExisting = getIntent().getBooleanExtra("continueExisting", false);

        // Bind UI
        tvInfo = findViewById(R.id.tvInfo);
        tvLastCode = findViewById(R.id.tvLastCode);
        tvCount = findViewById(R.id.tvCount);
        btnStartScan = findViewById(R.id.btnStartScan);
        btnStopScan = findViewById(R.id.btnStopScan);
        btnFinishRack = findViewById(R.id.btnFinishRack);
        btnAddManual = findViewById(R.id.btnAddManual);
        spMasterFiles = findViewById(R.id.spMasterFiles);
        spDelay = findViewById(R.id.spDelay);
        etCustomDelay = findViewById(R.id.etCustomDelay);
        etManualCode = findViewById(R.id.etManualCode);
        etSearch = findViewById(R.id.etSearch);
        lvScanned = findViewById(R.id.lvScannedItems);

        tvInfo.setText("Auditor: " + auditor + " | Rack: " + rack);
        tvLastCode.setText("Last scanned:");
        tvCount.setText("Total scanned: 0");

        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);

        FileUtils.ensureBaseDirs();
        initMasterDropdown();     // list *.csv and load one
        initDelayDropdown();      // 1 / 2 / 3 / custom seconds
        initScanner();            // ScanManager
        setupListAdapter();       // SN/barcode/price/edit/delete

        if (continueExisting) {
            loadExistingCsv();    // load last _items.csv for this auditor+rack
        }

        // Start auto-scan
        btnStartScan.setOnClickListener(v -> {
            // if custom delay selected, read from textbox
            if (autoDelayMs == -1) {
                String custom = etCustomDelay.getText().toString().trim();
                if (custom.isEmpty()) {
                    Toast.makeText(this, "Enter custom delay", Toast.LENGTH_SHORT).show();
                    return;
                }
                try {
                    float sec = Float.parseFloat(custom);
                    autoDelayMs = (long) (sec * 1000);
                } catch (Exception e) {
                    Toast.makeText(this, "Invalid seconds", Toast.LENGTH_SHORT).show();
                    return;
                }
            }

            autoScanEnabled = true;
            startScanOnce();
            Toast.makeText(this, "Auto scan started", Toast.LENGTH_SHORT).show();
        });

        // Stop auto-scan
        btnStopScan.setOnClickListener(v -> stopAutoScan());

        // Finish & save
        btnFinishRack.setOnClickListener(v -> confirmFinishRack());

        // Manual entry (no auto-scan chain)
        btnAddManual.setOnClickListener(v -> {
            String code = etManualCode.getText().toString().trim();
            if (!code.isEmpty()) {
                handleBarcode(code, false);
                etManualCode.setText("");
            }
        });

        // Search/filter
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                applyFilter();
            }
        });
    }

    /* =================== MASTER CSV & DROPDOWN ===================== */

    private void initMasterDropdown() {
        File masterDir = new File(Paths.MASTER_DIR);
        File[] files = masterDir.listFiles(new FileFilter() {
            @Override
            public boolean accept(File pathname) {
                return pathname.isFile()
                        && pathname.getName().toLowerCase(Locale.ROOT).endsWith(".csv");
            }
        });

        ArrayList<String> names = new ArrayList<>();
        if (files != null && files.length > 0) {
            Arrays.sort(files);
            for (File f : files) names.add(f.getName());
        } else {
            names.add("NO MASTER CSV");
        }

        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, names);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spMasterFiles.setAdapter(spinnerAdapter);

        spMasterFiles.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent,
                                       android.view.View view, int position, long id) {
                String name = names.get(position);
                if ("NO MASTER CSV".equals(name)) {
                    masterMap.clear();
                    masterBarcodes.clear();
                    currentMasterFileName = null;
                } else {
                    currentMasterFileName = name;
                    loadMasterCsv(name);
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        if (!names.isEmpty() && !"NO MASTER CSV".equals(names.get(0))) {
            currentMasterFileName = names.get(0);
            loadMasterCsv(names.get(0));
        }
    }

    // Read CSV: barcode,price1,price2,...
//    private void loadMasterCsv(String fileName) {
//        masterMap.clear();
//        masterBarcodes.clear();
//
//        File csv = new File(Paths.MASTER_DIR + fileName);
//        if (!csv.exists()) {
//            Toast.makeText(this, "Master CSV not found: " + csv.getAbsolutePath(),
//                    Toast.LENGTH_LONG).show();
//            return;
//        }
//
//        try (BufferedReader br = new BufferedReader(new FileReader(csv))) {
//            String line;
//            while ((line = br.readLine()) != null) {
//                line = line.trim();
//                if (line.isEmpty()) continue;
//
//                String[] parts = line.split(",");
//                if (parts.length < 2) continue;
//
//                String barcode = parts[0].trim();
//                if (barcode.isEmpty()) continue;
//
//                ArrayList<String> prices = new ArrayList<>();
//                for (int i = 1; i < parts.length; i++) {
//                    String p = parts[i].trim();
//                    if (!p.isEmpty() && !p.equals("0")) prices.add(p);
//                }
//
//                if (!prices.isEmpty()) {
//                    masterMap.put(barcode, prices);
//                    masterBarcodes.add(barcode);
//                }
//            }
//
//            Toast.makeText(this,
//                    "Loaded " + masterBarcodes.size() + " items from " + fileName,
//                    Toast.LENGTH_SHORT).show();
//
//        } catch (IOException e) {
//            e.printStackTrace();
//            Toast.makeText(this, "Error reading CSV", Toast.LENGTH_LONG).show();
//        }
//    }

    private void loadMasterCsv(String fileName) {
        masterMap.clear();
        masterBarcodes.clear();

        File csv = new File(Paths.MASTER_DIR + fileName);
        if (!csv.exists()) {
            Toast.makeText(this, "Master CSV not found: " + csv.getAbsolutePath(),
                    Toast.LENGTH_LONG).show();
            return;
        }

        try (BufferedReader br = new BufferedReader(new FileReader(csv))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                // split into exactly 2 parts: barcode, price
                String[] parts = line.split(",", 2);
                if (parts.length < 2) continue;

                String barcode = parts[0].trim();
                String price   = parts[1].trim();

                if (barcode.isEmpty()) continue;
                if (price.isEmpty() || price.equals("0")) continue;

                // get existing list or create new
                ArrayList<String> prices = masterMap.get(barcode);
                if (prices == null) {
                    prices = new ArrayList<>();
                    masterMap.put(barcode, prices);
                }

                // avoid exact duplicate price entries
                if (!prices.contains(price)) {
                    prices.add(price);
                }

                masterBarcodes.add(barcode);
            }

            Toast.makeText(this,
                    "Loaded " + masterBarcodes.size() + " barcodes from " + fileName,
                    Toast.LENGTH_SHORT).show();

        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(this, "Error reading CSV", Toast.LENGTH_LONG).show();
        }
    }




    /* =================== DELAY DROPDOWN =========================== */

    private void initDelayDropdown() {
        String[] options = {"1 sec", "2 sec", "3 sec", "Custom"};
        ArrayAdapter<String> arr = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, options);
        arr.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spDelay.setAdapter(arr);

        spDelay.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,
                                                 android.view.View view, int position, long id) {
                if (position == 0) autoDelayMs = 1000;
                else if (position == 1) autoDelayMs = 2000;
                else if (position == 2) autoDelayMs = 3000;
                else autoDelayMs = -1; // custom
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
    }

    /* =================== EXISTING DATA LOAD ======================= */

    // Load last _items.csv for this auditor+rack
    private void loadExistingCsv() {
        File dir = new File(Paths.OUTPUT_SCANNED_DIR);
        if (!dir.exists()) return;

        File[] candidates = dir.listFiles(pathname ->
                pathname.isFile()
                        && pathname.getName().startsWith(auditor + "_" + rack + "_")
                        && pathname.getName().endsWith("_items.csv"));

        if (candidates == null || candidates.length == 0) {
            Toast.makeText(this, "No previous data for this rack", Toast.LENGTH_SHORT).show();
            return;
        }

        File latest = candidates[0];
        for (File f : candidates) {
            if (f.lastModified() > latest.lastModified()) latest = f;
        }

        try (BufferedReader br = new BufferedReader(new FileReader(latest))) {
            String line;
            boolean first = true;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                if (first) { // header line: serial,barcode,price
                    first = false;
                    continue;
                }
                String[] parts = line.split(",");
                if (parts.length < 3) continue;
                int serial = Integer.parseInt(parts[0].trim());
                String barcode = parts[1].trim();
                String price = parts[2].trim();
                allItems.add(new ScannedItem(serial, barcode, price));
            }
            recalcSerials();
            applyFilter();
            tvCount.setText("Total scanned: " + allItems.size());
            Toast.makeText(this,
                    "Loaded existing " + allItems.size() + " scans from " + latest.getName(),
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Error loading previous data", Toast.LENGTH_LONG).show();
        }
    }

    /* =================== LIST + ADAPTER =========================== */

    private void setupListAdapter() {
        visibleItems.clear();
        visibleItems.addAll(allItems);

        itemAdapter = new ArrayAdapter<ScannedItem>(this, 0, visibleItems) {
            @Override
            public android.view.View getView(int position,
                                             android.view.View convertView,
                                             android.view.ViewGroup parent) {
                if (convertView == null) {
                    convertView = getLayoutInflater().inflate(
                            R.layout.row_scanned_item, parent, false);
                }

                ScannedItem item = visibleItems.get(position);

                TextView tvSerial = convertView.findViewById(R.id.tvSerial);
                TextView tvBarcode = convertView.findViewById(R.id.tvBarcode);
                TextView tvPrice = convertView.findViewById(R.id.tvPrice);

                ImageButton btnEdit = convertView.findViewById(R.id.btnEdit);
                ImageButton btnDelete = convertView.findViewById(R.id.btnDelete);
//                Button btnEdit = convertView.findViewById(R.id.btnEdit);
//                Button btnDelete = convertView.findViewById(R.id.btnDelete);

                tvSerial.setText(String.valueOf(item.getSerial()));
                tvBarcode.setText(item.getBarcode());
                tvPrice.setText(item.getPrice());

                btnEdit.setOnClickListener(v -> editItemPrice(item));
                btnDelete.setOnClickListener(v -> deleteItem(item));

                return convertView;
            }
        };

        lvScanned.setAdapter(itemAdapter);
    }

    private void recalcSerials() {
        for (int i = 0; i < allItems.size(); i++) {
            allItems.get(i).setSerial(i + 1);
        }
    }

    private void applyFilter() {
        String q = etSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        visibleItems.clear();
        if (q.isEmpty()) {
            visibleItems.addAll(allItems);
        } else {
            for (ScannedItem it : allItems) {
                if (it.getBarcode().toLowerCase(Locale.ROOT).contains(q)) {
                    visibleItems.add(it);
                }
            }
        }
        itemAdapter.notifyDataSetChanged();
    }

    private void addItem(String barcode, String price) {
        ScannedItem item = new ScannedItem(allItems.size() + 1, barcode, price);
        allItems.add(item);
        recalcSerials();
        applyFilter();

        tvLastCode.setText("Last: " + barcode + " @ " + price);
        tvCount.setText("Total scanned: " + allItems.size());
    }

    private void deleteItem(ScannedItem item) {
        allItems.remove(item);
        recalcSerials();
        applyFilter();
        tvCount.setText("Total scanned: " + allItems.size());
    }

    /* =================== SCANNER + AUTO SCAN ====================== */

    private void initScanner() {
        try {
            scanManager = new ScanManager();
            scannerOpen = scanManager.openScanner();

            IntentFilter filter = new IntentFilter(ScanManager.ACTION_DECODE);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(scanReceiver, filter, RECEIVER_EXPORTED);
            } else {
                registerReceiver(scanReceiver, filter);
            }
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Scanner init failed", Toast.LENGTH_LONG).show();
        }
    }

    // Start one decode cycle
    private void startScanOnce() {
        if (scanManager == null || !scannerOpen) {
            Toast.makeText(this, "Scanner not ready", Toast.LENGTH_SHORT).show();
            autoScanEnabled = false;
            return;
        }
        if (scanningInProgress) return;

        try {
            scanningInProgress = true;
            scanManager.startDecode();
            startScanTimeout();
        } catch (Exception e) {
            scanningInProgress = false;
            e.printStackTrace();
            Toast.makeText(this, "Failed to start scan", Toast.LENGTH_SHORT).show();
        }
    }

    private void startNextScanAfterDelay() {
        handler.postDelayed(this::startScanOnce, autoDelayMs);
    }

    private void startScanTimeout() {
        stopScanTimeout();
        stopScanRunnable = () -> {
            scanningInProgress = false;
            safeStopDecode();
        };
        handler.postDelayed(stopScanRunnable, SCAN_TIMEOUT_MS);
    }

    private void stopScanTimeout() {
        if (stopScanRunnable != null) {
            handler.removeCallbacks(stopScanRunnable);
            stopScanRunnable = null;
        }
    }

    private void safeStopDecode() {
        if (scanManager != null) {
            try { scanManager.stopDecode(); } catch (Exception ignored) {}
        }
    }

    private void stopAutoScan() {
        autoScanEnabled = false;
        scanningInProgress = false;
        stopScanTimeout();
        safeStopDecode();
        Toast.makeText(this, "Auto scan stopped", Toast.LENGTH_SHORT).show();
    }

    /* =================== BARCODE PROCESSING ======================== */

    // fromScanner = true for hardware, false for manual entry
    private void handleBarcode(String code, boolean fromScanner) {
        if (currentMasterFileName == null || masterMap.isEmpty()) {
            Toast.makeText(this, "No master CSV selected", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!masterBarcodes.contains(code)) {
            // Stop auto-scan on error (as you requested)
            if (fromScanner) stopAutoScan();

            new AlertDialog.Builder(this)
                    .setTitle("NOT in master")
                    .setMessage(code)
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        ArrayList<String> prices = masterMap.get(code);
        if (prices == null || prices.isEmpty()) {
            Toast.makeText(this, "No price for " + code, Toast.LENGTH_SHORT).show();
            return;
        }

        if (prices.size() == 1) {
            // Only one price – no popup
            addItem(code, prices.get(0));
            // continue auto-scan if from scanner
            if (fromScanner && autoScanEnabled) startNextScanAfterDelay();
        } else {
            // Show popup to choose price
            CharSequence[] arr = prices.toArray(new CharSequence[0]);

            new AlertDialog.Builder(this)
                    .setTitle("Select price for " + code)
                    .setItems(arr, (dialog, which) -> {
                        String chosen = prices.get(which);
                        addItem(code, chosen);
                        // continue auto-scan after user choice
                        if (fromScanner && autoScanEnabled) {
                            startNextScanAfterDelay();
                        }
                    })
                    .setNegativeButton("Cancel", (d, w) -> {
                        // On cancel, stop auto-scan for safety
                        if (fromScanner) stopAutoScan();
                    })
                    .show();
        }
    }

    private void editItemPrice(ScannedItem item) {
        String code = item.getBarcode();
        ArrayList<String> prices = masterMap.get(code);
        if (prices == null || prices.isEmpty()) {
            Toast.makeText(this, "No price options for " + code,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        CharSequence[] arr = prices.toArray(new CharSequence[0]);

        new AlertDialog.Builder(this)
                .setTitle("Change price for " + code)
                .setItems(arr, (dialog, which) -> {
                    String newPrice = prices.get(which);
                    item.setPrice(newPrice);
                    applyFilter();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /* =================== FINISH & SAVE ============================= */

    private void confirmFinishRack() {
        if (allItems.isEmpty()) {
            Toast.makeText(this, "No items scanned", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Finish rack?")
                .setMessage("Total scanned: " + allItems.size())
                .setPositiveButton("Yes", (d, w) -> saveFiles())
                .setNegativeButton("No", null)
                .show();
    }

    private void saveFiles() {
        long now = System.currentTimeMillis();
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss",
                Locale.getDefault()).format(new Date(now));
        String baseName = auditor + "_" + rack + "_" + ts;

        // items CSV: serial,barcode,price in /output/scanned_data
        File itemsFile = new File(Paths.OUTPUT_SCANNED_DIR +
                baseName + "_items.csv");

        try (BufferedWriter bw = new BufferedWriter(new FileWriter(itemsFile))) {
            bw.write("serial,barcode,price");
            bw.newLine();
            for (ScannedItem it : allItems) {
                bw.write(it.getSerial() + "," + it.getBarcode() + "," + it.getPrice());
                bw.newLine();
            }
        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(this, "Error saving items CSV", Toast.LENGTH_LONG).show();
            return;
        }

        // summary TXT in /output (same style as before)
        File summaryFile = new File(Paths.OUTPUT_DIR +
                baseName + "_summary.txt");

        try (BufferedWriter bw = new BufferedWriter(new FileWriter(summaryFile))) {
            String line = auditor + "/" +
                    rack + "/" +
                    Paths.OUTPUT_SCANNED_DIR + "/" +
                    ts + "/" +
                    allItems.size();
            bw.write(line);
            bw.newLine();
        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(this, "Error saving summary", Toast.LENGTH_LONG).show();
            return;
        }

        Toast.makeText(this,
                "Saved: " + itemsFile.getName(),
                Toast.LENGTH_LONG).show();
        finish();
    }

    /* =================== CLEANUP ================================ */

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopAutoScan();
        try { unregisterReceiver(scanReceiver); } catch (Exception ignored) {}
        if (scannerOpen && scanManager != null) {
            safeStopDecode();
            scanManager.closeScanner();
        }
    }
}
