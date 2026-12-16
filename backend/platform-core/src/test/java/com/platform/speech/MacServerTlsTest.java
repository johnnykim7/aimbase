package com.platform.speech;

import com.platform.speech.voice.JdkSttStreamClient;
import com.platform.speech.voice.SttStreamClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CR-247: 맥 구간 암호화와 회의 듣기 웹소켓 클라이언트(TC-MTG-004 머리값, TC-MTG-008, BIZ-368).
 * 받아쓰기 서버 자리에 웹소켓 핸드셰이크만 하는 작은 서버를 두고, 시험 인증서로 TLS 를 건다.
 */
class MacServerTlsTest {

    private static final Duration WAIT = Duration.ofSeconds(10);
    private static TestMacCert cert;

    @TempDir
    static Path certDir;

    private final JdkSttStreamClient client = new JdkSttStreamClient(new MacServerTls());
    private RawWsServer server;

    @BeforeAll
    static void makeCert() throws Exception {
        cert = TestMacCert.create(certDir);
    }

    @AfterEach
    void tearDown() {
        if (server != null) server.close();
    }

    @Test
    @DisplayName("TC-MTG-008 지문은 콜론과 대소문자를 가리지 않고, 없으면 null, 모양이 틀리거나 http 면 설정 오류")
    void fingerprintRules() {
        String fp = cert.sha256;
        String colons = fp.toUpperCase(Locale.ROOT).replaceAll("(..)(?!$)", "$1:");
        assertThat(MacServerTls.fingerprint(cfg(colons), "https://mac.example:8292")).isEqualTo(fp);
        assertThat(MacServerTls.fingerprint(new HashMap<>(), "http://mac.example:8291")).isNull();
        assertThatThrownBy(() -> MacServerTls.fingerprint(cfg("abc"), "https://mac.example:8292"))
                .isInstanceOf(MacServerTls.ConfigException.class);
        assertThatThrownBy(() -> MacServerTls.fingerprint(cfg(fp), "http://mac.example:8291"))
                .isInstanceOf(MacServerTls.ConfigException.class);
    }

    @Test
    @DisplayName("TC-MTG-004 회의 듣기는 /meeting 에 머리값 X-Api-Key 로 붙고 주소에 키를 싣지 않는다")
    void meetingUsesHeaderKey() throws Exception {
        server = new RawWsServer(new ServerSocket(0, 50, InetAddress.getLoopbackAddress()));
        SttStreamClient.Stream stream = client.openMeeting("http://127.0.0.1:" + server.port() + "/", "k-stt", null,
                WAIT, new Quiet()).get(10, TimeUnit.SECONDS);
        stream.sendText("{\"type\":\"start\"}");

        String head = server.head.get(10, TimeUnit.SECONDS);
        assertThat(head).startsWith("GET /meeting HTTP/1.1");
        assertThat(head.toLowerCase(Locale.ROOT)).contains("x-api-key: k-stt");
        assertThat(head).doesNotContain("api_key=");
        assertThat(server.firstText.get(10, TimeUnit.SECONDS)).isEqualTo("{\"type\":\"start\"}");
        stream.close();
    }

    @Test
    @DisplayName("TC-CHT-125 실시간 받아쓰기도 /stream 에 머리값 X-Api-Key 로 붙고 주소에 키를 싣지 않는다")
    void streamUsesHeaderKey() throws Exception {
        server = new RawWsServer(new ServerSocket(0, 50, InetAddress.getLoopbackAddress()));
        SttStreamClient.Stream stream = client.open("http://127.0.0.1:" + server.port() + "/", "k-stt", null, "s1",
                WAIT, new Quiet()).get(10, TimeUnit.SECONDS);

        String head = server.head.get(10, TimeUnit.SECONDS);
        assertThat(head).startsWith("GET /stream?session_id=s1 HTTP/1.1");
        assertThat(head.toLowerCase(Locale.ROOT)).contains("x-api-key: k-stt");
        assertThat(head).doesNotContain("api_key=");
        stream.close();
    }

    @Test
    @DisplayName("TC-MTG-008 연결에 맞는 지문이면 https 받아쓰기 서버에 wss 로 붙는다(인증서 이름이 주소와 달라도)")
    void pinnedCertificateConnects() throws Exception {
        server = new RawWsServer(cert.serverContext.getServerSocketFactory()
                .createServerSocket(0, 50, InetAddress.getLoopbackAddress()));
        SttStreamClient.Stream stream = client.openMeeting("https://127.0.0.1:" + server.port(), "k-stt", cert.sha256,
                WAIT, new Quiet()).get(10, TimeUnit.SECONDS);
        stream.sendText("{\"type\":\"start\"}");

        assertThat(server.firstText.get(10, TimeUnit.SECONDS)).isEqualTo("{\"type\":\"start\"}");
        stream.close();
    }

