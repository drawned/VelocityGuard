# VelocityGuard

A **Velocity** proxy plugin that blocks malicious IPs before they can ping, query, or start a login on the server.

## How it works

IPs in the `blocked-ips` list are checked on Velocity's highest-priority events (`priority = Short.MAX_VALUE`, `async = false`):

- `ProxyPingEvent` — cancels the server list ping (including legacy ping) and closes the connection.
- `PreLoginEvent` / `LoginEvent` — denies the login before authentication.
- `ProxyQueryEvent` — replaces the GS4 response with an empty response (Velocity's API does not allow cancelling queries; to disable queries entirely, set `query.enabled = false` in `velocity.toml`).

## Installation

1. Build the jar with `./gradlew build` (or use `build/libs/VelocityGuard-1.0.0.jar`).
2. Place the jar in Velocity's `plugins/` directory.
3. Start the proxy. `plugins/velocityguard/config.yml` will be created.

## Configuration

```yaml
blocked-ips:
  - 203.0.113.10
  - 198.51.100.7
  - 2001:db8::1

kick-message: "<red>You are blocked from this server.</red>"
kick-online-on-ban: true
```

- `blocked-ips`: exact IPs (IPv4 or IPv6). IPv4-mapped IPv6 addresses (`::ffff:x.x.x.x`) are normalized automatically.
- `kick-message`: MiniMessage message sent to blocked players.
- `kick-online-on-ban`: if `true`, players already connected from that IP are disconnected when the IP is banned by command.

## Commands

Aliases: `/velocityguard` and `/vguard`  
Permission: `velocityguard.admin` (the console always has permission).

| Command | Description |
| --- | --- |
| `/vguard ban <ip>` | Blocks the IP, saves the config, and disconnects online players from that IP |
| `/vguard unban <ip>` | Removes the IP from the list and saves the config |
| `/vguard list` | Lists blocked IPs |
| `/vguard reload` | Reloads `config.yml` from disk |

## Build

Requires Java 25.

```bash
./gradlew build
```

The final jar is located at `build/libs/VelocityGuard-1.0.0.jar`.
