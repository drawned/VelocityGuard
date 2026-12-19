package me.drawn.velocityguard;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.slf4j.Logger;

public record GuardConfig(
    Set<InetAddress> blockedIps,
    List<String> blockedIpStrings,
    Component kickMessage,
    String kickMessageRaw,
    boolean kickOnlineOnBan
) {

  public static final String DEFAULT_KICK_MESSAGE =
      "<red>You are blocked from this server.</red>";

  private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

  public GuardConfig {
    blockedIps = Set.copyOf(blockedIps);
    blockedIpStrings = List.copyOf(blockedIpStrings);
  }

  public boolean isBlocked(InetAddress address) {
    return IpUtil.isBlocked(blockedIps, address);
  }

  public static GuardConfig defaults() {
    return create(List.of(), DEFAULT_KICK_MESSAGE, true, null);
  }

  public static GuardConfig create(
      List<String> rawIps,
      String kickMessageRaw,
      boolean kickOnlineOnBan,
      Logger logger
  ) {
    Map<InetAddress, String> unique = new LinkedHashMap<>();
    for (String raw : rawIps) {
      if (raw == null || raw.isBlank()) {
        continue;
      }
      try {
        InetAddress address = IpUtil.parseLiteral(raw);
        unique.putIfAbsent(address, IpUtil.format(address));
      } catch (IllegalArgumentException e) {
        if (logger != null) {
          logger.warn("Invalid IP ignored in config.yml: '{}'", raw);
        }
      }
    }

    List<String> display = new ArrayList<>(unique.values());
    display.sort(String.CASE_INSENSITIVE_ORDER);

    String rawKick = kickMessageRaw == null || kickMessageRaw.isBlank()
        ? DEFAULT_KICK_MESSAGE
        : kickMessageRaw;
    Component kick;
    try {
      kick = MINI_MESSAGE.deserialize(rawKick);
    } catch (RuntimeException e) {
      kick = Component.text(rawKick);
    }

    return new GuardConfig(unique.keySet(), display, kick, rawKick, kickOnlineOnBan);
  }
}
