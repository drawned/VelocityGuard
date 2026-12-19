package me.drawn.velocityguard;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

public final class ConfigStore {

  public static final String CONFIG_FILE_NAME = "config.yml";

  private static final String HEADER = """
      # VelocityGuard - configuration
      # List of blocked IPs (exact IPv4 or IPv6 addresses) under blocked-ips.
      # Manual edits can be applied with /vguard reload.
      """;

  private final Path dataDirectory;
  private final Path configFile;
  private final Logger logger;
  private final Object lock = new Object();
  private volatile GuardConfig current;

  public ConfigStore(Path dataDirectory, Logger logger) {
    this.dataDirectory = dataDirectory;
    this.configFile = dataDirectory.resolve(CONFIG_FILE_NAME);
    this.logger = logger;
    try {
      Files.createDirectories(dataDirectory);
      if (Files.notExists(configFile)) {
        copyDefaultConfig();
      }
      this.current = readConfig();
    } catch (Exception e) {
      logger.error("Failed to load {}; using default configuration.", configFile, e);
      this.current = GuardConfig.defaults();
    }
  }

  public Path configFile() {
    return configFile;
  }

  public GuardConfig current() {
    return current;
  }

  public boolean ban(InetAddress address) throws IOException {
    synchronized (lock) {
      GuardConfig snapshot = current;
      InetAddress normalized = IpUtil.normalize(address);
      if (snapshot.blockedIps().contains(normalized)) {
        return false;
      }
      List<String> ips = new ArrayList<>(snapshot.blockedIpStrings());
      ips.add(IpUtil.format(normalized));
      GuardConfig updated = GuardConfig.create(
          ips, snapshot.kickMessageRaw(), snapshot.kickOnlineOnBan(), logger);
      writeConfig(updated);
      current = updated;
      return true;
    }
  }

  public boolean unban(InetAddress address) throws IOException {
    synchronized (lock) {
      GuardConfig snapshot = current;
      InetAddress normalized = IpUtil.normalize(address);
      if (!snapshot.blockedIps().contains(normalized)) {
        return false;
      }
      String formatted = IpUtil.format(normalized);
      List<String> ips = new ArrayList<>(snapshot.blockedIpStrings());
      ips.removeIf(ip -> ip.equalsIgnoreCase(formatted));
      GuardConfig updated = GuardConfig.create(
          ips, snapshot.kickMessageRaw(), snapshot.kickOnlineOnBan(), logger);
      writeConfig(updated);
      current = updated;
      return true;
    }
  }

  public void reload() throws IOException {
    synchronized (lock) {
      current = readConfig();
    }
  }

  private GuardConfig readConfig() throws IOException {
    LoaderOptions loaderOptions = new LoaderOptions();
    loaderOptions.setCodePointLimit(1_000_000);
    Yaml yaml = new Yaml(new SafeConstructor(loaderOptions));
    Object data;
    try (Reader reader = Files.newBufferedReader(configFile, StandardCharsets.UTF_8)) {
      data = yaml.load(reader);
    }
    if (!(data instanceof Map<?, ?> map)) {
      return GuardConfig.defaults();
    }

    List<String> rawIps = new ArrayList<>();
    Object rawBlocked = map.get("blocked-ips");
    if (rawBlocked instanceof Collection<?> collection) {
      for (Object value : collection) {
        if (value != null) {
          rawIps.add(value.toString());
        }
      }
    } else if (rawBlocked != null) {
      logger.warn("'blocked-ips' in {} must be a list; ignoring invalid value.",
          configFile.getFileName());
    }

    String kickRaw = map.get("kick-message") instanceof String s
        ? s
        : GuardConfig.DEFAULT_KICK_MESSAGE;
    boolean kickOnline = map.get("kick-online-on-ban") instanceof Boolean b ? b : true;
    return GuardConfig.create(rawIps, kickRaw, kickOnline, logger);
  }

  private void writeConfig(GuardConfig config) throws IOException {
    Map<String, Object> root = new LinkedHashMap<>();
    root.put("blocked-ips", config.blockedIpStrings());
    root.put("kick-message", config.kickMessageRaw());
    root.put("kick-online-on-ban", config.kickOnlineOnBan());

    DumperOptions options = new DumperOptions();
    options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
    options.setPrettyFlow(true);
    options.setIndent(2);
    options.setAllowUnicode(true);
    options.setSplitLines(false);
    options.setLineBreak(DumperOptions.LineBreak.UNIX);
    String body = new Yaml(options).dump(root);

    Files.createDirectories(dataDirectory);
    Path temp = configFile.resolveSibling(CONFIG_FILE_NAME + ".tmp");
    Files.writeString(temp, HEADER + body, StandardCharsets.UTF_8);
    try {
      Files.move(temp, configFile,
          StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (AtomicMoveNotSupportedException e) {
      Files.move(temp, configFile, StandardCopyOption.REPLACE_EXISTING);
    }
  }

  private void copyDefaultConfig() throws IOException {
    try (InputStream in = ConfigStore.class.getResourceAsStream("/" + CONFIG_FILE_NAME)) {
      if (in == null) {
        writeConfig(GuardConfig.defaults());
        return;
      }
      Files.copy(in, configFile, StandardCopyOption.REPLACE_EXISTING);
    }
  }
}
