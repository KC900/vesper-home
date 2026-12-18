package com.vesper.home;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509ExtendedTrustManager;

/**
 * Pairs Vesper with the TV it runs on (1.8.0, {@link HomeUnlock}): what "adb pair" does on a computer, with the six
 * digits Android's Wireless debugging shows. After it, Android accepts the key without asking. Our own code, written
 * from how Android does it: TLS 1.3, SPAKE2 on edwards25519 as BoringSSL does it, HKDF-SHA256 and AES-128-GCM.
 * Android 12 and newer: the one part that can't be written by hand is SSLSockets.exportKeyingMaterial (API 31).
 */
final class AdbPair {
    private AdbPair() {}

    /** FAILED: the two ends didn't agree. Mostly other digits, but a dropped connection looks the same from here. */
    static final int OK = 0, UNREACHABLE = 1, FAILED = 2;
    private static final int PEER_INFO_SIZE = 8192;

    /** {@code publicKey}: the key as adb writes it ("base64 name"). Blocks; never on the main thread. */
    static int pair(int port, String code, KeyPair keys, String publicKey) {
        Socket raw = new Socket();
        try {
            try {
                raw.connect(new InetSocketAddress("127.0.0.1", port), 3000);
            } catch (java.io.IOException e) {
                return UNREACHABLE;
            }
            raw.setSoTimeout(10000);
            SSLSocket tls = tls(raw, port, keys);
            byte[] exported = exportKey(tls);
            byte[] digits = code.getBytes(StandardCharsets.US_ASCII);
            byte[] password = Arrays.copyOf(digits, digits.length + exported.length);
            System.arraycopy(exported, 0, password, digits.length, exported.length);

            DataInputStream in = new DataInputStream(tls.getInputStream());
            OutputStream out = tls.getOutputStream();
            Spake2 me = new Spake2(true, password);
            send(out, 0, me.message);
            byte[] key = hkdf(me.finish(read(in, 0)));
            byte[] info = new byte[PEER_INFO_SIZE]; // type 0 (a public key), then the key, zeros to the end
            byte[] pub = publicKey.getBytes(StandardCharsets.US_ASCII);
            System.arraycopy(pub, 0, info, 1, pub.length);
            send(out, 1, gcm(Cipher.ENCRYPT_MODE, key, info));
            // With other digits the two ends have other keys: the TV can't read ours and hangs up, or we can't read its answer
            return gcm(Cipher.DECRYPT_MODE, key, read(in, 1)).length == PEER_INFO_SIZE ? OK : FAILED;
        } catch (Throwable t) {
            android.util.Log.w("VesperHome", "pairing: " + t);
            return FAILED;
        } finally {
            try { raw.close(); } catch (Throwable ignored) {}
        }
    }

    private static void send(OutputStream out, int type, byte[] data) throws Exception {
        out.write(ByteBuffer.allocate(6 + data.length).put((byte) 1).put((byte) type).putInt(data.length).put(data).array());
        out.flush();
    }

    private static byte[] read(DataInputStream in, int type) throws java.io.IOException {
        int version = in.readByte(), got = in.readByte(), len = in.readInt();
        if (version != 1 || got != type || len <= 0 || len > PEER_INFO_SIZE * 2) throw new java.io.IOException("unexpected packet");
        byte[] b = new byte[len];
        in.readFully(b);
        return b;
    }

