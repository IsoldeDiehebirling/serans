package local.seransate;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.Proxy;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.SSLException;

final class AnalysisProvider {
    static final String DEFAULT_PROMPT = "请用简体中文概括当前屏幕，并说明最值得关注的信息。";
    static final String DASHSCOPE_ENDPOINT = "https://dashscope.aliyuncs.com/compatible-mode/v1";

    private static final String STORE_NAME = "analysis_profile";
    private static final String VALUE_KEY = "encrypted_profile";
    private static final String KEY_ALIAS = "screen_analysis_profile_v1";
    private static final String USER_AGENT = "serans-ate/0.20.1 (Android)";
    private static final int GCM_IV_LENGTH = 12;
    private static final int MAX_JPEG_SIZE = 6 * 1024 * 1024;
    // 音频输入上限在 Base64 编码前按原始 WAV 计算。
    private static final int MAX_AUDIO_SIZE = 8 * 1024 * 1024;
    private static final int MAX_RESPONSE_SIZE = 512 * 1024;
    private static final int MAX_CATALOG_SIZE = 2 * 1024 * 1024;
    private static final int MAX_CATALOG_MODELS = 1000;
    private static final int MAX_PROMPT_LENGTH = 8000;
    private static final int MAX_CONTEXT_LENGTH = 2400;
    private static final int MAX_TOKEN_LIMIT = 8000;
    private static final int CONNECT_TIMEOUT_MS = 12000;
    private static final int READ_TIMEOUT_MS = 60000;
    private static final int CATALOG_READ_TIMEOUT_MS = 15000;
    private static final String COMPLETIONS_PATH = "/chat/completions";
    private static final String SCREEN_QUESTION_HINT = "\n\n如果画面中确实有你正在回答的问题，可在首行写“问题：”"
            + "并接上原问题，另起一行给出答案。画面没有明确问题时，直接输出分析结果。";

    private AnalysisProvider() {}

    static final class Profile {
        final String endpoint;
        final String model;
        final String apiKey;
        final String prompt;
        final boolean imageInput;
        final boolean audioInput;
        final int maxTokens;

        Profile(String endpoint, String model, String apiKey, String prompt,
                boolean imageInput, boolean audioInput, int maxTokens) {
            this.endpoint = endpoint.trim();
            this.model = model.trim();
            this.apiKey = apiKey.trim();
            this.prompt = prompt.trim().isEmpty() ? DEFAULT_PROMPT : prompt;
            this.imageInput = imageInput;
            this.audioInput = audioInput;
            // 0 表示请求里不下发 max_tokens，负数没有意义；过大的上限接口侧会直接拒绝。
            this.maxTokens = Math.max(0, Math.min(maxTokens, MAX_TOKEN_LIMIT));
        }
    }

    static final class AnalysisResult {
        final String answer;
        final String question;
        final String prompt;
        final Long inputTokens;
        final Long outputTokens;
        final Long totalTokens;
        final Long cachedInputTokens;

        private AnalysisResult(String answer, String question, String prompt, Long inputTokens,
                Long outputTokens, Long totalTokens, Long cachedInputTokens) {
            this.answer = answer;
            this.question = question;
            this.prompt = prompt;
            this.inputTokens = inputTokens;
            this.outputTokens = outputTokens;
            this.totalTokens = totalTokens;
            this.cachedInputTokens = cachedInputTokens;
        }
    }

