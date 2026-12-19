package me.drawn.velocityguard;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.ResultedEvent;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyPingEvent;
import com.velocitypowered.api.event.query.ProxyQueryEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.InboundConnection;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.QueryResponse;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import org.slf4j.Logger;

@Plugin(
    id = "velocityguard",
    name = "VelocityGuard",
    version = "1.0.0",
    description = "Blocks malicious IPs from pinging, querying, or attempting to log in.",
    authors = {"drawn"}
)
public final class VelocityGuard {

  private static final QueryResponse EMPTY_QUERY = QueryResponse.builder()
      .hostname("")
      .gameVersion("")
      .map("")
      .currentPlayers(0)
      .maxPlayers(0)
      .proxyHost("0.0.0.0")
      .proxyPort(25565)
      .proxyVersion("")
      .build();

  private final ProxyServer server;
  private final Logger logger;
  private final ConfigStore configStore;

  @Inject
  public VelocityGuard(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
    this.server = server;
    this.logger = logger;
    this.configStore = new ConfigStore(dataDirectory, logger);
  }

  @Subscribe
  public void onProxyInitialize(ProxyInitializeEvent event) {
    CommandMeta meta = server.getCommandManager()
        .metaBuilder("velocityguard")
        .aliases("vguard")
        .plugin(this)
        .build();
    server.getCommandManager().register(
        meta, new VelocityGuardCommand(server, configStore, logger));
    logger.info("VelocityGuard enabled with {} blocked IP(s).",
        configStore.current().blockedIpStrings().size());
  }

  @Subscribe(priority = Short.MAX_VALUE, async = false)
  public void onProxyPing(ProxyPingEvent event) {
    if (isBlocked(event.getConnection())) {
      event.setResult(ResultedEvent.GenericResult.denied());
    }
  }

  @Subscribe(priority = Short.MAX_VALUE, async = false)
  public void onProxyQuery(ProxyQueryEvent event) {
    if (configStore.current().isBlocked(event.getQuerierAddress())) {
      event.setResponse(EMPTY_QUERY);
    }
  }

  @Subscribe(priority = Short.MAX_VALUE, async = false)
  public void onPreLogin(PreLoginEvent event) {
    if (isBlocked(event.getConnection())) {
      event.setResult(PreLoginEvent.PreLoginComponentResult.denied(
          configStore.current().kickMessage()));
    }
  }

  @Subscribe(priority = Short.MAX_VALUE, async = false)
  public void onLogin(LoginEvent event) {
    GuardConfig config = configStore.current();
    if (config.blockedIps().isEmpty()) {
      return;
    }
    InetSocketAddress remote = event.getPlayer().getRemoteAddress();
    if (remote != null && config.isBlocked(remote.getAddress())) {
      event.setResult(ResultedEvent.ComponentResult.denied(config.kickMessage()));
    }
  }

  private boolean isBlocked(InboundConnection connection) {
    GuardConfig config = configStore.current();
    if (config.blockedIps().isEmpty()) {
      return false;
    }
    InetSocketAddress remote = connection.getRemoteAddress();
    return remote != null && config.isBlocked(remote.getAddress());
  }
}
