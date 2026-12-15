package com.platform.speech;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.concurrent.TimeUnit;

/**
 * CR-247 시험용 맥 서버 인증서. 맥 설치 스크립트처럼 자체 서명 인증서를 그 자리에서 만들고, 시험이 끝나면 임시 폴더째 버린다.
 * 키를 저장소에 두지 않으려고 JDK keytool 로 매번 만든다.
 */
public final class TestMacCert {

    private static final char[] PASS = "test-only".toCharArray();

    public final SSLContext serverContext;
    public final String sha256;

    private TestMacCert(SSLContext serverContext, String sha256) {
        this.serverContext = serverContext;
        this.sha256 = sha256;
    }

    public static TestMacCert create(Path dir) throws Exception {
        Path store = dir.resolve("mac.p12");
        String keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
        Process p = new ProcessBuilder(keytool, "-genkeypair", "-alias", "mac", "-keyalg", "EC", "-groupname", "secp256r1",
                "-dname", "CN=aimbase-transcribe", "-validity", "2", "-storetype", "PKCS12",
                "-keystore", store.toString(), "-storepass", new String(PASS), "-keypass", new String(PASS))
                .redirectErrorStream(true).start();
        if (!p.waitFor(60, TimeUnit.SECONDS) || p.exitValue() != 0) {
            throw new IllegalStateException("keytool 실패: " + new String(p.getInputStream().readAllBytes()));
        }
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(store)) {
            ks.load(in, PASS);
        }
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, PASS);
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(kmf.getKeyManagers(), null, null);
        return new TestMacCert(ctx, MacServerTls.sha256((X509Certificate) ks.getCertificate("mac")));
    }
}