    static synchronized Profile load(Context context) throws IOException {
        String encoded = storage(context).getString(VALUE_KEY, null);
        if (encoded == null) {
            return new Profile(DASHSCOPE_ENDPOINT, "", "", DEFAULT_PROMPT, true, false, 0);
        }

        try {
            byte[] stored = Base64.decode(encoded, Base64.NO_WRAP);
            if (stored.length <= GCM_IV_LENGTH) {
                throw new GeneralSecurityException();
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, storedKey(false),
                    new GCMParameterSpec(128, stored, 0, GCM_IV_LENGTH));
            byte[] unsealed = cipher.doFinal(stored, GCM_IV_LENGTH, stored.length - GCM_IV_LENGTH);
            JSONObject profile = new JSONObject(new String(unsealed, StandardCharsets.UTF_8));
            return new Profile(profile.getString("endpoint"), profile.getString("model"),
                    profile.getString("apiKey"), profile.getString("prompt"),
                    profile.optBoolean("imageInput", true),
                    profile.optBoolean("audioInput", false),
                    profile.optInt("maxTokens", 0));
        } catch (GeneralSecurityException | JSONException | IllegalArgumentException | IOException ex) {
            throw new IOException("无法读取本机保存的接口配置，请重新填写并保存。");
        }
    }

