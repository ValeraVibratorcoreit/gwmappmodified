package ru.gwm.weekwarm;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Locale;
import java.util.UUID;

/** Russian GWM cloud client based on the publicly available MIT GWM RU integration protocol. */
final class GwmApiClient {
    private static final String BASE = "https://rus-h5-gateway.gwmcloud.com";
    private static final String AUTH_PREFIX = "gwm";
    private static final String APP_ID = "1", BRAND = "1", TERMINAL = "GW_APP_Haval";
    private static final String ENTERPRISE_ID = "CC01", SYSTEM_TYPE = "1", APP_VERSION = "2.2.3";
    private static final String APP_KEY = "4694605273";
    // This is a client application signing secret from the public MIT integration; it is not the user's GWM password.
    private static final String APP_SECRET = "e4e478c00f570e76a8993653a7b81d57";
    private static final String LOGIN = "/app-api/api/v1.0/userAuth/loginAccount";
    private static final String VEHICLES = "/app-api/api/v1.0/vehicle/acquireVehicles";
    private static final String CHECK_PIN = "/app-api/api/v1.0/userAuth/checkSecurityPassword";
    private static final String SEND = "/app-api/api/v1.0/vehicle/T5/sendCmd";
    private static final String RESULT = "/app-api/api/v1.0/vehicle/getRemoteCtrlResultT5";

    private final Context context;
    private final String phone, password, deviceId;
    private String token;

    GwmApiClient(Context context, String phone, String password, String deviceId) {
        this.context = context.getApplicationContext();
        this.phone = localPhone(phone);
        this.password = password;
        this.deviceId = deviceId;
    }

    JSONArray loginAndListVehicles() throws Exception {
        JSONObject body = new JSONObject();
        body.put("account", phone); body.put("password", password);
        body.put("agreement", new JSONArray().put(1).put(2).put(18).put(19));
        body.put("smsCode", JSONObject.NULL); body.put("msgType", JSONObject.NULL);
        body.put("model", "GWM WeekWarm"); body.put("type", 1); body.put("deviceId", deviceId);
        body.put("appType", 0); body.put("pushToken", ""); body.put("country", "RU");
        body.put("countryCode", "+7"); body.put("isEncrypt", false);
        JSONObject response = request("POST", LOGIN, null, body, false, null);
        JSONObject data = response.optJSONObject("data");
        token = data == null ? null : data.optString("accessToken", null);
        if (token == null || token.isEmpty() || "null".equals(token)) throw new Exception("GWM не вернул токен входа");
        JSONObject cars = request("GET", VEHICLES, null, null, true, null);
        JSONArray array = cars.optJSONArray("data");
        return array == null ? new JSONArray() : array;
    }

    void checkPin(String pin) throws Exception {
        JSONObject body = new JSONObject();
        body.put("type", "3"); body.put("securityPassword", md5(pin));
        request("POST", CHECK_PIN, null, body, true, null);
    }

    void startClimate(String vin, String pin, int temperature, int duration) throws Exception {
        sendClimate(vin, pin, temperature, duration, true);
    }

    void sendClimate(String vin, String pin, int temperature, int duration, boolean on) throws Exception {
        JSONObject air = new JSONObject()
                .put("operationTime", Integer.toString(duration))
                .put("switchOrder", on ? "1" : "2")
                .put("temperature", Integer.toString(temperature));
        sendCommand(vin, pin, "0x04", new JSONObject().put("0x04", new JSONObject().put("airConditioner", air)));
    }

    JSONObject lastStatus(String vin) throws Exception {
        ArrayList<Pair> query = new ArrayList<>();
        query.add(new Pair("vin", vin));
        query.add(new Pair("seqNo", ""));
        query.add(new Pair("modelId", ""));
        return request("GET", "/app-api/api/v1.0/vehicle/getLastStatus", query, null, true, vin).optJSONObject("data");
    }

    JSONObject vehicleCapabilities(String vin, int role) throws Exception {
        ArrayList<Pair> query = new ArrayList<>();
        query.add(new Pair("vin", vin));
        query.add(new Pair("userRole", Integer.toString(role)));
        return request("GET", "/app-api/api/v1.0/vehicle/findVehicleCapabilityItem", query, null, true, vin);
    }

