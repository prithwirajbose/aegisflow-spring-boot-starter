package io.github.aegisflow.web;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Objects;

public final class CidrMatcher {
    private final byte[] network;
    private final int prefixBits;

    public CidrMatcher(String cidr) {
        Objects.requireNonNull(cidr, "cidr");
        String[] parts = cidr.split("/", -1);
        if (parts.length > 2 || parts[0].isBlank()) {
            throw new IllegalArgumentException("Invalid IP address or CIDR: " + cidr);
        }
        this.network = parseAddress(parts[0]);
        int maxBits = network.length * Byte.SIZE;
        try {
            this.prefixBits = parts.length == 1 ? maxBits : Integer.parseInt(parts[1]);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid CIDR prefix: " + cidr, ex);
        }
        if (prefixBits < 0 || prefixBits > maxBits) {
            throw new IllegalArgumentException("CIDR prefix is out of range: " + cidr);
        }
    }

    public boolean matches(String address) {
        byte[] candidate;
        try {
            candidate = parseAddress(address);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (candidate.length != network.length) {
            return false;
        }
        int fullBytes = prefixBits / Byte.SIZE;
        int remainingBits = prefixBits % Byte.SIZE;
        for (int i = 0; i < fullBytes; i++) {
            if (candidate[i] != network[i]) {
                return false;
            }
        }
        if (remainingBits == 0) {
            return true;
        }
        int mask = 0xff << (Byte.SIZE - remainingBits);
        return (candidate[fullBytes] & mask) == (network[fullBytes] & mask);
    }

    private static byte[] parseAddress(String address) {
        if (address == null || address.isBlank() || address.contains("%")) {
            throw new IllegalArgumentException("Invalid numeric IP address");
        }
        if (address.indexOf(':') < 0) {
            String[] octets = address.split("\\.", -1);
            if (octets.length != 4) {
                throw new IllegalArgumentException("Invalid IPv4 address");
            }
            byte[] result = new byte[4];
            for (int i = 0; i < octets.length; i++) {
                if (!octets[i].matches("[0-9]{1,3}")) {
                    throw new IllegalArgumentException("Invalid IPv4 address");
                }
                int value = Integer.parseInt(octets[i]);
                if (value > 255) {
                    throw new IllegalArgumentException("Invalid IPv4 address");
                }
                result[i] = (byte) value;
            }
            return result;
        }
        if (!address.matches("[0-9a-fA-F:]+")) {
            throw new IllegalArgumentException("Invalid IPv6 address");
        }
        try {
            byte[] result = InetAddress.getByName(address).getAddress();
            if (result.length != 16) {
                throw new IllegalArgumentException("Invalid IPv6 address");
            }
            return result;
        } catch (UnknownHostException ex) {
            throw new IllegalArgumentException("Invalid IPv6 address", ex);
        }
    }
}
