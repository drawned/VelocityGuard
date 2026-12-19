package me.drawn.velocityguard;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.slf4j.Logger;

public final class VelocityGuardCommand implements SimpleCommand {

  public static final String PERMISSION = "velocityguard.admin";

  private static final List<String> SUBCOMMANDS = List.of("ban", "unban", "list", "reload");
  private static final Component PREFIX = Component.text("[VelocityGuard] ", NamedTextColor.GOLD);

  private final ProxyServer server;
  private final ConfigStore configStore;
  private final Logger logger;

  public VelocityGuardCommand(ProxyServer server, ConfigStore configStore, Logger logger) {
    this.server = server;
    this.configStore = configStore;
    this.logger = logger;
  }

  @Override
  public boolean hasPermission(Invocation invocation) {
    return invocation.source().hasPermission(PERMISSION);
  }

  @Override
  public void execute(Invocation invocation) {
    CommandSource source = invocation.source();
    if (!source.hasPermission(PERMISSION)) {
      reply(source, NamedTextColor.RED, "You do not have permission to use this command.");
      return;
    }

    String[] args = invocation.arguments();
    if (args.length == 0 || args[0].isBlank()) {
      sendUsage(source);
      return;
    }

    switch (args[0].toLowerCase(Locale.ROOT)) {
      case "ban" -> handleBan(source, args);
      case "unban" -> handleUnban(source, args);
      case "list" -> handleList(source);
      case "reload" -> handleReload(source);
      default -> {
        reply(source, NamedTextColor.RED, "Unknown subcommand: " + args[0]);
        sendUsage(source);
      }
    }
  }

  @Override
  public List<String> suggest(Invocation invocation) {
    if (!invocation.source().hasPermission(PERMISSION)) {
      return List.of();
    }
    String[] args = invocation.arguments();
    if (args.length == 0 || (args.length == 1 && args[0].isEmpty())) {
      return SUBCOMMANDS;
    }
    if (args.length == 1) {
      String prefix = args[0].toLowerCase(Locale.ROOT);
      return SUBCOMMANDS.stream().filter(sub -> sub.startsWith(prefix)).toList();
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("unban")) {
      String prefix = args[1].toLowerCase(Locale.ROOT);
      return configStore.current().blockedIpStrings().stream()
          .filter(ip -> ip.toLowerCase(Locale.ROOT).startsWith(prefix))
          .toList();
    }
    return List.of();
  }

  private void handleBan(CommandSource source, String[] args) {
    if (args.length < 2) {
      reply(source, NamedTextColor.RED, "Usage: /vguard ban <ip>");
      return;
    }
    InetAddress address;
    try {
      address = IpUtil.parseLiteral(args[1]);
    } catch (IllegalArgumentException e) {
      reply(source, NamedTextColor.RED, "Invalid IP: " + args[1]);
      return;
    }

    boolean added;
    try {
      added = configStore.ban(address);
    } catch (IOException e) {
      logger.error("Failed to save config.yml", e);
      reply(source, NamedTextColor.RED, "Error saving config.yml. Check the console.");
      return;
    }

    GuardConfig config = configStore.current();
    String formatted = IpUtil.format(address);
    int kicked = config.kickOnlineOnBan() ? kickMatchingPlayers(config, address) : 0;
    String kickSuffix = kicked > 0
        ? " " + kicked + " player(s) disconnected."
        : "";

    if (added) {
      reply(source, NamedTextColor.GREEN, "IP " + formatted + " blocked." + kickSuffix);
    } else {
      reply(source, NamedTextColor.YELLOW,
          "IP " + formatted + " was already blocked." + kickSuffix);
    }
  }

  private void handleUnban(CommandSource source, String[] args) {
    if (args.length < 2) {
      reply(source, NamedTextColor.RED, "Usage: /vguard unban <ip>");
      return;
    }
    InetAddress address;
    try {
      address = IpUtil.parseLiteral(args[1]);
    } catch (IllegalArgumentException e) {
      reply(source, NamedTextColor.RED, "Invalid IP: " + args[1]);
      return;
    }

    boolean removed;
    try {
      removed = configStore.unban(address);
    } catch (IOException e) {
      logger.error("Failed to save config.yml", e);
      reply(source, NamedTextColor.RED, "Error saving config.yml. Check the console.");
      return;
    }

    String formatted = IpUtil.format(address);
    if (removed) {
      reply(source, NamedTextColor.GREEN, "IP " + formatted + " unblocked.");
    } else {
      reply(source, NamedTextColor.YELLOW, "IP " + formatted + " is not in the blocked list.");
    }
  }

  private void handleList(CommandSource source) {
    List<String> blocked = configStore.current().blockedIpStrings();
    if (blocked.isEmpty()) {
      reply(source, NamedTextColor.GRAY, "No IPs are blocked.");
      return;
    }
    reply(source, NamedTextColor.GOLD, "Blocked IPs (" + blocked.size() + "):");
    for (String ip : blocked) {
      source.sendMessage(Component.text(" - " + ip, NamedTextColor.WHITE));
    }
  }

  private void handleReload(CommandSource source) {
    try {
      configStore.reload();
      int count = configStore.current().blockedIpStrings().size();
      reply(source, NamedTextColor.GREEN,
          "Config reloaded. " + count + " blocked IP(s).");
    } catch (Exception e) {
      logger.error("Failed to reload config.yml", e);
      reply(source, NamedTextColor.RED,
          "Failed to reload config.yml: " + e.getMessage());
    }
  }

  private int kickMatchingPlayers(GuardConfig config, InetAddress target) {
    int kicked = 0;
    for (Player player : new ArrayList<>(server.getAllPlayers())) {
      InetSocketAddress remote = player.getRemoteAddress();
      if (remote != null && target.equals(IpUtil.normalize(remote.getAddress()))) {
        player.disconnect(config.kickMessage());
        kicked++;
      }
    }
    return kicked;
  }

  private void sendUsage(CommandSource source) {
    reply(source, NamedTextColor.GOLD, "Commands:");
    source.sendMessage(Component.text(" /vguard ban <ip>", NamedTextColor.WHITE));
    source.sendMessage(Component.text(" /vguard unban <ip>", NamedTextColor.WHITE));
    source.sendMessage(Component.text(" /vguard list", NamedTextColor.WHITE));
    source.sendMessage(Component.text(" /vguard reload", NamedTextColor.WHITE));
  }

  private static void reply(CommandSource source, NamedTextColor color, String message) {
    source.sendMessage(PREFIX.append(Component.text(message, color)));
  }
}
