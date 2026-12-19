package me.drawn.velocityguard;

import com.google.common.net.InetAddresses;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Set;

public final class IpUtil {

  private IpUtil() {
  }

  /**
   * Parses an IP literal (IPv4 or IPv6). Hostnames are rejected.
   */
  public static InetAddress parseLiteral(String input) {
    if (input == null) {
      throw new IllegalArgumentException("IP vazio");
    }
    String trimmed = input.trim();
    if (trimmed.isEmpty()) {
      throw new IllegalArgumentException("IP vazio");
    }
    return normalize(InetAddresses.forString(trimmed));
  }

  /**
   * Converts IPv4-mapped IPv6 addresses (::ffff:a.b.c.d) to IPv4 so lookups are consistent.
   */
  public static InetAddress normalize(InetAddress address) {
    if (address == null) {
      return null;
    }
    byte[] bytes = address.getAddress();
    if (bytes.length == 16 && isIpv4Mapped(bytes)) {
      return toIpv4(bytes);
    }
    return address;
  }

  public static boolean isBlocked(Set<InetAddress> blocked, InetAddress address) {
    if (blocked.isEmpty() || address == null) {
      return false;
    }
    if (blocked.contains(address)) {
      return true;
    }
    byte[] bytes = address.getAddress();
    if (bytes.length == 16 && isIpv4Mapped(bytes)) {
      return blocked.contains(toIpv4(bytes));
    }
    return false;
  }

  public static String format(InetAddress address) {
    return InetAddresses.toAddrString(normalize(address));
  }

  private static boolean isIpv4Mapped(byte[] bytes) {
    for (int i = 0; i < 10; i++) {
      if (bytes[i] != 0) {
        return false;
      }
    }
    return bytes[10] == (byte) 0xff && bytes[11] == (byte) 0xff;
  }

  private static InetAddress toIpv4(byte[] bytes) {
    byte[] ipv4 = {bytes[12], bytes[13], bytes[14], bytes[15]};
    try {
      return InetAddress.getByAddress(ipv4);
    } catch (UnknownHostException e) {
      throw new AssertionError(e);
    }
  }
}
