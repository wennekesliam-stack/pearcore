# PearCore 2.0.0 - PearSMP

An all-in-one, English-language, green themed Paper plugin inspired by classic DonutSMP economy categories. This is original implementation, **not DonutSMP code**.

## Commands

| Command | Effect |
|---|---|
| `/home` | Only the homes GUI; click TP, right-click rename, shift-left choose any item icon, shift-right delete |
| `/sethome <name>` | Set home; regular max 10, staff with `pearcore.staff` max 90 |
| `/renamehome <old> <new>` | Rename without coordinates showing in GUI |
| `/ah` | Only Auction House; click the green button to list a held item, type its total price in chat |
| `/orders` | Only **community buy orders**; create via green GUI button from held item; quantity and price buttons, payments escrowed |
| `/sell` | Sell container; deposit items, click emerald block; unknown items returned |
| `/shop` | Classic End, Nether, Gear, Food and Shard categories |
| `/shard shop` | Spawners for shards; `/shard` alone also opens it |
| `/rtp` | Instant safe teleport; no warmup |
| `/rtpq` | Queued RTP; cancel with `/rtpcancel`, `/rtpq cancel` or `/rtp cancel` |
| `/tpa <player>` | Teleport request |
| `/tpahere <player>` | Request player come to you |
| `/tpaccept`, `/tpdeny`, `/tpcancel` | Teleport request controls |
| `/tphere <player>` | Staff only |
| `/pearguide` | Open English help book; new players receive the book |
| `/pearadmin givenshards <player> <amount>` | OP/staff shard administration |

## Requirements

- Paper 1.21.4 compatible or other compatible Minecraft 1.21.x version, Java 21
- Vault and **an economy provider** such as EssentialsX with Vault registered
- No overlapping AH, homes, shop, orders or RTP commands. If another plugin owns a short command, check `/pearcore:ah` and remove/confine conflicting commands before testing again.

## IMPORTANT before upgrading from PearCore 1.4

This is a **new implementation** and its storage is `homes-v2.yml`, `market-v2.yml`, `shards-v2.yml`. It does **not automatically convert** old 1.4 home, auction, shard or order data. Make a complete backup of `plugins/PearCore/` and the server first. Test in a separate server copy before replacing old JARs. Do not delete existing data. Keep **only one PearCore JAR** in `plugins` on a server.

### GitHub build

1. In your existing GitHub repo `wennekesliam-stack/pearcore`, make a backup branch first.
2. Replace project sources with this ZIP's **unpacked contents** (`pom.xml`, `src`, `.github`, `README.md`, etc.). Remove stale old Java sources if irrelevant.
3. Open `Actions > Build PearCore > Run workflow` (also runs after push).
4. If green, open the run, under **Artifacts** download `PearCore-2.0.0-JAR`. Unzip it to obtain `PearCore-2.0.0.jar`.
5. Back up the server and test the JAR on a **separate server copy** before moving to your live FalixNodes server.

## Economics and limitations

- `/sell` uses the **25th percentile of active AH listing asking prices** times `sell.auction-share` (default 65%) for items with a configured fallback. It caps that value at 4x fallback to prevent obvious fake expensive listings. If there are no active AH listings, it uses fallback. Prices are asking prices, *not confirmed sales*.
- The sell system pays **only materials listed in `sell.fallback`**, and never claims a reliable price for rare custom items. Adjust the material list and values in `config.yml`.
- `/orders` uses community BUY requests, with Vault money reserved when created; right-click your own request to cancel and refund. Fulfilling deposits requested materials to buyer's persistent inbox; players can claim any remainder with `/orders`. Custom NBT is not a matching criterion for orders, only vanilla material & quantity.
- The Shard Shop has its **own saved shard balance**, with 1 shard per 10 minutes online and `/pearadmin givenshards`. It **does not sync with CurrencyX** or the existing scoreboard. A separate integration would be required.
- Shard Shop spawners use Bukkit BlockStateMeta to store spawned entity data. Test placement on your particular Paper server and any spawner plugins before selling to players.
- `/rtpq` queues **the individual player's RTP**, not a matchmaking queue linking players together. `/rtp` itself has no countdown. Safe spot searches are synchronous and may cause lag on large unloaded maps; production servers should use an async/location-pool RTP implementation.
- This source package hasn't been built or tested in a running Minecraft server. A successful GitHub build is necessary but **does not guarantee runtime correctness or transaction safety**. Test with a backup before public rollout.
