package com.example.auditapp;

public class ScannedItem {
    private int serial;
    private String barcode;
    private String price;

    public ScannedItem(int serial, String barcode, String price) {
        this.serial = serial;
        this.barcode = barcode;
        this.price = price;
    }

    public int getSerial() { return serial; }
    public void setSerial(int serial) { this.serial = serial; }

    public String getBarcode() { return barcode; }
    public void setBarcode(String barcode) { this.barcode = barcode; }

    public String getPrice() { return price; }
    public void setPrice(String price) { this.price = price; }
}
