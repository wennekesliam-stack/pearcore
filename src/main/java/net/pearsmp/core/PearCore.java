package net.pearsmp.core;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.bukkit.block.TileState;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.SpawnerSpawnEvent;
public final class PearCore extends JavaPlugin implements Listener, CommandExecutor {
    Economy economy;
    Homes homes;
    Market market;
    Shops shops;
    Travel travel;
    NamespacedKey shardSpawnerKey;
    FakeStash fakestash;
    private final Map<UUID, Consumer<String>> chats = new ConcurrentHashMap<>();
    private final Map<UUID,Long> killCooldowns = new ConcurrentHashMap<>();
    public static final String P = ChatColor.GREEN + "[PearSMP] " + ChatColor.GRAY;

       @Override public void onEnable() {
        shardSpawnerKey = new NamespacedKey(this, "shard_spawner");
        saveDefaultConfig();
        getConfig().options().copyDefaults(true); saveConfig();
        if (getServer().getPluginManager().getPlugin("Vault") != null) {
            RegisteredServiceProvider<Economy> p = getServer().getServicesManager().getRegistration(Economy.class);
            if (p != null) economy = p.getProvider();
        }
        homes = new Homes(this); market = new Market(this); shops = new Shops(this); travel = new Travel(this); fakestash = new FakeStash(this);
        getServer().getScheduler().runTaskTimer(this, () -> shops.playtimeReward(), 6000L, 6000L);
        for (String cmd : getDescription().getCommands().keySet()) {
            PluginCommand c = getCommand(cmd); if (c != null) c.setExecutor(this);
        }
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("PearCore 2.0.0 enabled; economy: " + (economy != null));
    }
    @Override public void onDisable() { homes.save(); market.save(); shops.save(); }