    @Test
    @DisplayName("TC-MTG-008 지문이 다르면 붙지 않는다")
    void otherCertificateRejected() throws Exception {
        server = new RawWsServer(cert.serverContext.getServerSocketFactory()
                .createServerSocket(0, 50, InetAddress.getLoopbackAddress()));
        String other = "0".repeat(64);
        CompletableFuture<SttStreamClient.Stream> open = client.openMeeting("https://127.0.0.1:" + server.port(), "k-stt",
                other, WAIT, new Quiet());

        assertThatThrownBy(() -> open.get(10, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class);
        assertThatThrownBy(() -> server.head.get(10, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class);
    }

    @Test
    @DisplayName("TC-MTG-008 지문이 없으면 시험 인증서를 믿지 않는다(일반 TLS 그대로)")
    void noFingerprintKeepsDefaultTrust() throws Exception {
        server = new RawWsServer(cert.serverContext.getServerSocketFactory()
                .createServerSocket(0, 50, InetAddress.getLoopbackAddress()));
        CompletableFuture<SttStreamClient.Stream> open = client.openMeeting("https://127.0.0.1:" + server.port(), "k-stt",
                null, WAIT, new Quiet());

        assertThatThrownBy(() -> open.get(10, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class);
    }

    private static Map<String, Object> cfg(String fp) {
        Map<String, Object> cfg = new HashMap<>();
        cfg.put(MacServerTls.CONFIG_KEY, fp);
        return cfg;
    }

    static final class Quiet implements SttStreamClient.Listener {
        @Override
        public void onText(String json) {
        }

        @Override
        public void onClosed(int code, String reason) {
        }

        @Override
        public void onError(Throwable error) {
        }
    }

    /** 웹소켓 핸드셰이크를 받고 첫 글 하나를 읽는 서버. 받아쓰기 서버 대신 머리값과 TLS 만 본다. */
    static final class RawWsServer implements AutoCloseable {
        private static final String GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
        final CompletableFuture<String> head = new CompletableFuture<>();
        final CompletableFuture<String> firstText = new CompletableFuture<>();
        private final ServerSocket server;
        private volatile Socket socket;

        RawWsServer(ServerSocket server) {
            this.server = server;
            Thread t = new Thread(this::serve, "raw-ws-server");
            t.setDaemon(true);
            t.start();
        }

        int port() {
            return server.getLocalPort();
        }

        private void serve() {
            try {
                socket = server.accept();
                InputStream in = socket.getInputStream();
                String h = readHead(in);
                head.complete(h);
                String key = null;
                for (String line : h.split("\r\n")) {
                    if (line.toLowerCase(Locale.ROOT).startsWith("sec-websocket-key:")) key = line.substring(18).trim();
                }
                byte[] digest = MessageDigest.getInstance("SHA-1").digest((key + GUID).getBytes(StandardCharsets.US_ASCII));
                OutputStream out = socket.getOutputStream();
                out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                        + "Sec-WebSocket-Accept: " + Base64.getEncoder().encodeToString(digest) + "\r\n\r\n")
                        .getBytes(StandardCharsets.US_ASCII));
                out.flush();
                firstText.complete(readTextFrame(in));
            } catch (Exception e) {
                head.completeExceptionally(e);
                firstText.completeExceptionally(e);
            }
        }

        private static String readHead(InputStream in) throws IOException {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            int matched = 0;
            byte[] end = {'\r', '\n', '\r', '\n'};
            while (matched < 4) {
                int b = in.read();
                if (b < 0) throw new IOException("핸드셰이크 도중 끊김");
                buf.write(b);
                matched = b == end[matched] ? matched + 1 : (b == '\r' ? 1 : 0);
            }
            return buf.toString(StandardCharsets.US_ASCII);
        }

        /** 클라이언트가 보낸 짧은 글 한 프레임(126바이트 미만, 가림 있음). */
        private static String readTextFrame(InputStream in) throws IOException {
            in.read();
            int len = in.read() & 0x7F;
            byte[] mask = in.readNBytes(4);
            byte[] payload = in.readNBytes(len);
            for (int i = 0; i < payload.length; i++) payload[i] ^= mask[i % 4];
            return new String(payload, StandardCharsets.UTF_8);
        }

        @Override
        public void close() {
            try {
                if (socket != null) socket.close();
                server.close();
            } catch (IOException ignored) {
                // 시험 정리
            }
        }
    }
}
