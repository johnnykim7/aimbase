package com.platform.speech;

import org.springframework.stereotype.Component;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;
import java.net.Socket;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * CR-247: 맥 받아쓰기 서버와 음성 엔진은 맥에서 만든 자체 서명 인증서를 쓴다. 연결 config 의
 * {@code tls_cert_sha256} 이 있으면 서버가 내민 맨 끝 인증서의 SHA-256 이 그 값과 같을 때만 믿는다(BIZ-368).
 * 지문으로 고정하므로 인증 기관과 호스트 이름은 보지 않는다. 공유기 주소로 붙어 이름이 인증서와 맞지 않기 때문이다.
 */
@Component
public class MacServerTls {

    public static final String CONFIG_KEY = "tls_cert_sha256";

    private static final Pattern SHA256_HEX = Pattern.compile("[0-9a-f]{64}");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(15);

    private final HttpClient plain = builder().build();
    private final Map<String, HttpClient> pinned = new ConcurrentHashMap<>();

    /** 연결 설정이 지문 규칙에 맞지 않는다. 부르는 쪽은 서버가 없는 것과 같이 다룬다. */
    public static final class ConfigException extends RuntimeException {
        public ConfigException(String message) {
            super(message);
        }
    }

    /**
     * 연결 config 의 지문. 콜론과 대소문자는 가리지 않는다.
     *
     * @return 지문이 없으면 null
     * @throws ConfigException 모양이 틀렸거나 지문이 있는데 base_url 이 https 가 아닐 때
     */
    public static String fingerprint(Map<String, Object> cfg, String baseUrl) {
        Object raw = cfg == null ? null : cfg.get(CONFIG_KEY);
        if (raw == null || String.valueOf(raw).isBlank()) return null;
        String fp = String.valueOf(raw).trim().replace(":", "").toLowerCase(Locale.ROOT);
        if (!SHA256_HEX.matcher(fp).matches()) {
            throw new ConfigException(CONFIG_KEY + " 는 SHA-256 16진수 64자여야 합니다");
        }
        if (baseUrl == null || !baseUrl.trim().toLowerCase(Locale.ROOT).startsWith("https://")) {
            throw new ConfigException(CONFIG_KEY + " 가 있으면 base_url 은 https 여야 합니다");
        }
        return fp;
    }

    /** 지문이 null 이면 평문과 일반 TLS 를 쓰는 클라이언트, 아니면 그 지문만 믿는 클라이언트. */
    public HttpClient client(String fingerprint) {
        if (fingerprint == null) return plain;
        return pinned.computeIfAbsent(fingerprint, fp -> builder().sslContext(pinnedContext(fp)).build());
    }

    /** {@link #fingerprint} 와 {@link #client(String)} 를 한 번에. */
    public HttpClient client(Map<String, Object> cfg, String baseUrl) {
        return client(fingerprint(cfg, baseUrl));
    }

    private static HttpClient.Builder builder() {
        return HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                // 맥 서버 uvicorn(h11)은 HTTP/1.1 전용이다. h2c 업그레이드를 시도하면 본문이 유실된다(CR-133).
                .version(HttpClient.Version.HTTP_1_1);
    }

    static SSLContext pinnedContext(String fingerprint) {
        try {
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{new PinnedTrustManager(fingerprint)}, null);
            return ctx;
        } catch (Exception e) {
            throw new IllegalStateException("지문 고정 TLS 를 만들지 못했습니다", e);
        }
    }

    public static String sha256(X509Certificate cert) throws CertificateException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()));
        } catch (NoSuchAlgorithmException e) {
            throw new CertificateException(e);
        }
    }

    /**
     * 확장 신뢰 관리자로 두어야 JDK 가 호스트 이름 검사를 덧붙이지 않는다. 일반 신뢰 관리자를 넘기면 JDK 가
     * 감싸면서 이름 검사를 더해 공유기 주소로는 붙지 못한다.
     */
    static final class PinnedTrustManager extends X509ExtendedTrustManager {
        private final byte[] fingerprint;

        PinnedTrustManager(String fingerprint) {
            this.fingerprint = fingerprint.getBytes(StandardCharsets.US_ASCII);
        }

        private void check(X509Certificate[] chain) throws CertificateException {
            if (chain == null || chain.length == 0) throw new CertificateException("인증서가 없습니다");
            if (!MessageDigest.isEqual(fingerprint, sha256(chain[0]).getBytes(StandardCharsets.US_ASCII))) {
                throw new CertificateException("맥 서버 인증서 지문이 연결 설정과 다릅니다");
            }
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            check(chain);
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket) throws CertificateException {
            check(chain);
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine) throws CertificateException {
            check(chain);
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            throw new CertificateException("클라이언트 인증서는 받지 않습니다");
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket) throws CertificateException {
            throw new CertificateException("클라이언트 인증서는 받지 않습니다");
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine) throws CertificateException {
            throw new CertificateException("클라이언트 인증서는 받지 않습니다");
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
