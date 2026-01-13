package com.distributedapp.services;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import com.google.gson.Gson;

public class EncryptionService {
    private final Gson gson;
    private KeyPair rsaKeyPair;
    private SecretKey aesKey;
    
    public EncryptionService() throws NoSuchAlgorithmException {
        this.gson = new Gson();
    }
    
    // Server-side: Generate RSA key pair
    public void generateRSAKeyPair() throws NoSuchAlgorithmException {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        this.rsaKeyPair = keyGen.generateKeyPair();
    }
    
    // Server-side: Get public key to send to client
    public byte[] getPublicKey() {
        if (rsaKeyPair == null) {
            throw new IllegalStateException("RSA key pair not generated");
        }
        return rsaKeyPair.getPublic().getEncoded();
    }
    
    // Server-side: Decrypt AES key received from client
    public void setEncryptedAESKey(byte[] encryptedAesKey) throws Exception {
        if (rsaKeyPair == null) {
            throw new IllegalStateException("RSA key pair not generated");
        }
        
        Cipher rsaCipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        rsaCipher.init(Cipher.DECRYPT_MODE, rsaKeyPair.getPrivate());
        byte[] aesKeyBytes = rsaCipher.doFinal(encryptedAesKey);
        this.aesKey = new SecretKeySpec(aesKeyBytes, "AES");
    }
    
    // Client-side: Generate AES key and encrypt it with server's public key
    public byte[] generateAndEncryptAESKey(byte[] serverPublicKeyBytes) throws Exception {
        // Generate AES key
        KeyGenerator aesKeyGen = KeyGenerator.getInstance("AES");
        aesKeyGen.init(256);
        this.aesKey = aesKeyGen.generateKey();
        
        // Reconstruct server's public key
        X509EncodedKeySpec keySpec = new X509EncodedKeySpec(serverPublicKeyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        PublicKey serverPublicKey = keyFactory.generatePublic(keySpec);
        
        // Encrypt AES key with server's public key
        Cipher rsaCipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        rsaCipher.init(Cipher.ENCRYPT_MODE, serverPublicKey);
        return rsaCipher.doFinal(aesKey.getEncoded());
    }
    
    // Encrypt data with AES
    public String encryptData(Object data) {
        if (aesKey == null) {
            throw new IllegalStateException("AES key not set. Perform key exchange first.");
        }
        
        try {
            // Serialize data to JSON
            String jsonData = gson.toJson(data);
            
            // Generate random IV
            byte[] iv = new byte[16];
            SecureRandom random = new SecureRandom();
            random.nextBytes(iv);
            IvParameterSpec ivSpec = new IvParameterSpec(iv);
            
            // Encrypt data with AES
            Cipher aesCipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            aesCipher.init(Cipher.ENCRYPT_MODE, aesKey, ivSpec);
            byte[] encryptedData = aesCipher.doFinal(jsonData.getBytes("UTF-8"));
            
            // Combine IV and encrypted data
            byte[] combined = new byte[iv.length + encryptedData.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encryptedData, 0, combined, iv.length, encryptedData.length);
            
            // Encode to Base64
            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new RuntimeException("Encryption failed: " + e.getMessage(), e);
        }
    }
    
    // Decrypt data with AES
    public <T> T decryptData(String encryptedMessage, Class<T> clazz) {
        if (aesKey == null) {
            throw new IllegalStateException("AES key not set. Perform key exchange first.");
        }
        
        try {
            // Decode from Base64
            byte[] combined = Base64.getDecoder().decode(encryptedMessage);
            
            // Extract IV and encrypted data
            byte[] iv = new byte[16];
            byte[] encryptedData = new byte[combined.length - 16];
            System.arraycopy(combined, 0, iv, 0, 16);
            System.arraycopy(combined, 16, encryptedData, 0, encryptedData.length);
            
            // Decrypt data with AES
            IvParameterSpec ivSpec = new IvParameterSpec(iv);
            Cipher aesCipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            aesCipher.init(Cipher.DECRYPT_MODE, aesKey, ivSpec);
            byte[] decryptedData = aesCipher.doFinal(encryptedData);
            
            // Deserialize JSON to object
            String jsonData = new String(decryptedData, "UTF-8");
            return gson.fromJson(jsonData, clazz);
        } catch (Exception e) {
            throw new RuntimeException("Decryption failed: " + e.getMessage(), e);
        }
    }
}
