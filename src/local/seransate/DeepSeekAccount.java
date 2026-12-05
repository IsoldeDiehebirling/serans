package local.seransate;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLException;

final class DeepSeekAccount {
    private static final String BALANCE_URL = "https://api.deepseek.com/user/balance";
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 10000;
    private static final int MAX_RESPONSE_BYTES = 32 * 1024;
    private static final Pattern AMOUNT = Pattern.compile("-?[0-9]{1,30}(\\.[0-9]{1,18})?");

    private DeepSeekAccount() {}

    static boolean supports(String endpoint) {
        return endpoint != null && AnalysisProvider.sameEndpointOrigin(endpoint, BALANCE_URL);
    }

    static JSONObject fetch(AnalysisProvider.Profile profile) {
        if (!supports(profile.endpoint)) {
            return error("当前服务未接入余额查询。");
        }
        String key = profile.apiKey;
        if (key.isEmpty()) {
            return error("请先保存 DeepSeek API 密钥。");
        }
        if (key.length() > 4096 || key.indexOf('\r') >= 0 || key.indexOf('\n') >= 0) {
            return error("请检查保存的 DeepSeek API 密钥。");
        }

        HttpsURLConnection connection = null;
        try {
            // Only this fixed endpoint can receive the key. Redirects must stay disabled.
            connection = (HttpsURLConnection) new URL(BALANCE_URL).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + key);

            int status = connection.getResponseCode();
            if (status == HttpURLConnection.HTTP_UNAUTHORIZED
                    || status == HttpURLConnection.HTTP_FORBIDDEN) {
                return error("DeepSeek 未接受此 API 密钥，请检查设置。");
            }
            if (status != HttpURLConnection.HTTP_OK) {
                return error("DeepSeek 暂时无法返回余额，请稍后重试。");
            }
            try (InputStream input = connection.getInputStream()) {
                return parseBalance(readBody(input));
            }
        } catch (SocketTimeoutException ex) {
            return error("查询余额超时，请稍后重试。");
        } catch (SSLException ex) {
            return error("无法验证 DeepSeek 余额接口的 HTTPS 连接。");
        } catch (JSONException ex) {
            return error("DeepSeek 返回的余额数据无法读取。");
        } catch (IOException | RuntimeException ex) {
            return error("无法连接 DeepSeek 余额接口，请检查网络后重试。");
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readBody(InputStream input) throws IOException, JSONException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (body.size() + read > MAX_RESPONSE_BYTES) {
                throw new JSONException("Balance response exceeds limit");
            }
            body.write(buffer, 0, read);
        }
        return new String(body.toByteArray(), StandardCharsets.UTF_8);
    }

    private static JSONObject parseBalance(String body) throws JSONException {
        JSONObject response = new JSONObject(body);
        Object available = response.get("is_available");
        if (!(available instanceof Boolean)) {
            throw new JSONException("Invalid availability");
        }
        JSONArray source = response.getJSONArray("balance_infos");
        JSONArray balances = new JSONArray();
        for (int index = 0; index < source.length(); index++) {
            JSONObject entry = source.getJSONObject(index);
            Object currency = entry.get("currency");
            Object amount = entry.get("total_balance");
            if ((!"CNY".equals(currency) && !"USD".equals(currency))
                    || !(amount instanceof String) || !AMOUNT.matcher((String) amount).matches()) {
                throw new JSONException("Invalid balance entry");
            }
            balances.put(new JSONObject().put("currency", currency).put("amount", amount));
        }
        return new JSONObject().put("available", available).put("balances", balances)
                .put("checkedAt", System.currentTimeMillis());
    }

    private static JSONObject error(String message) {
        try {
            return new JSONObject().put("error", message);
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
