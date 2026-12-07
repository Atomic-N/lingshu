package com.lingshu.infrastructure.adapter;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** API Key 加解密：AES-256-GCM，密文形如 Base64(iv||ciphertext||tag)。 */
@Component
public class ApiKeyCipher {

    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SecretKeySpec key;

    public ApiKeyCipher(@Value("${lingshu.kek:}") String kek) {
        this.key = new SecretKeySpec(deriveKey(kek), "AES");
    }

    private byte[] deriveKey(String kek) {
        try {
            if (kek != null && !kek.isBlank()) {
                byte[] raw = Base64.getDecoder().decode(kek);
                if (raw.length == 32) {
                    return raw;
                }
            }
            // 开发态：无 KEK 时用固定种子派生 32 字节，仅本地使用
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest("lingshu-dev-kek".getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("KEK 解析失败", ex);
        }
    }

    public String encrypt(String plain) {
        if (plain == null || plain.isBlank()) {
            return "";
        }
        try {
            byte[] iv = new byte[IV_LEN];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (Exception ex) {
            throw new IllegalStateException("加密失败：" + ex.getMessage());
        }
    }

    /** 解不出来就返回 null（调用方据此走模拟模式）。 */
    public String decryptSafe(String cipherText) {
        if (cipherText == null || cipherText.isBlank() || "SIMULATED".equals(cipherText)) {
            return null;
        }
        try {
            byte[] all = Base64.getDecoder().decode(cipherText);
            byte[] iv = new byte[IV_LEN];
            System.arraycopy(all, 0, iv, 0, IV_LEN);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] plain = cipher.doFinal(all, IV_LEN, all.length - IV_LEN);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            return null;
        }
    }

    public String mask(String plain) {
        if (plain == null || plain.length() < 8) {
            return "sk-****";
        }
        return plain.substring(0, 3) + "****" + plain.substring(plain.length() - 4);
    }
}
