package com.exiledradio.backportcore.sound.client;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import javax.annotation.Nullable;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * Lets an old Java 8 download from Mojang's server. Its certificate is signed under DigiCert Global Root G2, which Java
 * only knows since 8u91: the 8u51 of older launchers refused every file ("PKIX path building failed"). Such a Java gets
 * its own list of authorities plus that one, for {@link MojangAssets}' connections only; host names and dates are
 * checked as always. A Java that knows the authority keeps its own factory.
 *
 * <p>Needs nothing of the game, so it can be run with an old Java by itself.
 */
final class MojangTrust {

    /** DigiCert Global Root G2, valid to 2038. SHA-256 cb3ccbb76031e5e0138f8dd39a23f9de47ffc35e43c1144cea27d46a5ab1cb5f. */
    private static final String ROOT = ""
            + "MIIDjjCCAnagAwIBAgIQAzrx5qcRqaC7KGSxHQn65TANBgkqhkiG9w0BAQsFADBhMQswCQYDVQQGEwJVUzEVMBMGA1UEChMMRGlnaUNlcnQgSW"
            + "5jMRkwFwYDVQQLExB3d3cuZGlnaWNlcnQuY29tMSAwHgYDVQQDExdEaWdpQ2VydCBHbG9iYWwgUm9vdCBHMjAeFw0xMzA4MDExMjAwMDBaFw0z"
            + "ODAxMTUxMjAwMDBaMGExCzAJBgNVBAYTAlVTMRUwEwYDVQQKEwxEaWdpQ2VydCBJbmMxGTAXBgNVBAsTEHd3dy5kaWdpY2VydC5jb20xIDAeBg"
            + "NVBAMTF0RpZ2lDZXJ0IEdsb2JhbCBSb290IEcyMIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAuzfNNNx7a8myaJCtSnX/RrohCgiN"
            + "9RlUyfuI2/Ou8jqJkTx65qsGGmvPrC3oXgkkRLpimn7Wo6h+4FR1IAWsULecYxpsMNzaHxmx1x7e/dfgy5SDN67sH0NO3Xss0r0upS/kqbitOt"
            + "SZpLYl6ZtrAGCSYP9PIUkY92eQq2EGnI/yuum06ZIya7XzV+hdG82MHauVBJVJ8zUtluNJbd134/tJS7SsVQepj5WztCO7TG1F8PapspUwtP1M"
            + "VYwnSlcUfIKdzXOS0xZKBgyMUNGPHgm+F6HmIcr9g+UQvIOlCsRnKPZzFBQ9RnbDhxSJITRNrw9FDKZJobq7nMWxM4MphQIDAQABo0IwQDAPBg"
            + "NVHRMBAf8EBTADAQH/MA4GA1UdDwEB/wQEAwIBhjAdBgNVHQ4EFgQUTiJUIBiV5uNu5g/6+rkS7QYXjzkwDQYJKoZIhvcNAQELBQADggEBAGBn"
            + "KJRvDkhj6zHd6mcY1Yl9PMWLSn/pvtsrF9+wX3N3KjITOYFnQoQj8kVnNeyIv/iPsGEMNKSuIEyExtv4NeF22d+mQrvHRAiGfzZ0JFrabA0UWT"
            + "W98kndth/Jsw1HKj2ZL7tcu7XUIOGZX1NGFdtom/DzMNU+MeKNhJ7jitralj41E6Vf8PlwUHBHQRFXGU7Aj64GxJUTFy8bJZ918rGOmaFvE7FB"
            + "cf6IKshPECBV1/MUReXgRPTqh5Uykw7+U0b6LJ3/iyK5S9kJRaTepLiaWN0bfVKfjllDiIGknibVb63dDcY3fe0Dkhvld1927jyNxF1WW6LZZm"
            + "6zNTflMrY=";

    private static boolean made;
    @Nullable
    private static SSLSocketFactory factory;

    private MojangTrust() {
    }

    /** @return the factory to connect with, or null where Java's own does */
    @Nullable
    static synchronized SSLSocketFactory factory() throws IOException {
        if (!made) {
            try {
                factory = make();
            } catch (GeneralSecurityException e) {
                throw new IOException(e);
            }
            made = true;
        }
        return factory;
    }

    @Nullable
    private static SSLSocketFactory make() throws GeneralSecurityException, IOException {
        X509Certificate root = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(Base64.getDecoder().decode(ROOT)));
        KeyStore all = KeyStore.getInstance(KeyStore.getDefaultType());
        all.load(null, null);
        int n = 0;
        for (X509Certificate known : trust(null).getAcceptedIssuers()) {
            if (known.equals(root)) {
                return null;
            }
            all.setCertificateEntry("java" + n++, known);
        }
        all.setCertificateEntry("digicertglobalrootg2", root);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[]{trust(all)}, null);
        return context.getSocketFactory();
    }

    /** @param keys the authorities, or null for Java's own */
    private static X509TrustManager trust(@Nullable KeyStore keys) throws GeneralSecurityException {
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init(keys);
        for (TrustManager m : f.getTrustManagers()) {
            if (m instanceof X509TrustManager) {
                return (X509TrustManager) m;
            }
        }
        throw new GeneralSecurityException("Java has no X.509 trust manager");
    }
}
