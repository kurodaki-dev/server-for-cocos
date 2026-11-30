package dev.kurodaki.serverforcocos.local;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Creates (once) and loads the self-signed RSA key used to sign games built on this phone.
 * The X.509 certificate is encoded by hand (DER) so no BouncyCastle is needed.
 */
public final class DevCert {
    public final PrivateKey key;
    public final X509Certificate cert;

    private DevCert(PrivateKey key, X509Certificate cert) { this.key = key; this.cert = cert; }

    public static synchronized DevCert loadOrCreate(File dir, String commonName) throws Exception {
        File k = new File(dir, "game-key.pk8"), c = new File(dir, "game-cert.der");
        if (k.exists() && c.exists()) {
            PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(read(k)));
            X509Certificate cert = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(read(c)));
            return new DevCert(key, cert);
        }
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048, new SecureRandom());
        KeyPair kp = g.generateKeyPair();
        byte[] der = selfSigned(kp, commonName, 30);
        X509Certificate cert = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
        cert.verify(kp.getPublic());
        write(k, kp.getPrivate().getEncoded());
        write(c, der);
        return new DevCert(kp.getPrivate(), cert);
    }

    /** DER-encoded v3 self-signed certificate, sha256WithRSA. */
    public static byte[] selfSigned(KeyPair kp, String cn, int years) throws Exception {
        byte[] sigAlg = seq(oid(new int[]{1, 2, 840, 113549, 1, 1, 11}), new byte[]{0x05, 0x00});
        byte[] name = seq(set(seq(oid(new int[]{2, 5, 4, 3}), tlv(0x0c, cn.getBytes("UTF-8")))));
        long now = System.currentTimeMillis();
        Date from = new Date(now - 24L * 3600 * 1000);
        Date to = new Date(now + years * 365L * 24 * 3600 * 1000);
        byte[] validity = seq(time(from), time(to));
        byte[] serial = tlv(0x02, new BigInteger(63, new SecureRandom()).add(BigInteger.ONE).toByteArray());
        byte[] version = tlv(0xa0, tlv(0x02, new byte[]{2}));
        byte[] tbs = seq(version, serial, sigAlg, name, validity, name, kp.getPublic().getEncoded());
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(kp.getPrivate());
        s.update(tbs);
        byte[] sig = s.sign();
        byte[] bits = new byte[sig.length + 1];
        System.arraycopy(sig, 0, bits, 1, sig.length);
        return seq(tbs, sigAlg, tlv(0x03, bits));
    }

    private static byte[] time(Date d) throws IOException {
        SimpleDateFormat y = new SimpleDateFormat("yyyy", Locale.US);
        y.setTimeZone(TimeZone.getTimeZone("UTC"));
        boolean utc = Integer.parseInt(y.format(d)) < 2050;
        SimpleDateFormat f = new SimpleDateFormat(utc ? "yyMMddHHmmss'Z'" : "yyyyMMddHHmmss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return tlv(utc ? 0x17 : 0x18, f.format(d).getBytes("US-ASCII"));
    }

    private static byte[] oid(int[] parts) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(parts[0] * 40 + parts[1]);
        for (int i = 2; i < parts.length; i++) {
            int v = parts[i];
            byte[] tmp = new byte[5];
            int n = 0;
            do { tmp[n++] = (byte) (v & 0x7f); v >>>= 7; } while (v != 0);
            for (int j = n - 1; j >= 0; j--) o.write(tmp[j] | (j > 0 ? 0x80 : 0));
        }
        return tlv(0x06, o.toByteArray());
    }

    private static byte[] seq(byte[]... items) throws IOException { return tlv(0x30, concat(items)); }
    private static byte[] set(byte[]... items) throws IOException { return tlv(0x31, concat(items)); }

    private static byte[] concat(byte[]... items) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] b : items) o.write(b);
        return o.toByteArray();
    }

    private static byte[] tlv(int tag, byte[] value) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(tag);
        int len = value.length;
        if (len < 0x80) o.write(len);
        else if (len < 0x100) { o.write(0x81); o.write(len); }
        else if (len < 0x10000) { o.write(0x82); o.write(len >> 8); o.write(len & 0xff); }
        else { o.write(0x83); o.write(len >> 16); o.write((len >> 8) & 0xff); o.write(len & 0xff); }
        o.write(value);
        return o.toByteArray();
    }

    private static byte[] read(File f) throws IOException { return ApkAssembler.readFile(f); }

    private static void write(File f, byte[] b) throws IOException {
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(b); }
    }
}