    void sendCommand(String vin, String pin, String commandType, JSONObject instruction) throws Exception {
        if (token == null) throw new Exception("Сначала подключи аккаунт GWM");
        checkPin(pin);
        String seq = UUID.randomUUID().toString().replace("-", "") + "1234";
        JSONObject body = new JSONObject();
        body.put("vin", vin); body.put("seqNo", seq); body.put("remoteType", "0");
        body.put("instructions", instruction); body.put("securityPassword", md5(pin));
        body.put("type", 3); body.put("compoundCommandTemplateId", JSONObject.NULL);
        JSONObject sent = request("POST", SEND, null, body, true, vin);
        JSONObject data = sent.optJSONObject("data");
        if (data != null && !data.optString("seqNo", "").isEmpty()) seq = data.optString("seqNo");
        Thread.sleep(2000);
        long deadline = System.currentTimeMillis() + 300_000;
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(1000);
            ArrayList<Pair> query = new ArrayList<>();
            query.add(new Pair("seqNo", seq)); query.add(new Pair("vin", vin));
            JSONObject response = request("GET", RESULT, query, null, true, vin);
            JSONArray result = response.optJSONArray("data");
            if (result == null) continue;
            for (int i = 0; i < result.length(); i++) {
                JSONObject item = result.optJSONObject(i);
                if (item == null || !commandType.equals(item.optString("remoteType"))) continue;
                String code = item.optString("resultCode", "");
                if ("0".equals(code) || "6".equals(code)) return;
                if (!code.isEmpty() && !"1000".equals(code) && !"2000".equals(code)) throw new Exception("Команда отклонена GWM: " + item.optString("resultMsg", code));
            }
        }
        throw new Exception("GWM не подтвердил команду за 5 минут");
    }

    private JSONObject request(String method, String path, ArrayList<Pair> query, JSONObject body,
                               boolean withToken, String vin) throws Exception {
        if (withToken && (token == null || token.isEmpty())) throw new Exception("Сессия GWM отсутствует");
        String queryText = queryString(query);
        String full = BASE + path + (queryText.isEmpty() ? "" : "?" + queryText);
        String json = body == null ? "" : body.toString();
        String timestamp = Long.toString(System.currentTimeMillis());
        String nonce = md5(Long.toString(System.nanoTime())).substring(0, 16);
        String auth = "gwm-auth-appkey:" + APP_KEY + "gwm-auth-nonce:" + nonce + "gwm-auth-timestamp:" + timestamp;
        String params = "";
        if ("GET".equals(method)) {
            ArrayList<Pair> sorted = new ArrayList<>(query == null ? Collections.emptyList() : query);
            sorted.sort((a, b) -> a.key.compareTo(b.key));
            StringBuilder sb = new StringBuilder();
            for (Pair p : sorted) sb.append(p.key.toLowerCase(Locale.ROOT)).append('=').append(p.value);
            params = sb.toString();
        } else if ("POST".equals(method)) params = "json=" + json;
        String raw = (method + path + auth + params + APP_SECRET).replaceAll("\\s+", "");
        String signature = sha256(urlQuotePlus(raw));

        HttpURLConnection conn = (HttpURLConnection) new URL(full).openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod(method); conn.setConnectTimeout(20_000); conn.setReadTimeout(35_000);
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("gwm-auth-appkey", APP_KEY);
        conn.setRequestProperty("gwm-auth-timestamp", timestamp);
        conn.setRequestProperty("gwm-auth-sign", signature);
        conn.setRequestProperty("gwm-auth-nonce", nonce);
        conn.setRequestProperty("ip", localIp()); conn.setRequestProperty("rs", "2");
        conn.setRequestProperty("appId", APP_ID); conn.setRequestProperty("brand", BRAND);
        conn.setRequestProperty("terminal", TERMINAL); conn.setRequestProperty("enterpriseId", ENTERPRISE_ID);
        conn.setRequestProperty("systemType", SYSTEM_TYPE); conn.setRequestProperty("cVer", APP_VERSION);
        conn.setRequestProperty("timeZone", "GMT+03:00"); conn.setRequestProperty("channel", "APP");
        conn.setRequestProperty("language", "ru"); conn.setRequestProperty("regionCode", "RU");
        conn.setRequestProperty("country", "RU"); conn.setRequestProperty("communityBrand", "1");
        conn.setRequestProperty("deviceId", deviceId); conn.setRequestProperty("iccid", deviceId);
        conn.setRequestProperty("User-Agent", "GWM");
        if (withToken) conn.setRequestProperty("accessToken", token);
        if (vin != null) conn.setRequestProperty("vin", vin);
        if (body != null) {
            conn.setDoOutput(true);
            try (OutputStream out = conn.getOutputStream()) { out.write(json.getBytes(StandardCharsets.UTF_8)); }
        }
        int status = conn.getResponseCode();
        InputStream input = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        String text = readAll(input);
        conn.disconnect();
        JSONObject response = new JSONObject(text);
        String code = status == 401 ? "401" : response.optString("code", "");
        if (!"000000".equals(code)) throw new Exception(response.optString("description", response.optString("message", "GWM HTTP " + status + " / " + code)));
        return response;
    }

    private static String readAll(InputStream input) throws Exception {
        if (input == null) return "{}";
        try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096]; int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        }
    }

    private static String queryString(ArrayList<Pair> query) throws Exception {
        if (query == null || query.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (Pair p : query) {
            if (out.length() > 0) out.append('&');
            out.append(urlEncode(p.key)).append('=').append(urlEncode(p.value));
        }
        return out.toString();
    }

    private static String urlEncode(String s) throws Exception {
        return java.net.URLEncoder.encode(s, "UTF-8").replace("*", "%2A").replace("%7E", "~");
    }
    private static String urlQuotePlus(String s) throws Exception { return urlEncode(s); }
    private static String md5(String value) throws Exception { return digest("MD5", value); }
    private static String sha256(String value) throws Exception { return digest("SHA-256", value); }
    private static String digest(String alg, String value) throws Exception {
        byte[] bytes = MessageDigest.getInstance(alg).digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder out = new StringBuilder(); for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 255));
        return out.toString();
    }
    private static String localPhone(String raw) {
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() == 11 && (digits.startsWith("7") || digits.startsWith("8"))) digits = digits.substring(1);
        if (digits.length() != 10) throw new IllegalArgumentException("Укажи российский номер из 10 цифр");
        return digits;
    }
    private String localIp() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                Enumeration<java.net.InetAddress> addresses = network.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    java.net.InetAddress address = addresses.nextElement();
                    if (!address.isLoopbackAddress() && address instanceof Inet4Address) return address.getHostAddress();
                }
            }
        } catch (Exception ignored) { }
        return "127.0.0.1";
    }

    static final class Pair { final String key, value; Pair(String key, String value) { this.key = key; this.value = value; } }
}
