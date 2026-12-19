# NationalityFlags

A Paper plugin that geolocates each player's IP on join and exposes their country as a
flag/code, for Minecraft **26.3** (new Paper versioning — this is the same line that used
to be called 1.21.x; `26.3` is the current one as of December 2026).

## Important things to know before you build this

**I could not compile or test this jar.** This was written in a sandboxed environment
with no access to Maven Central or PaperMC's repository, and no JDK 25 installed (Paper
26.3's docs call for JDK 25+ to even compile against its API). So what you have here is
complete, carefully-written source — not a tested build. You'll need to build it yourself
(instructions below) and I'd treat the first run on a test server as a shakedown, not a
straight drop into production.

**Server OS doesn't matter, client OS doesn't matter.** This is a server-side plugin: it
runs as a `.jar` inside your Paper server process, wherever that's hosted (Linux, Windows,
macOS — doesn't matter). It has no idea what OS a connecting player's device is (Windows,
macOS, iOS, Android, console) and doesn't need to — all players see the same effect,
because the flag is server-side display data (tab list name / scoreboard team), not
anything running on the client.

**ViaVersion needs nothing special here.** ViaVersion translates network packets between
protocol versions so older/newer clients can join a server running a different core
version. This plugin only touches the normal Bukkit/Paper API (player join events, tab
list name, scoreboard teams) — it doesn't send any raw packets itself, so it behaves
identically regardless of which protocol version a given player connected with. No extra
code needed for ViaVersion compatibility.

**Real colored flag icons need a resource pack.** Vanilla Minecraft Java Edition's font
does not include colored flag glyphs. The screenshot you sent is almost certainly using a
server resource pack that maps flag Unicode codepoints (or the two-letter code) to custom
flag textures — common on servers running TAB with a "flags" add-on pack. This plugin
ships with:
- `display.mode: TEXT` (default) — shows e.g. `[ID]`, works everywhere, no resource pack needed.
- `display.mode: EMOJI` — emits the real Unicode regional-indicator flag sequence. Bedrock
  players (via Geyser) typically see an actual flag. Vanilla Java clients will usually see
  two boxes/placeholder glyphs *unless* your server also ships a resource pack with a
  custom font mapping those codepoints to flag textures — if you already have the pack
  that produced your screenshot, this mode is what feeds it the right character.

## Real flag icons: `display.mode: PACK` (new)

`NationalityFlagsPack.zip` is a small resource pack with 92 flag icons (all of Europe plus
the major countries elsewhere). Flags are drawn as simple 36x24 images, so complex ones
(coats of arms, Arabic script) are simplified.

1. Host the zip at a public URL and put it in `server.properties`:
   `resource-pack=<url>`, `resource-pack-sha1=<sha1 of the zip>`, `require-resource-pack=true`.
2. Set `display.mode: PACK` in `plugins/NationalityFlags/config.yml`, then `/nationalityflags reload`.
3. Use `%nationalityflag_flag%` in TAB as before. Countries the pack lacks fall back to the `[XX]` text tag.

The pack uses private-use characters U+E800 and up (one per country, alphabetical). The same
list lives in `FlagUtil.PACK_CODES`; if you add flags to the pack, keep both in sync.
`%nationalityflag_flagchar%` returns the raw character if you want to colour/format it yourself
(only `&f`/white shows the image untinted).

## How it decides a country

- On join, grabs the player's IP, skips it if it's a loopback/LAN address (configurable).
- Calls `ip-api.com`'s free JSON endpoint (no API key, no cost, capped ~45 req/min —
  there's a built-in limiter and a 14-day on-disk cache so a populated server doesn't
  blow through that).
- IP geolocation is approximate (ISP-level, not GPS-accurate) and trivially defeated by a
  VPN — treat it as a fun cosmetic, not a verified fact about anyone.

## Recommended setup: PlaceholderAPI (you're clearly already running a rank/tab plugin)

Given your screenshot shows a `「MEMBER」` prefix and a custom tab list (the "VOLTRAZ.XYZ"
branding), you almost certainly already have TAB, a LuckPerms-based format, or similar
managing nametags and the tab list. **Leave `standalone.enabled: false`** (the default)
and instead install PlaceholderAPI, then drop one of these into that other plugin's own
format string:

```
%nationalityflag_flag%      "[ID]" or the raw emoji, per display.mode
%nationalityflag_code%      "ID"
%nationalityflag_country%   "Indonesia"
%nationalityflag_emoji%     raw unicode flag sequence, regardless of display.mode
```

e.g. in TAB's `config.yml` tablist format: `「%luckperms_prefix%」 %player% %nationalityflag_flag%`

## Standalone mode (only if you have no other nametag/tab plugin)

Set `standalone.enabled: true` in `config.yml`. The plugin will then set the tab-list name
and/or a scoreboard-team prefix/suffix itself. **Don't combine this with TAB or another
plugin that also manages scoreboard teams or tab-list names** — only one plugin can own a
player's team membership at a time, and whichever applies last wins, so they'll conflict.

## Commands

- `/nationalityflags reload` — reload config.yml.
- `/nationalityflags lookup <player>` — show what was found for an online player.
- `/nationalityflags refresh <player>` — force a fresh lookup, bypassing the cache.
- `/nationalityflags set <player> <code>` — manually set a player's country (e.g. `set Steve ID`).
  Saved in `country-overrides.yml`, survives restarts, and always beats the IP lookup. Use this
  when geolocation is wrong (VPN, mobile carrier or ISP routing through another country).
- `/nationalityflags clear <player>` — remove the manual country and go back to the IP lookup.

Permission: `nationalityflags.admin` (defaults to `op`).

## Building it

You need **JDK 25** and **Gradle** (the project doesn't bundle a Gradle wrapper jar since
I had no internet access to fetch one — run `gradle wrapper` once if you'd rather use
`./gradlew` afterward).

```bash
cd nationality-plugin
gradle build
# jar lands at build/libs/NationalityFlags-1.0.0.jar
```

Drop the jar in your server's `plugins/` folder. (Optional) install PlaceholderAPI too.
Restart, then wire `%nationalityflag_flag%` into your tab/nametag plugin's format, or flip
on standalone mode if you don't have one.

## Project layout

```
nationality-plugin/
  build.gradle.kts
  settings.gradle.kts
  src/main/resources/plugin.yml
  src/main/resources/config.yml
  src/main/java/dev/flags/nationality/
    NationalityFlagsPlugin.java       - plugin entry point, wiring
    PlayerConnectionListener.java     - join/quit handling, lookup + standalone display
    GeoLookupService.java            - HTTP call to ip-api.com + rate limiting
    CountryCache.java                - in-memory + on-disk cache (country-cache.yml)
    CountryInfo.java                 - small result record
    FlagUtil.java                    - code -> emoji / formatted string helpers
    NationalityPlaceholderExpansion.java - %nationalityflag_*% placeholders
    commands/NationalityCommand.java - /nationalityflags admin command
```

## Privacy note

This resolves every joining player's approximate location from their IP and displays it to
everyone on the server. That's a real privacy consideration for your players, even though
it's only country-level. Worth mentioning it in your server rules, and maybe offering an
opt-out permission node if that matters to you (not built in here, but easy to add: check
a permission in `applyStandalone`/the placeholder and skip the tag if the player has it).
