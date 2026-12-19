package com.nitsutech.poptube.player;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nitsutech.poptube.innertube.InnerTubeClient;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Generates and caches session TV BotGuard PoTokens via an offscreen WebView
 * so authenticated TVHTML5 player requests can retrieve account-bound tracking URLs.
 */
public final class TvBotGuardPoTokenManager implements InnerTubeClient.TvPoTokenSupplier {

    private static final String JS_INTERFACE = "PoTokenWebView";
    private static final String COBALT_USER_AGENT =
            "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)";
    private static final String TV_URL = "https://www.youtube.com/tv";
    private static final String TV_CONFIG_URL = "https://www.youtube.com/tv_config?action_get_config=true&client=lb4&theme=cl";
    private static final String GENERATE_IT_URL = "https://www.youtube.com/api/jnn/v1/GenerateIT";
    private static final MediaType JSON_PROTO_MEDIA_TYPE = MediaType.parse("application/json+protobuf; charset=utf-8");
    private static final String JNN_API_KEY = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw";
    private static final int DEFAULT_TV_STS = 20802001;

    private final Context appContext;
    private final OkHttpClient httpClient;
    private final Gson gson = new Gson();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();

    private volatile InnerTubeClient.TvPoTokenSession cachedSession;
    private volatile long cachedExpirationMs = -1L;
    private volatile long lastFailureMs = -1L;
    private volatile int cachedTclSts = 0;

    public TvBotGuardPoTokenManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .build();
    }

    @Override
    public InnerTubeClient.TvPoTokenSession getTvPoTokenSession() {
        long now = System.currentTimeMillis();
        InnerTubeClient.TvPoTokenSession current = cachedSession;
        if (current != null && now < cachedExpirationMs) {
            return current;
        }
        synchronized (lock) {
            now = System.currentTimeMillis();
            current = cachedSession;
            if (current != null && now < cachedExpirationMs) {
                return current;
            }
            if (lastFailureMs > 0 && (now - lastFailureMs) < 60_000L) {
                return current;
            }
            try {
                MintedResult minted = mintNewSession();
                if (minted != null && minted.session != null) {
                    cachedSession = minted.session;
                    cachedExpirationMs = minted.expirationMs;
                    lastFailureMs = -1L;
                    return minted.session;
                }
            } catch (Throwable ignored) {
            }
            lastFailureMs = System.currentTimeMillis();
            return cachedSession;
        }
    }

    private MintedResult mintNewSession() throws Exception {
        TvPageInfo tvInfo = fetchTvPageInfo();
        if (tvInfo == null || tvInfo.livingRoomPoTokenId == null || tvInfo.livingRoomPoTokenId.isEmpty()) {
            return null;
        }
        TvConfigInfo cfg = fetchTvConfigInfo();
        if (cfg == null || cfg.requestKey == null || cfg.challengeJson == null) {
            return null;
        }
        int sts = fetchTclSignatureTimestamp(cfg.jsUrl);
        String parsedChallenge = buildParsedChallengeJson(cfg.challengeJson);
        if (parsedChallenge == null) {
            return null;
        }

        String html = readAssetText("po_token2.html");
        if (html == null || html.isEmpty()) {
            return null;
        }

        final CountDownLatch initLatch = new CountDownLatch(1);
        final CountDownLatch potLatch = new CountDownLatch(1);
        final AtomicReference<Throwable> errorRef = new AtomicReference<>();
        final AtomicReference<String> poTokenRef = new AtomicReference<>();
        final long[] expirationHolder = new long[] { -1L };
        final WebView[] webViewHolder = new WebView[1];

        final Object bridge = new Object() {
            @JavascriptInterface
            public void downloadAndRunBotguard() {
                try {
                    String js = "try { runBotGuard(" + parsedChallenge + ").then(function(result) { "
                            + "webPoSignalOutput = result.webPoSignalOutput; "
                            + "if (!webPoSignalOutput || !webPoSignalOutput.length) { "
                            + JS_INTERFACE + ".onJsInitializationError('webPoSignalOutput is empty'); "
                            + "} else { "
                            + JS_INTERFACE + ".onRunBotguardResult(result.botguardResponse); "
                            + "} }, function(error) { "
                            + JS_INTERFACE + ".onJsInitializationError(String(error)); }); "
                            + "} catch (error) { " + JS_INTERFACE + ".onJsInitializationError(String(error)); }";
                    evalJs(webViewHolder[0], js);
                } catch (Throwable t) {
                    errorRef.compareAndSet(null, t);
                    initLatch.countDown();
                }
            }

            @JavascriptInterface
            public void onRunBotguardResult(String botguardResponse) {
                try {
                    String payload = "[ \"" + cfg.requestKey + "\", \"" + botguardResponse + "\" ]";
                    Request req = new Request.Builder()
                            .url(GENERATE_IT_URL)
                            .post(RequestBody.create(payload, JSON_PROTO_MEDIA_TYPE))
                            .header("Content-Type", "application/json+protobuf")
                            .header("X-Goog-Api-Key", JNN_API_KEY)
                            .header("Origin", "https://www.youtube.com")
                            .header("Referer", "https://www.youtube.com/tv")
                            .header("User-Agent", COBALT_USER_AGENT)
                            .build();
                    String respBody;
                    try (Response resp = httpClient.newCall(req).execute()) {
                        String body = resp.body() != null ? resp.body().string() : "";
                        if (!resp.isSuccessful()) {
                            throw new IllegalStateException("GenerateIT HTTP " + resp.code() + " body=" + body);
                        }
                        respBody = body;
                    }
                    JsonArray arr = JsonParser.parseString(respBody).getAsJsonArray();
                    if (arr.size() < 2 || !arr.get(0).isJsonPrimitive() || !arr.get(1).isJsonPrimitive()) {
                        throw new IllegalStateException("Invalid GenerateIT payload");
                    }
                    String integrityTokenB64 = arr.get(0).getAsString();
                    long ttlSec = arr.get(1).getAsLong();
                    expirationHolder[0] = System.currentTimeMillis() + Math.max(60L, ttlSec - 600L) * 1000L;
                    String u8Integrity = base64ToUint8ArrayJs(integrityTokenB64);
                    String js = "try { "
                            + "getMinter = webPoSignalOutput[0]; "
                            + "mintCallback = getMinter(" + u8Integrity + "); "
                            + "if (typeof mintCallback === 'undefined') { "
                            + JS_INTERFACE + ".onJsInitializationError('mintCallback undefined'); "
                            + "} else { "
                            + JS_INTERFACE + ".onJsInitializationDone(" + ttlSec + "); "
                            + "webPoSignalOutput = null; getMinter = null; } "
                            + "} catch (error) { " + JS_INTERFACE + ".onJsInitializationError(String(error)); }";
                    evalJs(webViewHolder[0], js);
                } catch (Throwable t) {
                    errorRef.compareAndSet(null, t);
                    initLatch.countDown();
                }
            }

            @JavascriptInterface
            public void onJsInitializationDone(long ttlSec) {
                initLatch.countDown();
            }

            @JavascriptInterface
            public void onJsInitializationError(String error) {
                errorRef.compareAndSet(null, new IllegalStateException(error));
                initLatch.countDown();
                potLatch.countDown();
            }

            @JavascriptInterface
            public void onObtainPoTokenResult(String identifier, String poTokenU8Csv) {
                try {
                    poTokenRef.set(u8CsvToBase64Url(poTokenU8Csv));
                } catch (Throwable t) {
                    errorRef.compareAndSet(null, t);
                }
                potLatch.countDown();
            }
        };

        mainHandler.post(() -> {
            try {
                WebView wv = new WebView(appContext);
                webViewHolder[0] = wv;
                WebSettings settings = wv.getSettings();
                settings.setJavaScriptEnabled(true);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try {
                        settings.setSafeBrowsingEnabled(false);
                    } catch (Throwable ignored) {
                    }
                }
                settings.setUserAgentString(COBALT_USER_AGENT);
                settings.setBlockNetworkLoads(true);
                settings.setDomStorageEnabled(true);
                wv.addJavascriptInterface(bridge, JS_INTERFACE);
                wv.setWebChromeClient(new WebChromeClient() {
                    @Override
                    public boolean onConsoleMessage(ConsoleMessage m) {
                        if (m != null && m.message() != null && m.message().contains("Uncaught")) {
                            errorRef.compareAndSet(null, new IllegalStateException(m.message()));
                            initLatch.countDown();
                            potLatch.countDown();
                        }
                        return super.onConsoleMessage(m);
                    }
                });
                wv.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                        errorRef.compareAndSet(null, new IllegalStateException("WebView renderer gone"));
                        initLatch.countDown();
                        potLatch.countDown();
                        return true;
                    }
                });
                layoutAtScreenSize(wv);
                String injectedHtml = html.replaceFirst("</script>", "\n" + JS_INTERFACE + ".downloadAndRunBotguard()</script>");
                wv.loadDataWithBaseURL("https://www.youtube.com", injectedHtml, "text/html", "utf-8", null);
            } catch (Throwable t) {
                errorRef.compareAndSet(null, t);
                initLatch.countDown();
            }
        });

        try {
            if (!initLatch.await(20, TimeUnit.SECONDS) || errorRef.get() != null) {
                return null;
            }
            String u8Id = bytesToUint8ArrayJs(tvInfo.livingRoomPoTokenId.getBytes(StandardCharsets.UTF_8));
            String safeId = tvInfo.livingRoomPoTokenId.replace("\\", "\\\\").replace("\"", "\\\"");
            String obtainJs = "try { "
                    + "poTokenU8 = obtainPoToken(" + u8Id + "); "
                    + "poTokenU8String = ''; "
                    + "for (i = 0; i < poTokenU8.length; i++) { "
                    + "if (i !== 0) poTokenU8String += ','; "
                    + "poTokenU8String += poTokenU8[i]; } "
                    + JS_INTERFACE + ".onObtainPoTokenResult(\"" + safeId + "\", poTokenU8String); "
                    + "poTokenU8 = null; poTokenU8String = null; "
                    + "} catch (error) { " + JS_INTERFACE + ".onJsInitializationError(String(error)); }";
            evalJs(webViewHolder[0], obtainJs);

            if (!potLatch.await(10, TimeUnit.SECONDS) || errorRef.get() != null) {
                return null;
            }
            String poToken = poTokenRef.get();
            if (poToken == null || poToken.isEmpty()) {
                return null;
            }
            long exp = expirationHolder[0] > 0 ? expirationHolder[0]
                    : (System.currentTimeMillis() + 6L * 3600_000L);
            return new MintedResult(
                    new InnerTubeClient.TvPoTokenSession(poToken, tvInfo.visitorData, tvInfo.livingRoomPoTokenId, sts),
                    exp);
        } finally {
            mainHandler.post(() -> {
                WebView wv = webViewHolder[0];
                if (wv != null) {
                    try {
                        wv.stopLoading();
                        wv.removeJavascriptInterface(JS_INTERFACE);
                        wv.destroy();
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
    }

    private void evalJs(WebView wv, String js) {
        if (wv == null) {
            return;
        }
        mainHandler.post(() -> {
            try {
                wv.evaluateJavascript(js, null);
            } catch (Throwable ignored) {
            }
        });
    }

    private void layoutAtScreenSize(WebView wv) {
        DisplayMetrics metrics = new DisplayMetrics();
        DisplayManager dm = (DisplayManager) appContext.getSystemService(Context.DISPLAY_SERVICE);
        Display display = dm != null ? dm.getDisplay(Display.DEFAULT_DISPLAY) : null;
        if (display != null) {
            display.getRealMetrics(metrics);
        } else {
            metrics.setTo(appContext.getResources().getDisplayMetrics());
        }
        int w = Math.max(1280, metrics.widthPixels);
        int h = Math.max(720, metrics.heightPixels);
        wv.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        wv.layout(0, 0, w, h);
    }

    private TvPageInfo fetchTvPageInfo() throws Exception {
        Request req = new Request.Builder()
                .url(TV_URL)
                .get()
                .header("User-Agent", COBALT_USER_AGENT)
                .build();
        try (Response resp = httpClient.newCall(req).execute()) {
            if (!resp.isSuccessful() || resp.body() == null) {
                return null;
            }
            String html = resp.body().string();
            String visitorData = matchGroup1(html, "\"VISITOR_DATA\":\"([^\"]+)\"");
            if (visitorData == null) {
                visitorData = matchGroup1(html, "\"visitorData\":\"([^\"]+)\"");
            }
            String lrId = matchGroup1(html, "\"LIVING_ROOM_PO_TOKEN_ID\":\"([^\"]+)\"");
            if (lrId != null) {
                lrId = lrId.replace("\\u003d", "=");
            }
            String apiKey = matchGroup1(html, "\"INNERTUBE_API_KEY\":\"([^\"]+)\"");
            return new TvPageInfo(visitorData != null ? visitorData : "", lrId, apiKey);
        }
    }

    private TvConfigInfo fetchTvConfigInfo() throws Exception {
        Request req = new Request.Builder()
                .url(TV_CONFIG_URL)
                .get()
                .header("User-Agent", COBALT_USER_AGENT)
                .build();
        try (Response resp = httpClient.newCall(req).execute()) {
            if (!resp.isSuccessful() || resp.body() == null) {
                return null;
            }
            String body = resp.body().string();
            String jsUrl = matchGroup1(body, "\"WEB_PLAYER_CONTEXT_CONFIG_ID_LIVING_ROOM_WATCH\":\\{.*?\"jsUrl\":\"(.*?)\"");
            if (jsUrl != null) {
                jsUrl = jsUrl.replace("\\/", "/");
            }
            String reqKey = matchGroup1(body, "\"challengeRequestKey\":\"(.*?)\"");
            String rawChallenge = matchGroup1(body, "\"challengeParams\":\\{\"R\":\"(.*?[^\\\\])\",\"T\"");
            String unescaped = null;
            if (rawChallenge != null) {
                JsonObject obj = JsonParser.parseString("{\"challenge\":\"" + rawChallenge + "\"}").getAsJsonObject();
                unescaped = obj.get("challenge").getAsString();
            }
            return new TvConfigInfo(jsUrl, reqKey, unescaped);
        }
    }

    private int fetchTclSignatureTimestamp(String jsUrl) {
        if (cachedTclSts > 0) {
            return cachedTclSts;
        }
        if (jsUrl != null && !jsUrl.isEmpty()) {
            try {
                String fullUrl = jsUrl.startsWith("http") ? jsUrl : ("https://www.youtube.com" + jsUrl);
                Request req = new Request.Builder()
                        .url(fullUrl)
                        .get()
                        .header("User-Agent", COBALT_USER_AGENT)
                        .build();
                try (Response resp = httpClient.newCall(req).execute()) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        String js = resp.body().string();
                        String sts = matchGroup1(js, "signatureTimestamp:(\\d+)");
                        if (sts != null) {
                            cachedTclSts = Integer.parseInt(sts);
                            return cachedTclSts;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return DEFAULT_TV_STS;
    }

    private String buildParsedChallengeJson(String rawChallengeJson) throws Exception {
        JsonObject root = JsonParser.parseString(rawChallengeJson).getAsJsonObject();
        JsonObject bg = root.getAsJsonObject("bgChallenge");
        if (bg == null) {
            return null;
        }
        String interpreterPath = bg.getAsJsonObject("interpreterUrl")
                .get("privateDoNotAccessOrElseTrustedResourceUrlWrappedValue").getAsString();
        Request req = new Request.Builder()
                .url("https:" + interpreterPath)
                .get()
                .header("User-Agent", COBALT_USER_AGENT)
                .build();
        String script;
        try (Response resp = httpClient.newCall(req).execute()) {
            if (!resp.isSuccessful() || resp.body() == null) {
                return null;
            }
            script = resp.body().string();
        }
        JsonObject interp = new JsonObject();
        interp.addProperty("privateDoNotAccessOrElseSafeScriptWrappedValue", script);
        interp.addProperty("privateDoNotAccessOrElseTrustedResourceUrlWrappedValue", interpreterPath);

        JsonObject out = new JsonObject();
        out.add("interpreterJavascript", interp);
        out.addProperty("interpreterHash", bg.get("interpreterHash").getAsString());
        out.addProperty("program", bg.get("program").getAsString());
        out.addProperty("globalName", bg.get("globalName").getAsString());
        if (bg.has("clientExperimentsStateBlob") && !bg.get("clientExperimentsStateBlob").isJsonNull()) {
            out.addProperty("clientExperimentsStateBlob", bg.get("clientExperimentsStateBlob").getAsString());
        }
        return gson.toJson(out);
    }

    private String readAssetText(String name) {
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(appContext.getAssets().open(name), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private static String matchGroup1(String input, String regex) {
        if (input == null) {
            return null;
        }
        Matcher m = Pattern.compile(regex).matcher(input);
        return m.find() ? m.group(1) : null;
    }

    private static String base64ToUint8ArrayJs(String b64) {
        String std = b64.replace('-', '+').replace('_', '/').replace('.', '=');
        byte[] decoded = Base64.decode(std, Base64.DEFAULT);
        return bytesToUint8ArrayJs(decoded);
    }

    private static String bytesToUint8ArrayJs(byte[] bytes) {
        StringBuilder sb = new StringBuilder("new Uint8Array([");
        for (int i = 0; i < bytes.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(bytes[i] & 0xFF);
        }
        sb.append("])");
        return sb.toString();
    }

    private static String u8CsvToBase64Url(String csv) {
        String[] parts = csv.split(",");
        byte[] out = new byte[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = (byte) (Integer.parseInt(parts[i].trim()) & 0xFF);
        }
        return Base64.encodeToString(out, Base64.NO_WRAP)
                .replace('+', '-')
                .replace('/', '_');
    }

    private static final class TvPageInfo {
        final String visitorData;
        final String livingRoomPoTokenId;
        final String apiKey;

        TvPageInfo(String visitorData, String livingRoomPoTokenId, String apiKey) {
            this.visitorData = visitorData;
            this.livingRoomPoTokenId = livingRoomPoTokenId;
            this.apiKey = apiKey;
        }
    }

    private static final class TvConfigInfo {
        final String jsUrl;
        final String requestKey;
        final String challengeJson;

        TvConfigInfo(String jsUrl, String requestKey, String challengeJson) {
            this.jsUrl = jsUrl;
            this.requestKey = requestKey;
            this.challengeJson = challengeJson;
        }
    }

    private static final class MintedResult {
        final InnerTubeClient.TvPoTokenSession session;
        final long expirationMs;

        MintedResult(InnerTubeClient.TvPoTokenSession session, long expirationMs) {
            this.session = session;
            this.expirationMs = expirationMs;
        }
    }
}