    YamlConfiguration load(String name) {
        File f = new File(getDataFolder(), name);
        if (!f.exists()) try { getDataFolder().mkdirs(); if (!f.createNewFile()) getLogger().warning("Could not create " + name); } catch (IOException ex) { getLogger().severe(ex.toString()); }
        return YamlConfiguration.loadConfiguration(f);
    }
    void save(String name, YamlConfiguration yaml) {
        try { yaml.save(new File(getDataFolder(), name)); } catch (IOException ex) { getLogger().severe("Cannot save " + name + "! " + ex); }
    }
    boolean needsMoney(Player p) { if (economy != null) return false; msg(p,"Economy unavailable. Install Vault and an economy provider."); return true; }
    boolean withdraw(Player p, double cost) {
        return economy != null && Double.isFinite(cost) && cost > 0 && economy.has(p,cost) && economy.withdrawPlayer(p,cost).transactionSuccess();
    }
    void pay(UUID uuid, double value) {
        if (economy != null && value > 0 && Double.isFinite(value)) {
            OfflinePlayer player = Bukkit.getOfflinePlayer(uuid);
            if (!economy.depositPlayer(player,value).transactionSuccess()) getLogger().severe("Payment failed for "+uuid+" amount "+value);
        }
    }
    static void msg(Player p,String text) { p.sendMessage(P+ChatColor.translateAlternateColorCodes('&',text)); }
    static String colors(String text) { return ChatColor.translateAlternateColorCodes('&',text); }
    static String money(double n) { return "$" + String.format(Locale.US,"%,.2f",n); }
    static ItemStack icon(Material type,String title,String... lore) {
        ItemStack item = new ItemStack(type); ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(colors(title));
        if (lore.length>0) { List<String> lines = new ArrayList<>(); for (String line:lore) lines.add(colors(line)); meta.setLore(lines); }
        item.setItemMeta(meta); return item;
    }
    static final class Menu implements InventoryHolder {
        final String type; final String context; final int page; final Inventory inventory;
        final Map<Integer,String> actions = new HashMap<>();
        Menu(String type,String context,int page,int rows,String title) {
            this.type=type; this.context=context; this.page=page;
            this.inventory=Bukkit.createInventory(this,Math.max(9,Math.min(54,rows*9)),colors(title));
        }
        @Override public Inventory getInventory() { return inventory; }
        void button(int slot,ItemStack item,String action) { inventory.setItem(slot,item); actions.put(slot,action); }
        void frame() { for (int i=0;i<inventory.getSize();i++) if (inventory.getItem(i)==null) inventory.setItem(i,icon(Material.GRAY_STAINED_GLASS_PANE,"&8 ")); }
    }
    Menu menu(String type,int rows,String title) { return new Menu(type,"",0,rows,title); }
    void ask(Player p,String question,Consumer<String> callback) {
        chats.put(p.getUniqueId(),callback); p.closeInventory(); msg(p,question+" &7(Type &ccancel&7 to stop)");
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void chat(AsyncPlayerChatEvent e) {
        Consumer<String> c = chats.remove(e.getPlayer().getUniqueId());
        if (c==null) return;
        e.setCancelled(true);
        final String text=e.getMessage(); final Player p=e.getPlayer();
        Bukkit.getScheduler().runTask(this,()->{
            if (text.equalsIgnoreCase("cancel")) { msg(p,"Cancelled."); return; }
            try{ c.accept(text.trim()); }catch(Exception ex){ msg(p,"Could not process input."); getLogger().warning(ex.toString()); }
        });
    }
    @EventHandler public void click(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p) || !(event.getView().getTopInventory().getHolder() instanceof Menu m)) return;
        if (m.type.equals("sell")) {
            if (event.getClick()==ClickType.DOUBLE_CLICK || event.getAction()==InventoryAction.COLLECT_TO_CURSOR) {event.setCancelled(true);return;}
            if (event.getRawSlot() >= 0 && event.getRawSlot()<45) return; // Deposit area.
            if (event.getRawSlot()>=45 && event.getRawSlot()<54) {
                event.setCancelled(true); if (event.getRawSlot()==49) market.sellContents(p,m);
                else if(event.getRawSlot()==53) p.closeInventory();
            }
            if (event.getClick()==ClickType.DOUBLE_CLICK || event.getAction()==InventoryAction.COLLECT_TO_CURSOR) event.setCancelled(true);
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory()!=event.getView().getTopInventory()) return;
        String action=m.actions.get(event.getSlot()); if(action==null)return;
        if (m.type.startsWith("home")) homes.click(p,m,action,event.getClick());
        else if(m.type.startsWith("ah") || m.type.startsWith("orders")) market.click(p,m,action,event.getClick());
        else if(m.type.startsWith("shop")|| m.type.startsWith("shard")) shops.click(p,m,action,event.getClick());
        else if(m.type.equals("guide")) guide(p);
    }
    @EventHandler public void drag(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
        if (m.type.equals("sell")) { for (Integer i:e.getRawSlots()) if (i>=45 && i<54) {e.setCancelled(true);return;} }
        else e.setCancelled(true);
    }
    @EventHandler public void close(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu m) || !m.type.equals("sell")) return;
        Player p=(Player)e.getPlayer();
        for(int i=0;i<45;i++) {
            ItemStack st=e.getInventory().getItem(i); if(st==null||st.getType().isAir())continue;
            e.getInventory().setItem(i,null); give(p,st);
        }
    }
    static void give(Player p,ItemStack st) {
        for(ItemStack left:p.getInventory().addItem(st.clone()).values()) p.getWorld().dropItemNaturally(p.getLocation(),left);
    }
        @EventHandler public void reward(org.bukkit.event.entity.PlayerDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null) return;
        java.util.UUID victim = e.getEntity().getUniqueId();
        long now = System.currentTimeMillis();
        Long last = killCooldowns.get(victim);
        if (last != null && now - last < 300000) return;
        killCooldowns.put(victim, now);
        shops.addShards(killer, 10);
        PearCore.msg(killer, "&d+10 shards &7for the kill!");
    }
        @EventHandler public void placeShardSpawner(BlockPlaceEvent e) {
        ItemStack item = e.getItemInHand();
        if (item.getType() != Material.SPAWNER) return;
        ItemMeta im = item.getItemMeta();
        if (im == null || !im.getPersistentDataContainer().has(shardSpawnerKey, org.bukkit.persistence.PersistentDataType.BYTE)) return;
        if (!(e.getBlockPlaced().getState() instanceof TileState)) return;
        TileState state = (TileState) e.getBlockPlaced().getState();
        state.getPersistentDataContainer().set(shardSpawnerKey, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        state.update();
    }
    @EventHandler(ignoreCancelled = true) public void blockShardSpawnerMobs(SpawnerSpawnEvent e) {
        org.bukkit.block.CreatureSpawner spawner = e.getSpawner();
        if (spawner == null) return;
        if (spawner.getPersistentDataContainer().has(shardSpawnerKey, org.bukkit.persistence.PersistentDataType.BYTE)) {
            e.setCancelled(true);
        }
    }
    @EventHandler public void join(PlayerJoinEvent e) {
        Player p=e.getPlayer();
        if(!p.hasPlayedBefore() && getConfig().getBoolean("welcome-book",true)) give(p,book());
        market.deliver(p);
    }
    BookMeta bookMeta(ItemStack item) { return (BookMeta)item.getItemMeta(); }
    ItemStack book() {
        ItemStack item=new ItemStack(Material.WRITTEN_BOOK); BookMeta bm=bookMeta(item);
        bm.setTitle("PearSMP - Player Guide"); bm.setAuthor("PearSMP");
        bm.addPage("PearSMP | Welcome!\n\nGreen, clean survival.\n\n/home - your homes\n/sethome <name>\n/ah - Auction House\n/orders - buy requests\n/sell - sell to server");
        bm.addPage("Explore & Trade\n\n/shop - classic shop\n/shard shop - shard shop\n/rtp - instant travel\n/rtpq - RTP queue\n/rtpcancel - leave queue\n/tpa <player>\n/tpahere <player>\n/tpaccept /tpdeny");
        bm.addPage("Home Tips\n\nClick a home to TP.\nRight click to rename.\nShift-left click to choose an icon.\nShift-right click to delete.\n\n10 homes normally; 90 for staff.");
        bm.addPage("Markets\n\n/ahsell <price> lists your held item.\n/orders: create a buy request with an item in your hand.\n/sell: deposit and sell. Rates react to AH asking prices.");
        item.setItemMeta(bm); return item;
    }
    void guide(Player p) { p.closeInventory(); p.openBook(book()); }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if (!(sender instanceof Player p)) {sender.sendMessage("This is a player command.");return true;}
        String cmd=command.getName().toLowerCase(Locale.ROOT);
        switch(cmd) {
          case "home", "sethome", "delhome", "renamehome", "homeicon" -> homes.command(p,cmd,args);
          case "orders", "ah", "ahsell", "ahcancel", "sell" -> market.command(p,cmd,args);
          case "shop", "shard" -> shops.command(p,cmd,args);
          case "rtp", "rtpq", "rtpcancel", "tpa", "tpahere", "tpaccept", "tpdeny", "tpcancel", "tphere" -> travel.command(p,cmd,args);
          case "pearguide" -> guide(p);
          case "pearadmin" -> shops.admin(p,args);
          case "fakestash" -> fakestash.command(p,cmd,args);
          default -> msg(p,"Unknown command.");
        }
        return true;
    }
}