    private static byte[] hkdf(byte[] secret) throws Exception {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(new byte[32], "HmacSHA256"));
        byte[] prk = m.doFinal(secret);
        m.init(new SecretKeySpec(prk, "HmacSHA256"));
        m.update("adb pairing_auth aes-128-gcm key".getBytes(StandardCharsets.US_ASCII));
        return Arrays.copyOf(m.doFinal(new byte[] {1}), 16);
    }

    /** One message each way, so the counter in the nonce is always 0. */
    private static byte[] gcm(int mode, byte[] key, byte[] data) throws java.security.GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, new byte[12]));
        return c.doFinal(data);
    }

    // ---------------------------------------------------------------- TLS, for pairing and for connecting after it

    /** TLS 1.3 over a socket to this TV, showing a certificate with Vesper's own adb key in it. */
    static SSLSocket tls(Socket raw, int port, final KeyPair keys) throws Exception {
        final X509Certificate cert = certificate(keys);
        KeyManager km = new X509ExtendedKeyManager() {
            @Override public String[] getClientAliases(String t, Principal[] i) { return new String[] {"vesper"}; }
            @Override public String chooseClientAlias(String[] t, Principal[] i, Socket s) { return "vesper"; }
            @Override public String chooseEngineClientAlias(String[] t, Principal[] i, SSLEngine e) { return "vesper"; }
            @Override public String[] getServerAliases(String t, Principal[] i) { return null; }
            @Override public String chooseServerAlias(String t, Principal[] i, Socket s) { return null; }
            @Override public X509Certificate[] getCertificateChain(String a) { return new X509Certificate[] {cert}; }
            @Override public PrivateKey getPrivateKey(String a) { return keys.getPrivate(); }
        };
        // The TV's certificate is one it made itself, so there is nothing to look up: adb on a computer doesn't check it
        // either. Pairing proves both ends by the six digits; after that the socket never leaves this TV (127.0.0.1).
        TrustManager tm = new X509ExtendedTrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] c, String t) {}
            @Override public void checkServerTrusted(X509Certificate[] c, String t) {}
            @Override public void checkClientTrusted(X509Certificate[] c, String t, Socket s) {}
            @Override public void checkServerTrusted(X509Certificate[] c, String t, Socket s) {}
            @Override public void checkClientTrusted(X509Certificate[] c, String t, SSLEngine e) {}
            @Override public void checkServerTrusted(X509Certificate[] c, String t, SSLEngine e) {}
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
        SSLContext ctx = SSLContext.getInstance("TLSv1.3");
        ctx.init(new KeyManager[] {km}, new TrustManager[] {tm}, new SecureRandom());
        SSLSocket s = (SSLSocket) ctx.getSocketFactory().createSocket(raw, "127.0.0.1", port, true);
        s.setEnabledProtocols(new String[] {"TLSv1.3"});
        s.setUseClientMode(true);
        s.startHandshake();
        return s;
    }

    /** 64 bytes both ends of this TLS connection know and nobody else does. By name: newer than the SDK here. */
    private static byte[] exportKey(SSLSocket s) throws Exception {
        return (byte[]) Class.forName("android.net.ssl.SSLSockets")
                .getMethod("exportKeyingMaterial", SSLSocket.class, String.class, byte[].class, int.class)
                .invoke(null, s, "adb-label\0", null, 64);
    }

    /** The self-signed certificate adb makes: C=US, O=Android, CN=Adb, with this key, for ten years. */
    static X509Certificate certificate(KeyPair keys) throws Exception {
        byte[] alg = der(0x30, der(0x06, new byte[] {0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 1, 1, 11}), der(0x05)); // sha256WithRSA
        byte[] name = der(0x30, rdn(6, 0x13, "US"), rdn(10, 0x0c, "Android"), rdn(3, 0x0c, "Adb"));
        java.text.SimpleDateFormat utc = new java.text.SimpleDateFormat("yyMMddHHmmss'Z'", java.util.Locale.ROOT);
        utc.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        long now = System.currentTimeMillis();
        byte[] valid = der(0x30, der(0x17, ascii(utc.format(new java.util.Date(now - 86400_000L)))),
                der(0x17, ascii(utc.format(new java.util.Date(now + 3650 * 86400_000L)))));
        byte[] body = der(0x30, der(0xa0, der(0x02, new byte[] {2})), der(0x02, new byte[] {1}), alg, name, valid, name, keys.getPublic().getEncoded());
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(keys.getPrivate());
        sig.update(body);
        byte[] bits = sig.sign();
        byte[] all = der(0x30, body, alg, der(0x03, new byte[] {0}, bits));
        return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new java.io.ByteArrayInputStream(all));
    }

    private static byte[] ascii(String s) { return s.getBytes(StandardCharsets.US_ASCII); }

    private static byte[] rdn(int attribute, int type, String value) {
        return der(0x31, der(0x30, der(0x06, new byte[] {0x55, 4, (byte) attribute}), der(type, ascii(value))));
    }

    private static byte[] der(int tag, byte[]... parts) {
        ByteArrayOutputStream in = new ByteArrayOutputStream(), out = new ByteArrayOutputStream();
        for (byte[] p : parts) in.write(p, 0, p.length);
        int n = in.size();
        out.write(tag);
        if (n < 128) out.write(n);
        else if (n < 256) { out.write(0x81); out.write(n); }
        else { out.write(0x82); out.write(n >> 8); out.write(n); }
        out.write(in.toByteArray(), 0, n);
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- SPAKE2 on edwards25519, as BoringSSL does it

    /** One exchange. Both ends mix the password into what they send; only with the same one do they get the same key. */
    static final class Spake2 {
        private static final BigInteger P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
        private static final BigInteger ORDER = BigInteger.ONE.shiftLeft(252).add(new BigInteger("27742317777372353535851937790883648493"));
        private static final BigInteger D = BigInteger.valueOf(-121665).multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P);
        private static final BigInteger D2 = D.shiftLeft(1).mod(P);
        /** The curve's base point and the two fixed points, as they're written on the wire. */
        private static final BigInteger[] BASE = decode(hex("5866666666666666666666666666666666666666666666666666666666666666")),
                M = decode(hex("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e")),
                N = decode(hex("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778"));
        private static final byte[] CLIENT = ascii("adb pair client\0"), SERVER = ascii("adb pair server\0");

        final byte[] message;
        private final boolean client;
        private final BigInteger secret, scalar;
        private final byte[] hash;

        Spake2(boolean client, byte[] password) throws Exception { this(client, password, random64()); }

        private static byte[] random64() {
            byte[] r = new byte[64];
            new SecureRandom().nextBytes(r);
            return r;
        }

        /** {@code random}: 64 random bytes (the checks give fixed ones). */
        Spake2(boolean client, byte[] password, byte[] random) throws Exception {
            this.client = client;
            secret = little(random).mod(ORDER).shiftLeft(3); // times 8: what the other end sends can't hide in a small corner of the curve
            hash = MessageDigest.getInstance("SHA-512").digest(password);
            BigInteger s = little(hash).mod(ORDER);
            for (int bit = 0; bit < 3; bit++) if (s.testBit(bit)) s = s.add(ORDER.shiftLeft(bit)); // BoringSSL clears the lowest three bits so
            scalar = s;
            message = encode(add(times(BASE, secret), times(client ? M : N, scalar)));
        }

        byte[] finish(byte[] theirs) throws Exception {
            if (theirs.length != 32) throw new java.io.IOException("unexpected message");
            BigInteger[] mask = times(client ? N : M, scalar);
            BigInteger[] shared = times(add(decode(theirs), negate(mask)), secret);
            MessageDigest sha = MessageDigest.getInstance("SHA-512");
            for (byte[] part : new byte[][] {CLIENT, SERVER, client ? message : theirs, client ? theirs : message, encode(shared), hash}) {
                sha.update(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(part.length).array());
                sha.update(part);
            }
            return sha.digest();
        }

        // Points as X, Y, Z, T (extended coordinates)

        private static BigInteger[] add(BigInteger[] p, BigInteger[] q) {
            BigInteger a = p[1].subtract(p[0]).multiply(q[1].subtract(q[0])).mod(P), b = p[1].add(p[0]).multiply(q[1].add(q[0])).mod(P);
            BigInteger c = p[3].multiply(D2).mod(P).multiply(q[3]).mod(P), d = p[2].shiftLeft(1).multiply(q[2]).mod(P);
            BigInteger e = b.subtract(a), f = d.subtract(c), g = d.add(c), h = b.add(a);
            return new BigInteger[] {e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P)};
        }

        private static BigInteger[] negate(BigInteger[] p) {
            return new BigInteger[] {P.subtract(p[0]), p[1], p[2], P.subtract(p[3])};
        }

        private static BigInteger[] times(BigInteger[] p, BigInteger k) {
            BigInteger[] r = {BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO};
            for (int i = k.bitLength() - 1; i >= 0; i--) {
                r = add(r, r);
                if (k.testBit(i)) r = add(r, p);
            }
            return r;
        }

        static byte[] encode(BigInteger[] p) {
            BigInteger z = p[2].modInverse(P), x = p[0].multiply(z).mod(P), y = p[1].multiply(z).mod(P);
            if (x.testBit(0)) y = y.setBit(255);
            byte[] out = new byte[32];
            for (int i = 0; i < 32; i++) out[i] = (byte) y.shiftRight(8 * i).intValue();
            return out;
        }

        static BigInteger[] decode(byte[] b) {
            BigInteger y = little(b);
            boolean odd = y.testBit(255);
            y = y.clearBit(255);
            BigInteger yy = y.multiply(y).mod(P);
            BigInteger xx = yy.subtract(BigInteger.ONE).multiply(D.multiply(yy).add(BigInteger.ONE).modInverse(P)).mod(P);
            BigInteger x = xx.modPow(P.add(BigInteger.valueOf(3)).shiftRight(3), P);
            if (!x.multiply(x).mod(P).equals(xx)) x = x.multiply(BigInteger.valueOf(2).modPow(P.shiftRight(2), P)).mod(P);
            if (!x.multiply(x).mod(P).equals(xx)) throw new IllegalArgumentException("not on the curve");
            if (x.testBit(0) != odd) x = P.subtract(x).mod(P);
            return new BigInteger[] {x, y, BigInteger.ONE, x.multiply(y).mod(P)};
        }

        private static BigInteger little(byte[] b) {
            byte[] r = new byte[b.length];
            for (int i = 0; i < b.length; i++) r[i] = b[b.length - 1 - i];
            return new BigInteger(1, r);
        }

        private static byte[] hex(String s) {
            byte[] b = new byte[s.length() / 2];
            for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
            return b;
        }
    }
}
