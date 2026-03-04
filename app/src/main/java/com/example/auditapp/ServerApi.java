package com.example.auditapp;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;

import javax.net.ssl.HttpsURLConnection;

public class ServerApi {

    public static boolean validateKey(String key, String deviceId) {

        try {

//            https://rapid-ex.co.in/AuditLicenseCheck/License/validate/?key=YYNL-ZIHW-BGNL-5O62&device=112
            String urlStr = "https://rapid-ex.co.in/AuditLicenseCheck/License/validate/"
                    + "?key=" + key
                    + "&device=" + deviceId;

            URL url = new URL(urlStr);

            HttpsURLConnection conn =
                    (HttpsURLConnection) url.openConnection();

            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);

            BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream())
            );

            String response = br.readLine();
            br.close();
            conn.disconnect();

            return response != null &&
                    response.trim().equalsIgnoreCase("VALID");

        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }
}