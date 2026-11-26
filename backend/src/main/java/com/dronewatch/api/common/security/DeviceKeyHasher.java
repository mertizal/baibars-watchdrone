package com.dronewatch.api.common.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Hashing shared by device provisioning and ingest authentication. */
public final class DeviceKeyHasher {
    private DeviceKeyHasher() { }

    public static String sha256Hex(String rawDeviceKey) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawDeviceKey.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
