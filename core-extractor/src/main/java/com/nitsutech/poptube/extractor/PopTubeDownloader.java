package com.nitsutech.poptube.extractor;

import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;

/**
 * OkHttp-backed {@link Downloader} implementation for NewPipeExtractor.
 */
public final class PopTubeDownloader extends Downloader {

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

    private static PopTubeDownloader instance;
    private final OkHttpClient client;

    private PopTubeDownloader(OkHttpClient client) {
        this.client = client;
    }

    public static synchronized PopTubeDownloader getInstance() {
        if (instance == null) {
            OkHttpClient okHttpClient = new OkHttpClient.Builder()
                    .readTimeout(30, TimeUnit.SECONDS)
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .build();
            instance = new PopTubeDownloader(okHttpClient);
        }
        return instance;
    }

    public OkHttpClient getHttpClient() {
        return client;
    }

    @Override
    public Response execute(Request request) throws IOException, ReCaptchaException {
        String httpMethod = request.httpMethod();
        String url = request.url();
        byte[] dataToSend = request.dataToSend();

        RequestBody body = null;
        if (dataToSend != null) {
            body = RequestBody.create(dataToSend, MediaType.parse("application/json; charset=utf-8"));
        } else if ("POST".equalsIgnoreCase(httpMethod) || "PUT".equalsIgnoreCase(httpMethod)) {
            body = RequestBody.create(new byte[0], null);
        }

        okhttp3.Request.Builder builder = new okhttp3.Request.Builder()
                .method(httpMethod, body)
                .url(url)
                .header("User-Agent", USER_AGENT);

        for (Map.Entry<String, List<String>> header : request.headers().entrySet()) {
            String key = header.getKey();
            List<String> values = header.getValue();
            if (key == null || values == null || values.isEmpty()) {
                continue;
            }
            builder.removeHeader(key);
            for (String value : values) {
                builder.addHeader(key, value);
            }
        }

        try (okhttp3.Response response = client.newCall(builder.build()).execute()) {
            if (response.code() == 429) {
                throw new ReCaptchaException("reCAPTCHA Challenge requested", url);
            }
            ResponseBody responseBody = response.body();
            String bodyString = responseBody != null ? responseBody.string() : "";
            String finalUrl = response.request().url().toString();
            return new Response(
                    response.code(),
                    response.message(),
                    response.headers().toMultimap(),
                    bodyString,
                    finalUrl
            );
        }
    }
}