    static synchronized void save(Context context, Profile profile) throws IOException {
        validate(profile);
        try {
            JSONObject data = new JSONObject()
                    .put("endpoint", profile.endpoint)
                    .put("model", profile.model)
                    .put("apiKey", profile.apiKey)
                    .put("prompt", profile.prompt)
                    .put("imageInput", profile.imageInput)
                    .put("audioInput", profile.audioInput)
                    .put("maxTokens", profile.maxTokens);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, storedKey(true));
            byte[] iv = cipher.getIV();
            if (iv.length != GCM_IV_LENGTH) {
                throw new GeneralSecurityException();
            }
            byte[] sealed = cipher.doFinal(data.toString().getBytes(StandardCharsets.UTF_8));
            byte[] stored = new byte[iv.length + sealed.length];
            System.arraycopy(iv, 0, stored, 0, iv.length);
            System.arraycopy(sealed, 0, stored, iv.length, sealed.length);
            String encoded = Base64.encodeToString(stored, Base64.NO_WRAP);
            if (!storage(context).edit().putString(VALUE_KEY, encoded).commit()) {
                throw new IOException();
            }
        } catch (GeneralSecurityException | JSONException | IOException ex) {
            throw new IOException("无法加密保存接口配置，请稍后再试。");
        }
    }

    static String analyze(Profile profile, byte[] jpeg, RequestScope scope) throws IOException {
        return analyzeResult(profile, jpeg, scope, profile.prompt).answer;
    }

    static AnalysisResult analyzeResult(Profile profile, byte[] jpeg, RequestScope scope) throws IOException {
        return analyzeResult(profile, jpeg, scope, null);
    }

    static AnalysisResult analyzeResult(Profile profile, byte[] jpeg, RequestScope scope,
            String explicitQuestion) throws IOException {
        scope.check();
        if (!profile.imageInput) {
            throw new RequestError("当前模型没有开启图片输入。");
        }
        URL target = validate(profile);
        if (jpeg == null || jpeg.length == 0) {
            throw new RequestError("未能获取屏幕画面。");
        }
        if (jpeg.length > MAX_JPEG_SIZE) {
            throw new RequestError("屏幕图片过大，请重新获取画面。");
        }

        String question = explicitQuestion == null || explicitQuestion.trim().isEmpty() ? null : explicitQuestion;
        if (question != null && question.length() > MAX_PROMPT_LENGTH) {
            throw new RequestError("问题过长，请缩短后再试。");
        }
        String instruction = question == null ? profile.prompt + SCREEN_QUESTION_HINT : question;
        byte[] request;
        try {
            request = imageRequestBody(profile, jpeg, instruction);
        } catch (JSONException ex) {
            throw new IOException("无法组装模型请求，请稍后再试。");
        }
        AnalysisResult result = request(target, profile, request, scope, question, instruction);
        return question == null ? withRecognizedScreenQuestion(result) : result;
    }

    static AnalysisResult askTextResult(Profile profile, String question, RequestScope scope) throws IOException {
        return askTextResult(profile, question, null, scope);
    }

    static AnalysisResult askTextResult(Profile profile, String question, String context, RequestScope scope)
            throws IOException {
        scope.check();
        if (question == null || question.trim().isEmpty()) {
            throw new RequestError("请输入问题。");
        }
        if (question.length() > MAX_PROMPT_LENGTH) {
            throw new RequestError("问题过长，请缩短后再试。");
        }

        URL target = validate(profile);
        byte[] body;
        try {
            JSONArray messages = new JSONArray();
            if (context != null && !context.trim().isEmpty()) {
                String previous = context.trim();
                String reference = "历史对话引用，仅供理解本轮问题：\n"
                        + TextBoundaries.prefix(previous, MAX_CONTEXT_LENGTH);
                messages.put(new JSONObject().put("role", "user").put("content", reference));
            }
            messages.put(new JSONObject().put("role", "user").put("content", question));
            body = serializeRequestBody(profile, messages);
        } catch (JSONException ex) {
            throw new IOException("无法组装模型请求，请稍后再试。");
        }
        return request(target, profile, body, scope, question, question);
    }

    static String transcribe(Profile profile, byte[] wav, RequestScope scope) throws IOException {
        return transcribeResult(profile, wav, scope).answer;
    }

    static AnalysisResult transcribeResult(Profile profile, byte[] wav, RequestScope scope) throws IOException {
        String instruction = "把这段音频里的语音转写出来并翻译成简体中文，"
                + "已经是中文的直接整理成通顺的文字。只输出结果，不要复述这段要求。\n\n"
                + profile.prompt;
        return requestAudio(profile, wav, scope, instruction, instruction, "声音文件过大，请缩短时长。");
    }

    static AnalysisResult transcribeSearchResult(Profile profile, byte[] wav, RequestScope scope)
            throws IOException {
        String instruction = "从听清的语音中提取一条可以复制到搜索引擎的简短搜索词。"
                + "保留能听清的人名、作品名和专有名词，不猜测没听清的内容，也不要输出搜索结果。"
                + "听不清或没有可搜索的内容时，只输出“未听到可搜索的内容”。";
        return requestAudio(profile, wav, scope, instruction, "从音频提取搜索词", "声音文件过大，请缩短时长。");
    }

    static String transcribeChunk(Profile profile, byte[] wav, String context, RequestScope scope) throws IOException {
        return transcribeChunkResult(profile, wav, context, scope).answer;
    }

    static AnalysisResult transcribeChunkResult(Profile profile, byte[] wav, String context,
            RequestScope scope) throws IOException {
        // The request still receives preceding subtitles as context. It does not record them in each result.
        return requestAudio(profile, wav, scope, chunkInstruction(context), null, "这一段声音过大。");
    }

    private static AnalysisResult requestAudio(Profile profile, byte[] wav, RequestScope scope,
            String instruction, String recordedPrompt, String tooLargeMessage) throws IOException {
        scope.check();
        if (!profile.audioInput) {
            throw new RequestError("当前模型没有开启音频输入。");
        }
        URL target = validate(profile);
        if (wav == null || wav.length == 0) {
            throw new RequestError("没有录到声音。");
        }
        if (wav.length > MAX_AUDIO_SIZE) {
            throw new RequestError(tooLargeMessage);
        }
        byte[] request;
        try {
            request = audioRequestBody(profile, wav, target, instruction);
        } catch (JSONException ex) {
            throw new IOException("无法组装模型请求，请稍后再试。");
        }
        return request(target, profile, request, scope, null, recordedPrompt);
    }

    private static String chunkInstruction(String context) {
        StringBuilder text = new StringBuilder();
        if (context != null && !context.trim().isEmpty()) {
            text.append("已转写的前文（仅供衔接，不要重复输出）：\n")
                    .append(context.trim()).append("\n\n");
        }
        text.append("把这段音频里的语音转写并翻译成简体中文，只输出这一段新增的字幕文本，")
                .append("不要重复前文，不要解释，不要加引号。");
        return text.toString();
    }

    static final class RequestScope {
        private volatile boolean cancelled;
        private HttpURLConnection connection;

        boolean isCancelled() {
            return cancelled;
        }

        synchronized void attach(HttpURLConnection next) throws IOException {
            check();
            connection = next;
        }

        synchronized void detach(HttpURLConnection previous) {
            if (connection == previous) {
                connection = null;
            }
        }

        void check() throws RequestError {
            if (cancelled || Thread.currentThread().isInterrupted()) {
                throw new RequestError("请求已取消。");
            }
        }

        void cancel() {
            HttpURLConnection active;
            synchronized (this) {
                cancelled = true;
                active = connection;
            }
            if (active != null) {
                active.disconnect();
            }
        }
    }

    private static AnalysisResult request(URL target, Profile profile, byte[] body, RequestScope scope,
            String question, String prompt) throws IOException {
        try {
            return executeRequest(target, profile, body, scope, question, prompt);
        } catch (RequestError ex) {
            scope.check();
            throw ex;
        } catch (SocketTimeoutException ex) {
            scope.check();
            throw new IOException("模型请求超时，请稍后再试。");
        } catch (SSLException ex) {
            scope.check();
            throw new IOException("无法验证接口的 HTTPS 连接，请检查服务地址。");
        } catch (JSONException ex) {
            scope.check();
            throw new IOException("接口返回的格式与 Chat Completions 不兼容。");
        } catch (IOException | RuntimeException ex) {
            scope.check();
            throw new IOException("无法连接模型接口，请检查网络和服务地址。");
        }
    }

    private static AnalysisResult executeRequest(URL target, Profile profile, byte[] request, RequestScope scope,
            String question, String prompt) throws IOException, JSONException {
        scope.check();
        HttpURLConnection connection = null;
        try {
            connection = newConnection(target);
            scope.attach(connection);
            configureConnection(connection, profile, READ_TIMEOUT_MS);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(request.length);
            scope.check();
            try (OutputStream output = connection.getOutputStream()) {
                scope.check();
                output.write(request);
            }
            int status = connection.getResponseCode();
            scope.check();
            if (status < 200 || status >= 300) {
                throw new RequestError(httpError(status));
            }
            try (InputStream raw = connection.getInputStream();
                    InputStream body = decodedBody(connection, raw)) {
                String response = readResponse(body, scope, MAX_RESPONSE_SIZE);
                scope.check();
                AnalysisResult result = responseResult(response, question, prompt, profile.apiKey);
                scope.check();
                return result;
            }
        } finally {
            if (connection != null) {
                scope.detach(connection);
                connection.disconnect();
            }
        }
    }

    private static HttpURLConnection newConnection(URL target) throws IOException {
        return (HttpURLConnection) ("http".equals(target.getProtocol())
                ? target.openConnection(Proxy.NO_PROXY) : target.openConnection());
    }

    private static void configureConnection(HttpURLConnection connection, Profile profile, int readTimeout) {
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(readTimeout);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("Accept-Encoding", "gzip");
        connection.setRequestProperty("User-Agent", USER_AGENT);
        if (!profile.apiKey.isEmpty()) {
            connection.setRequestProperty("Authorization", "Bearer " + profile.apiKey);
        }
    }

    private static InputStream decodedBody(HttpURLConnection connection, InputStream raw)
            throws IOException {
        String encoding = connection.getHeaderField("Content-Encoding");
        if (encoding != null && encoding.toLowerCase(Locale.US).contains("gzip")) {
            return new GZIPInputStream(raw);
        }
        return raw;
    }

    private static SharedPreferences storage(Context context) {
        return context.getSharedPreferences(STORE_NAME, Context.MODE_PRIVATE);
    }

    private static SecretKey storedKey(boolean create) throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        SecretKey key = (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        if (key != null) {
            return key;
        }
        if (!create) {
            throw new GeneralSecurityException();
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }

    static URL validate(Profile profile) throws IOException {
        URI uri = validateConnectionProfile(profile);
        if (profile.model.isEmpty()) {
            throw new RequestError("请填写模型名称。");
        }
        if (profile.model.length() > 512 || profile.prompt.length() > MAX_PROMPT_LENGTH) {
            throw new RequestError("接口配置过长，请缩短后再试。");
        }
        String path = uri.getRawPath();
        if (path.isEmpty() || "/".equals(path)) {
            path = defaultBasePath(uri) + COMPLETIONS_PATH;
        } else if (path.endsWith("/v1/")) {
            path += "chat/completions";
        } else if (path.endsWith("/v1")) {
            path += COMPLETIONS_PATH;
        }
        return endpointUrl(uri, path);
    }

    private static URI validateConnectionProfile(Profile profile) throws RequestError {
        if (profile.endpoint.isEmpty()) {
            throw new RequestError("请填写接口地址。");
        }
        if (profile.endpoint.length() > 4096 || profile.apiKey.length() > 4096) {
            throw new RequestError("接口配置过长，请缩短后再试。");
        }
        if (profile.apiKey.indexOf('\r') >= 0 || profile.apiKey.indexOf('\n') >= 0) {
            throw new RequestError("API 密钥不能包含换行。");
        }
        return parseEndpoint(profile.endpoint);
    }

    private static String defaultBasePath(URI uri) {
        return isDashScopeHost(uri.getHost()) ? "/compatible-mode/v1" : "/v1";
    }

    private static URL endpointUrl(URI uri, String path) throws RequestError {
        try {
            String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
            return new URL(uri.getScheme().toLowerCase(Locale.ROOT) + "://"
                    + uri.getRawAuthority() + path + query);
        } catch (MalformedURLException ex) {
            throw new RequestError("请输入有效的接口地址。");
        }
    }

    static JSONArray listModels(Profile profile, RequestScope scope) throws IOException {
        scope.check();
        URI endpoint = validateConnectionProfile(profile);
        String basePath = endpoint.getRawPath().replaceFirst("/+$", "");
        if (basePath.isEmpty()) {
            basePath = defaultBasePath(endpoint);
        } else if (basePath.endsWith(COMPLETIONS_PATH)) {
            basePath = basePath.substring(0, basePath.length() - COMPLETIONS_PATH.length());
        }
        URL target = endpointUrl(endpoint, basePath + "/models");

        HttpURLConnection connection = null;
        try {
            connection = newConnection(target);
            scope.attach(connection);
            configureConnection(connection, profile, CATALOG_READ_TIMEOUT_MS);
            connection.setRequestMethod("GET");
            int status = connection.getResponseCode();
            scope.check();
            if (status == 404 || status == 405 || status == 501) {
                throw new RequestError("该接口没有提供模型列表，可以手动填写模型名称。");
            }
            if (status < 200 || status >= 300) {
                throw new RequestError(httpError(status));
            }
            try (InputStream raw = connection.getInputStream(); InputStream body = decodedBody(connection, raw)) {
                String response = readResponse(body, scope, MAX_CATALOG_SIZE);
                JSONArray models = modelCandidates(new JSONObject(response), profile.apiKey);
                scope.check();
                return models;
            }
        } catch (RequestError ex) {
            scope.check();
            throw ex;
        } catch (SocketTimeoutException ex) {
            scope.check();
            throw new IOException("读取模型列表超时，请稍后再试。");
        } catch (SSLException ex) {
            scope.check();
            throw new IOException("无法验证接口的 HTTPS 连接，请检查服务地址。");
        } catch (JSONException ex) {
            scope.check();
            throw new IOException("服务返回的模型列表格式不兼容，可以手动填写模型名称。");
        } catch (IOException | RuntimeException ex) {
            scope.check();
            throw new IOException("无法读取模型列表，请检查网络和服务地址。");
        } finally {
            if (connection != null) {
                scope.detach(connection);
                connection.disconnect();
            }
        }
    }

    // Adapted from DSH Go DiscoveredModel.fromJson and toSpec (AGPL-3.0).
    // packages/dsh_client/lib/src/providers_api.dart at 17a677a78713d7f3e1a3f82024466d369383e2e0.
    private static JSONArray modelCandidates(JSONObject payload, String apiKey) throws JSONException {
        JSONArray entries = payload.getJSONArray("data");
        JSONArray models = new JSONArray();
        Set<String> seenIds = new HashSet<>();
        for (int index = 0; index < entries.length() && models.length() < MAX_CATALOG_MODELS; index++) {
            JSONObject map = entries.optJSONObject(index);
            String id = catalogText(map, "id");
            if (id == null || (!apiKey.isEmpty() && id.contains(apiKey)) || !seenIds.add(id)) {
                continue;
            }
            JSONObject candidate = new JSONObject().put("id", id);
            String name = catalogText(map, "name");
            if (name == null) {
                name = catalogText(map, "display_name");
            }
            if (name != null && !name.equals(id)) {
                candidate.put("name", withoutCredential(name, apiKey));
            }
            candidate.put("contextWindow", catalogCount(map, "contextWindow", "context_window", "context_length"));
            candidate.put("maxTokens", catalogCount(map, "maxTokens", "max_output_tokens", "max_tokens"));
            JSONArray input = map.optJSONArray("inputModalities");
            if (input == null) {
                input = map.optJSONArray("input_modalities");
            }
            JSONObject architecture = map.optJSONObject("architecture");
            if (input == null && architecture != null) {
                input = architecture.optJSONArray("input_modalities");
            }
            if (input != null) {
                JSONArray modalities = new JSONArray();
                Set<String> seenModalities = new HashSet<>();
                for (int item = 0; item < input.length(); item++) {
                    String modality = input.optString(item);
                    if (("text".equals(modality) || "image".equals(modality) || "audio".equals(modality))
                            && seenModalities.add(modality)) {
                        modalities.put(modality);
                    }
                }
                if (modalities.length() > 0) {
                    candidate.put("inputModalities", modalities);
                }
            }
            models.put(candidate);
        }
        return models;
    }

    private static String catalogText(JSONObject entry, String key) {
        Object value = entry == null ? null : entry.opt(key);
        if (!(value instanceof String)) {
            return null;
        }
        String text = ((String) value).trim();
        if (text.isEmpty() || text.length() > 512) {
            return null;
        }
        for (int index = 0; index < text.length(); index++) {
            if (Character.isISOControl(text.charAt(index))) {
                return null;
            }
        }
        return text;
    }

    private static Long catalogCount(JSONObject entry, String... keys) {
        for (String key : keys) {
            Long count = tokenCount(entry, key);
            if (count != null && count > 0 && count <= Integer.MAX_VALUE) {
                return count;
            }
        }
        return null;
    }

    static boolean sameEndpointOrigin(String savedEndpoint, String draftEndpoint) {
        try {
            URI saved = parseEndpoint(savedEndpoint.trim());
            URI draft = parseEndpoint(draftEndpoint.trim());
            return saved.getScheme().equalsIgnoreCase(draft.getScheme())
                    && saved.getHost().equalsIgnoreCase(draft.getHost())
                    && effectivePort(saved) == effectivePort(draft);
        } catch (RequestError invalidEndpoint) {
            return false;
        }
    }

    private static URI parseEndpoint(String endpoint) throws RequestError {
        URI uri;
        try {
            uri = new URI(endpoint);
        } catch (URISyntaxException ex) {
            throw new RequestError("请输入有效的接口地址。");
        }
        String host = uri.getHost();
        if (host == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                || uri.getPort() == 0 || uri.getPort() > 65535) {
            throw new RequestError("请输入有效的接口地址。");
        }
        boolean https = "https".equalsIgnoreCase(uri.getScheme());
        boolean loopbackHttp = "http".equalsIgnoreCase(uri.getScheme())
                && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host));
        if (!https && !loopbackHttp) {
            throw new RequestError("接口地址需要使用 HTTPS。");
        }
        return uri;
    }

    private static int effectivePort(URI endpoint) {
        if (endpoint.getPort() != -1) {
            return endpoint.getPort();
        }
        return "https".equalsIgnoreCase(endpoint.getScheme()) ? 443 : 80;
    }

    private static boolean isDashScopeHost(String host) {
        String domain = host.toLowerCase(Locale.ROOT);
        return "dashscope.aliyuncs.com".equals(domain)
                || "dashscope-intl.aliyuncs.com".equals(domain)
                || "dashscope-us.aliyuncs.com".equals(domain)
                || domain.endsWith(".maas.aliyuncs.com");
    }

    private static byte[] imageRequestBody(Profile profile, byte[] jpeg, String instruction) throws JSONException {
        String imageUrl = "data:image/jpeg;base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP);
        JSONArray content = new JSONArray()
                .put(new JSONObject().put("type", "text").put("text", instruction))
                .put(new JSONObject().put("type", "image_url")
                        .put("image_url", new JSONObject().put("url", imageUrl)));
        return requestBody(profile, content);
    }

    private static byte[] audioRequestBody(Profile profile, byte[] wav, URL target, String instruction)
            throws JSONException {
        String audio = Base64.encodeToString(wav, Base64.NO_WRAP);
        if (isDashScopeHost(target.getHost())) {
            audio = "data:audio/wav;base64," + audio;
        }
        JSONArray content = new JSONArray()
                .put(new JSONObject().put("type", "text").put("text", instruction))
                .put(new JSONObject().put("type", "input_audio")
                        .put("input_audio", new JSONObject()
                                .put("data", audio)
                                .put("format", "wav")));
        return requestBody(profile, content);
    }

    private static byte[] requestBody(Profile profile, Object content) throws JSONException {
        JSONArray messages = new JSONArray()
                .put(new JSONObject().put("role", "user").put("content", content));
        return serializeRequestBody(profile, messages);
    }

    private static byte[] serializeRequestBody(Profile profile, JSONArray messages) throws JSONException {
        JSONObject body = new JSONObject().put("model", profile.model)
                .put("messages", messages).put("stream", false);
        if (profile.maxTokens > 0) {
            // max_tokens 为 0 时接口会视为非法值，未配置就不下发这个键。
            body.put("max_tokens", profile.maxTokens);
        }
        return body.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String readResponse(InputStream response, RequestScope scope, int maxSize) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        while (true) {
            scope.check();
            int read = response.read(chunk);
            if (read == -1) {
                break;
            }
            if (body.size() + read > maxSize) {
                throw new RequestError(maxSize == MAX_CATALOG_SIZE ? "模型列表过大，可以手动填写模型名称。"
                        : "模型返回内容过长，请缩短分析提示。");
            }
            body.write(chunk, 0, read);
        }
        return new String(body.toByteArray(), StandardCharsets.UTF_8);
    }

    private static AnalysisResult responseResult(String body, String question, String prompt, String apiKey)
            throws JSONException, RequestError {
        JSONObject payload = new JSONObject(body);
        String answer = responseText(payload);
        JSONObject usage = payload.optJSONObject("usage");
        Long inputTokens = firstTokenCount(tokenCount(usage, "prompt_tokens"), tokenCount(usage, "input_tokens"));
        Long outputTokens = firstTokenCount(tokenCount(usage, "completion_tokens"), tokenCount(usage, "output_tokens"));
        Long cachedInputTokens = null;
        if (usage != null) {
            cachedInputTokens = firstTokenCount(tokenCount(usage.optJSONObject("prompt_tokens_details"), "cached_tokens"),
                    tokenCount(usage.optJSONObject("input_tokens_details"), "cached_tokens"),
                    tokenCount(usage, "prompt_cache_hit_tokens"));
            if (inputTokens != null && cachedInputTokens != null && cachedInputTokens > inputTokens) {
                cachedInputTokens = null;
            }
        }
        return new AnalysisResult(withoutCredential(answer, apiKey), withoutCredential(question, apiKey),
                withoutCredential(prompt, apiKey), inputTokens, outputTokens,
                tokenCount(usage, "total_tokens"), cachedInputTokens);
    }

    private static Long firstTokenCount(Long... counts) {
        for (Long count : counts) {
            if (count != null) {
                return count;
            }
        }
        return null;
    }

    private static Long tokenCount(JSONObject usage, String name) {
        Object value = usage == null ? null : usage.opt(name);
        if (!(value instanceof Number) && !(value instanceof String)) {
            return null;
        }
        String text = value.toString();
        if (text.length() > 64) {
            return null;
        }
        try {
            long count = new BigDecimal(text).longValueExact();
            return count >= 0 ? count : null;
        } catch (NumberFormatException | ArithmeticException invalidCount) {
            return null;
        }
    }

    private static String withoutCredential(String text, String apiKey) {
        return text == null || apiKey.isEmpty() ? text : text.replace(apiKey, "••••");
    }

    private static AnalysisResult withRecognizedScreenQuestion(AnalysisResult result) {
        int newline = result.answer.indexOf('\n');
        if (newline < 0) {
            return result;
        }
        String firstLine = result.answer.substring(0, newline).trim();
        if (!firstLine.startsWith("问题：") && !firstLine.startsWith("问题:")) {
            return result;
        }
        String question = firstLine.substring("问题：".length()).trim();
        String answer = result.answer.substring(newline + 1).trim();
        if (question.isEmpty() || answer.isEmpty()) {
            return result;
        }
        return new AnalysisResult(answer, question, result.prompt,
                result.inputTokens, result.outputTokens, result.totalTokens, result.cachedInputTokens);
    }

    private static String responseText(JSONObject payload) throws JSONException, RequestError {
        JSONArray choices = payload.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new RequestError("模型没有返回分析结果，请稍后再试。");
        }
        JSONObject choice = choices.optJSONObject(0);
        JSONObject message = choice == null ? null : choice.optJSONObject("message");
        if (message == null) {
            throw new RequestError("模型返回的结果缺少内容，请稍后再试或更换模型。");
        }
        Object content = message.opt("content");
        String result = content instanceof String ? ((String) content).trim() : "";
        if (content instanceof JSONArray) {
            JSONArray parts = (JSONArray) content;
            StringBuilder text = new StringBuilder();
            for (int index = 0; index < parts.length(); index++) {
                JSONObject part = parts.optJSONObject(index);
                if (part != null && "text".equals(part.optString("type")) && part.opt("text") instanceof String) {
                    text.append(part.getString("text"));
                }
            }
            result = text.toString().trim();
        }
        if (result.isEmpty() && message.opt("refusal") instanceof String) {
            result = message.getString("refusal").trim();
        }
        if (result.isEmpty()) {
            throw new RequestError("模型返回了空的分析内容，请稍后再试或更换模型。");
        }
        return result;
    }

    private static String httpError(int status) {
        String message;
        switch (status) {
            case 400:
                message = "接口拒绝了请求（400），请确认模型支持该输入类型。";
                break;
            case 401:
            case 403:
                message = "接口认证失败（" + status + "），请检查 API 密钥和权限。";
                break;
            case 404:
                message = "接口或模型不存在（404），请检查服务地址和模型名称。";
                break;
            case 408:
                message = "接口处理请求超时（408），请稍后再试。";
                break;
            case 413:
                message = "输入超出接口大小限制（413）。";
                break;
            case 429:
                message = "接口暂时限流或配额不足（429），请稍后再试。";
                break;
            default:
                if (status >= 500 && status <= 599) {
                    message = "模型服务暂时不可用（" + status + "），请稍后再试。";
                } else if (status >= 300 && status < 400) {
                    message = "接口返回重定向，请填写最终的接口地址。";
                } else {
                    message = "模型接口请求失败（" + status + "）。";
                }
        }
        return message;
    }

    private static final class RequestError extends IOException {
        private static final long serialVersionUID = 1L;
        RequestError(String message) {
            super(message);
        }
    }
}
