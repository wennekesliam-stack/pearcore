# PearCore 1.4 | PearSMP English Menus Edition

**Separate direct menus**

- `/orders`: your own listings only. No Home/Auction House navigation.
- `/ah`: Auction House listings only.
- `/home` with no argument: the Homes inventory. `/home <name>`: teleport to a named home.
- `/homes` and `/phome`: Homes inventory. `/phome <name>`: teleport to that home.
- `/sell`: inventory-based quick sell.
- `/sellorder`: listing creation menu.
- `/pearsmp`: optional overall server hub, separate from all feature commands.
- `/rtpq`, `/rtpcancel`, `/tpa`, `/tpahere`, `/tpaccept`, `/tpdeny`, `/tpcancel`, `/tphere` (staff), `/shardshop`, `/pearguide` remain included.

GUI labels and user-facing prompts have been changed to English.

**Important:** If EssentialsX intercepts `/home`, use `/phome` or `/pearcore:home` to force PearCore's menu. If another plugin registers `/ah`, use `/pearcore:ah` when diagnosing which plugin handles the command.

The Shard Shop uses an **independent** balance in `plugins/PearCore/pear-extras.yml`; it is not synchronized with CurrencyX. You can issue `/pearshards give <online player> <amount>` if OP.

## Build the replacement JAR
1. Back up your server, especially all data in `plugins/PearCore/`.
2. Extract this ZIP, then upload the unpacked contents to your existing GitHub `pearcore` repository, replacing the existing files. Preserve full directory paths.
3. GitHub Actions > Build PearCore > Run workflow; after a SUCCESS, get the `PearCore-jar` artifact and extract `PearCore-1.4.0.jar`.
4. Stop your FalixNodes server. Remove the **old PearCore JAR only**, place the new JAR in `plugins/`, then restart.
5. Test `/orders`, `/ah`, `/home`, `/phome`, and `/sell` with a backup/test account before opening to players.

**The new 1.4 source has not been compiled or tested here**, because Maven is not installed in this environment. The GitHub Actions build must succeed first.
