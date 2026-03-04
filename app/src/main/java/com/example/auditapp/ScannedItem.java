package com.example.auditapp;

public class ScannedItem {

    private int serial;
    private String barcode;

    public ScannedItem(int serial, String barcode) {
        this.serial = serial;
        this.barcode = barcode;
    }

    public int getSerial() { return serial; }
    public void setSerial(int serial) { this.serial = serial; }

    public String getBarcode() { return barcode; }
}