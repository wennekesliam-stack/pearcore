package nl.pearsmp;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import java.io.File;
import java.io.IOException;
import java.util.*;

public final class PearCore extends JavaPlugin implements Listener, CommandExecutor {
  private Economy eco;
  private PearExtras extras;
  private File homesFile, marketFile;
  private YamlConfiguration homes, market;
  private final Map<UUID, BukkitTask> pending = new HashMap<>();
  private final Map<UUID, Double> prices = new HashMap<>();
  private final Map<UUID,String> renaming = new java.util.concurrent.ConcurrentHashMap<>();
  private static final String PREFIX = ChatColor.GREEN+""+ChatColor.BOLD+"PearSMP "+ChatColor.DARK_GRAY+"» "+ChatColor.WHITE;

  @Override public void onEnable() {
    saveDefaultConfig();
    homesFile = new File(getDataFolder(), "homes.yml"); marketFile = new File(getDataFolder(), "market.yml");
    homes = YamlConfiguration.loadConfiguration(homesFile); market = YamlConfiguration.loadConfiguration(marketFile);
    if (market.getConfigurationSection("listings") == null) market.createSection("listings");
    if (homes.getConfigurationSection("players") == null) homes.createSection("players");
    RegisteredServiceProvider<Economy> p = getServer().getServicesManager().getRegistration(Economy.class);
    if(p != null) eco = p.getProvider();
    for(String cmd: new String[]{"sethome","home","delhome","homes","psethome","phome","pdelhome","phomes","sellorder","orders","ah","pearsmp","pmenu","sell","psell","renamehome","homeicon"}) Objects.requireNonNull(getCommand(cmd)).setExecutor(this);
    getServer().getPluginManager().registerEvents(this, this);
    extras=new PearExtras(this);extras.enable();
    getLogger().info("PearCore geladen. Vault economy: "+(eco==null?"niet gekoppeld":"OK"));
  }
  @Override public void onDisable() { if(extras!=null)extras.shutdown(); for(BukkitTask t:pending.values())t.cancel(); for(Player p:Bukkit.getOnlinePlayers()){if(p.getOpenInventory().getTopInventory().getHolder() instanceof SellHolder){returnSell(p,p.getOpenInventory().getTopInventory());p.closeInventory();}} save(homes,homesFile); save(market,marketFile); }
  private void save(YamlConfiguration cfg,File f) { try { cfg.save(f); } catch(IOException ex){getLogger().severe("Opslaan mislukt: "+f+" "+ex.getMessage());} }
  private void msg(Player p,String s){p.sendMessage(PREFIX+ChatColor.translateAlternateColorCodes('&',s));}
  private String hp(Player p){return "players."+p.getUniqueId();}
  private int limit(Player p){return getConfig().getInt("homes."+(p.hasPermission("pearsmp.staff")?"staff-limit":"normal-limit"),10);}
  private boolean validName(String n){return n.matches("[A-Za-z0-9_-]{1,"+Math.max(1,Math.min(32,getConfig().getInt("homes.max-name-length",20)))+"}");}
  private List<String> names(Player p){ConfigurationSection s=homes.getConfigurationSection(hp(p));return s==null?new ArrayList<>():new ArrayList<>(s.getKeys(false));}
  @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
    if(!(sender instanceof Player p)){sender.sendMessage("Players only.");return true;}
    if(!p.hasPermission("pearsmp.use")){msg(p,"&cNo permission.");return true;}
    String c=command.getName().toLowerCase(Locale.ROOT);
    switch(c){
      case "sethome", "psethome" -> {
        String name=args.length==0?"home":args[0].toLowerCase(Locale.ROOT);
        if(!validName(name)){msg(p,"&cUsage: letters, cijfers, _ of - (max 20).");return true;}
        String key=hp(p)+"."+name;
        if(!homes.contains(key) && names(p).size()>=limit(p)){msg(p,"&cMaximum "+limit(p)+" homes.");return true;}
        homes.set(key,p.getLocation());save(homes,homesFile);
        msg(p,"&aHome &f"+name+" &asaved! &7("+names(p).size()+"/"+limit(p)+")");
      }
      case "homes", "phomes" -> homeMenu(p,0);
      case "delhome", "pdelhome" -> {
        if(args.length==0){msg(p,"&cUsage: /delhome <naam>");return true;}
        String key=hp(p)+"."+args[0].toLowerCase(Locale.ROOT);
        if(!homes.contains(key)){msg(p,"&cHome not found.");return true;}
        homes.set(key,null);save(homes,homesFile);msg(p,"&aHome deleted.");
      }
      case "home", "phome" -> {
        if(args.length==0){homeMenu(p,0);return true;}
        String name=args.length==0?"home":args[0].toLowerCase(Locale.ROOT);
        Location dest=homes.getLocation(hp(p)+"."+name);
        if(dest==null||dest.getWorld()==null){msg(p,"&cHome not found or world unavailable.");return true;}
        BukkitTask old=pending.remove(p.getUniqueId());if(old!=null)old.cancel();
        int delay=Math.max(0,getConfig().getInt("homes.teleport-delay-seconds",3));
        Location start=p.getLocation();
        msg(p,"&aTeleport naar &f"+name+" &aover "+delay+"s. &7Niet bewegen!");
        BukkitTask task=Bukkit.getScheduler().runTaskLater(this,()->{
          pending.remove(p.getUniqueId());if(!p.isOnline())return;
          if(!p.getWorld().equals(start.getWorld())||p.getLocation().distanceSquared(start)>0.4){msg(p,"&cTeleport cancelled: you moved.");return;}
          if(!p.teleport(dest))msg(p,"&cTeleport mislukt.");else msg(p,"&aWelkom thuis!");
        },delay*20L);
        pending.put(p.getUniqueId(),task);
      }
      case "sellorder" -> {if(args.length==0) sellMenu(p); else sell(p,args);}
      case "orders" -> {if(args.length==0) ownMenu(p,0); else orders(p,args);}
      case "ah" -> browse(p,0);
      case "pearsmp", "pmenu" -> mainMenu(p);
      case "sell", "psell" -> sellInstantMenu(p);
      case "renamehome" -> renameCommand(p,args);
      case "homeicon" -> iconCommand(p,args);
    }
    return true;
  }
  private void sell(Player p,String[] args){
    if(eco==null){msg(p,"&cVeilinghuis vereist Vault + een economieplugin.");return;}
    if(args.length!=1){msg(p,"&cUsage: /sellorder <prijs>. Houd je item vast.");return;}
    double price;
    try{price=Double.parseDouble(args[0]);}catch(Exception e){msg(p,"&cOngeldige prijs.");return;}
    if(!Double.isFinite(price)||price<=0||price>getConfig().getDouble("market.max-price",1e12)||Math.round(price*100.0)/100.0!=price){msg(p,"&cVoer een geldige prijs in met maximaal 2 decimalen.");return;}
    ItemStack original=p.getInventory().getItemInMainHand();
    if(original.getType().isAir()){msg(p,"&cHoud eerst een item vast.");return;}
    long mine=listings().stream().filter(id->p.getUniqueId().toString().equals(market.getString("listings."+id+".seller"))).count();
    if(mine>=Math.max(1,getConfig().getInt("market.max-listings-per-player",12))){msg(p,"&cTe veel openstaande orders.");return;}
    ItemStack stack=original.clone();String id=UUID.randomUUID().toString();String k="listings."+id;
    market.set(k+".seller",p.getUniqueId().toString());market.set(k+".seller-name",p.getName());market.set(k+".price",price);market.set(k+".item",stack);market.set(k+".created",System.currentTimeMillis());
    try {market.save(marketFile);}catch(IOException e){market.set(k,null);msg(p,"&cOpslaan mislukt; item niet deleted.");return;}
    p.getInventory().setItemInMainHand(null);msg(p,"&aTe koop gezet voor &2$"+format(price)+"&a! &7/ah");
  }
  private String format(double d){return String.format(Locale.US,"%,.2f",d);}
  private List<String> listings(){ConfigurationSection s=market.getConfigurationSection("listings");return s==null?new ArrayList<>():new ArrayList<>(s.getKeys(false));}
  private void orders(Player p,String[] args){
    List<String> own=listings().stream().filter(id->p.getUniqueId().toString().equals(market.getString("listings."+id+".seller"))).toList();
    if(args.length==2&&args[0].equalsIgnoreCase("cancel")){
      int n;try{n=Integer.parseInt(args[1]);}catch(Exception e){n=-1;}
      if(n<1||n>own.size()){msg(p,"&cOngeldig nummer. /orders");return;}
      String id=own.get(n-1);ItemStack item=market.getItemStack("listings."+id+".item");
      // Delete and persist first, return original item only after successful save.
      String path="listings."+id;Object raw=market.get(path);market.set(path,null);
      try{market.save(marketFile);}catch(IOException e){market.set(path,raw);msg(p,"&cOpslaan mislukt.");return;}
      if(item!=null)give(p,item);msg(p,"&aOrder cancelled, item returned.");return;
    }
    if(own.isEmpty()){msg(p,"&7You have no orders. Usage: /sellorder <prijs>.");return;}
    msg(p,"&aYour Orders &7(/orders cancel <nummer>):");
    for(int i=0;i<own.size();i++){String k="listings."+own.get(i);ItemStack item=market.getItemStack(k+".item");msg(p,"&e"+(i+1)+". &f"+(item==null?"onbekend":item.getType().name())+" &7x"+(item==null?0:item.getAmount())+" &a$"+format(market.getDouble(k+".price")));}
  }
  private void give(Player p,ItemStack item){Map<Integer,ItemStack> rest=p.getInventory().addItem(item.clone());for(ItemStack r:rest.values())p.getWorld().dropItemNaturally(p.getLocation(),r);}
  private static final class MarketHolder implements InventoryHolder {
    private Inventory inv;final int page;final Map<Integer,String> ids=new HashMap<>();
    MarketHolder(int n){page=n;} public Inventory getInventory(){return inv;}
  }
  private void browse(Player p,int page){
    if(eco==null){msg(p,"&cVault economy provider is missing.");return;}
    List<String> all=listings();all.sort(Comparator.comparingLong(id->market.getLong("listings."+id+".created")));
    int max=Math.max(0,(all.size()-1)/45);page=Math.max(0,Math.min(page,max));
    MarketHolder h=new MarketHolder(page);
    Inventory inv=Bukkit.createInventory(h,54,ChatColor.DARK_GREEN+"PearSMP "+ChatColor.DARK_GRAY+"| Auction House"); h.inv=inv;
    int start=page*45;
    for(int i=start;i<Math.min(start+45,all.size());i++){
      String id=all.get(i), k="listings."+id;ItemStack saved=market.getItemStack(k+".item");if(saved==null||saved.getType().isAir())continue;
      ItemStack display=saved.clone();ItemMeta meta=display.getItemMeta();if(meta!=null){
        List<String> lore=meta.hasLore()?new ArrayList<>(meta.getLore()):new ArrayList<>();
        lore.add(ChatColor.GRAY+"Seller: "+market.getString(k+".seller-name","?") );
        lore.add(ChatColor.GREEN+"Price: $"+format(market.getDouble(k+".price")));
        lore.add(ChatColor.YELLOW+"Click to Buy");meta.setLore(lore);display.setItemMeta(meta);}
      int slot=i-start; inv.setItem(slot,display);h.ids.put(slot,id);
    }
    ItemStack back=new ItemStack(Material.ARROW),next=new ItemStack(Material.ARROW);
    ItemMeta bm=back.getItemMeta();bm.setDisplayName(ChatColor.GREEN+"Previous Page");back.setItemMeta(bm);
    ItemMeta nm=next.getItemMeta();nm.setDisplayName(ChatColor.GREEN+"Next Page");next.setItemMeta(nm);
    if(page>0)inv.setItem(45,back);if(page<max)inv.setItem(53,next);
    p.openInventory(inv);
  }
  @EventHandler public void click(InventoryClickEvent e){
    if(!(e.getView().getTopInventory().getHolder() instanceof MarketHolder h))return;
    e.setCancelled(true);
    if(!(e.getWhoClicked() instanceof Player p)||e.getClickedInventory()!=e.getView().getTopInventory())return;
    int slot=e.getRawSlot();if(slot==45){Bukkit.getScheduler().runTask(this,()->browse(p,h.page-1));return;}if(slot==53){Bukkit.getScheduler().runTask(this,()->browse(p,h.page+1));return;}
    String id=h.ids.get(slot);if(id==null)return;
    Bukkit.getScheduler().runTask(this,()->confirmation(p,"buyconfirm",id,h.page));
  }
  @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof MarketHolder)e.setCancelled(true);}
  private void buy(Player buyer,String id){
    String k="listings."+id;
    if(!market.contains(k)){msg(buyer,"&cOrder is al verkocht.");return;}
    UUID sellerId;try{sellerId=UUID.fromString(market.getString(k+".seller"));}catch(Exception ex){msg(buyer,"&cOngeldige order.");return;}
    if(sellerId.equals(buyer.getUniqueId())){msg(buyer,"&cEigen item? Usage: /orders cancel <nummer>.");return;}
    ItemStack item=market.getItemStack(k+".item");double price=market.getDouble(k+".price");
    if(item==null||!Double.isFinite(price)||price<=0){msg(buyer,"&cOngeldige order.");return;}
    if(eco==null||!eco.has(buyer,price)){msg(buyer,"&cNiet genoeg geld.");return;}
    EconomyResponse wd=eco.withdrawPlayer(buyer,price);
    if(!wd.transactionSuccess()){msg(buyer,"&cBetaling mislukt.");return;}
    OfflinePlayer seller=Bukkit.getOfflinePlayer(sellerId);
    EconomyResponse dep=eco.depositPlayer(seller,price);
    if(!dep.transactionSuccess()){
      EconomyResponse refund=eco.depositPlayer(buyer,price);
      if(!refund.transactionSuccess())getLogger().severe("BELANGRIJK: Refund mislukt voor "+buyer.getUniqueId()+" prijs="+price);
      msg(buyer,"&cPayment failed; purchase cancelled.");return;
    }
    // Economy mutation completed: deliver item, remove listing. Keep a durable sold marker if saving fails.
    market.set(k,null);
    try{market.save(marketFile);}catch(IOException ex){getLogger().severe("MARKET SAVE FAILED AFTER SALE: "+id+" seller="+sellerId+" buyer="+buyer.getUniqueId());getServer().getPluginManager().disablePlugin(this);}
    give(buyer,item);msg(buyer,"&aGekocht voor $"+format(price)+"!");
    Player online=Bukkit.getPlayer(sellerId);if(online!=null)msg(online,"&aYour order sold for $"+format(price)+"!");
  }

  private static final class PearHolder implements InventoryHolder {
    final String kind;final int page;Inventory inv;final Map<Integer,String> refs=new HashMap<>();
    PearHolder(String kind,int page){this.kind=kind;this.page=page;}
    @Override public Inventory getInventory(){return inv;}
  }
  private String color(String str){return ChatColor.translateAlternateColorCodes('&',str);}
  private ItemStack icon(Material type,String name,String... lore){
    ItemStack i=new ItemStack(type);ItemMeta m=i.getItemMeta();
    m.setDisplayName(color(name));
    if(lore.length>0){List<String> l=new ArrayList<>();for(String line:lore)l.add(color(line));m.setLore(l);}
    i.setItemMeta(m);return i;
  }
  private Inventory menu(PearHolder h,int size,String title){
    Inventory inv=Bukkit.createInventory(h,size,color(title));h.inv=inv;
    for(int i=0;i<size;i++)inv.setItem(i,icon(Material.GRAY_STAINED_GLASS_PANE," "));
    return inv;
  }
  private void mainMenu(Player p){
    PearHolder h=new PearHolder("main",0);Inventory inv=menu(h,45,"&2&lPearSMP &8| &aMain Menu");
    inv.setItem(10,icon(Material.LIME_BED,"&a&lHOMES","&7Manage your Homes","&f"+names(p).size()+"&7/&f"+limit(p)+" &7homes","&eClick to Open"));
    inv.setItem(12,icon(Material.EMERALD,"&a&lAUCTION HOUSE","&7Buy items from Players","&eClick to Open"));
    inv.setItem(14,icon(Material.CHEST,"&a&lMY ORDERS","&7Manage your Listings","&eClick to Open"));
    inv.setItem(16,icon(Material.GOLD_INGOT,"&a&lSELL ORDERS","&7List your Held Item","&eClick to Open"));
    inv.setItem(28,icon(Material.HOPPER,"&a&lQUICK SELL","&7Place Items in the Menu","&7Market-based Sell Prices","&eClick to Open"));
    inv.setItem(30,icon(Material.COMPASS,"&a&lRTPQ","&7Random Teleport with 5s Warmup","&e/rtpcancel to Cancel"));
    inv.setItem(32,icon(Material.AMETHYST_SHARD,"&d&lSHARD SHOP","&7Buy Spawners and Items with Shards","&eClick to Open"));
    inv.setItem(34,icon(Material.WRITTEN_BOOK,"&a&lPEARSMP GUIDE","&7Commands and Server Guide","&eClick to Read"));
    inv.setItem(31,icon(Material.PAPER,"&f&lPEARSMP","&7Gemaakt voor PearSMP","&apearsmp.falix.pro"));
    p.openInventory(inv);
  }
  private void homeMenu(Player p,int page){
    List<String> n=names(p);Collections.sort(n);int max=Math.max(0,(n.size()-1)/45);page=Math.max(0,Math.min(page,max));
    PearHolder h=new PearHolder("homes",page);Inventory inv=menu(h,54,"&2&lPearSMP &8| &aHomes");
    for(int pos=page*45;pos<Math.min(n.size(),page*45+45);pos++){
      String name=n.get(pos);Location loc=homes.getLocation(hp(p)+"."+name);
      if(loc==null)continue;
      int slot=pos-page*45;h.refs.put(slot,name);
      inv.setItem(slot,icon(homeMaterial(p,name),"&a&l"+name,"&7World: &f"+(loc.getWorld()==null?"?":loc.getWorld().getName()),"&7XYZ: &f"+loc.getBlockX()+", "+loc.getBlockY()+", "+loc.getBlockZ(),"&eClick: Manage or Teleport","&cShift + Right Click: Delete"));
    }
    if(page>0)inv.setItem(45,icon(Material.ARROW,"&aPrevious Page"));
    inv.setItem(49,icon(Material.GREEN_CONCRETE,"&a&lCREATE HOME","&7Save your current location","&7Auto name: home1, home2...","&eClick to Create","&f"+n.size()+"/&f"+limit(p)));

    if(page<max)inv.setItem(53,icon(Material.ARROW,"&aNext Page"));
    p.openInventory(inv);
  }
  private void ownMenu(Player p,int page){
    List<String> own=listings().stream().filter(id->p.getUniqueId().toString().equals(market.getString("listings."+id+".seller"))).sorted().toList();
    int max=Math.max(0,(own.size()-1)/45);page=Math.max(0,Math.min(page,max));
    PearHolder h=new PearHolder("orders",page);Inventory inv=menu(h,54,"&2&lPearSMP &8| &aMy Orders");
    for(int pos=page*45;pos<Math.min(own.size(),page*45+45);pos++){
      String id=own.get(pos), k="listings."+id;ItemStack it=market.getItemStack(k+".item");if(it==null)continue;
      ItemStack display=it.clone();ItemMeta m=display.getItemMeta();
      List<String> lore=m.hasLore()?new ArrayList<>(m.getLore()):new ArrayList<>();
      lore.add(color("&aPrice: $"+format(market.getDouble(k+".price"))));lore.add(color("&cClick to Confirm Cancellation"));m.setLore(lore);display.setItemMeta(m);
      int slot=pos-page*45;h.refs.put(slot,id);inv.setItem(slot,display);
    }


    if(page>0)inv.setItem(45,icon(Material.ARROW,"&aPrevious Page"));if(page<max)inv.setItem(53,icon(Material.ARROW,"&aNext Page"));
    p.openInventory(inv);
  }
  private void sellMenu(Player p){
    if(eco==null){msg(p,"&cVault / economie ontbreekt.");return;}
    ItemStack held=p.getInventory().getItemInMainHand();
    if(held.getType().isAir()){msg(p,"&cHold the item you want to sell first.");return;}
    double price=prices.getOrDefault(p.getUniqueId(),1000.0);
    PearHolder h=new PearHolder("sell",0);Inventory inv=menu(h,27,"&2&lPearSMP &8| &aVerkopen");
    inv.setItem(4,held.clone());
    inv.setItem(10,icon(Material.RED_CONCRETE,"&c- $100"));
    inv.setItem(11,icon(Material.REDSTONE,"&c- $1,000"));
    inv.setItem(12,icon(Material.REDSTONE_BLOCK,"&c- $10,000"));
    inv.setItem(13,icon(Material.EMERALD,"&a&lPRIJS: $"+format(price),"&7Per volledige itemstack"));
    inv.setItem(14,icon(Material.EMERALD_BLOCK,"&a+ $10,000"));
    inv.setItem(15,icon(Material.EMERALD,"&a+ $1,000"));
    inv.setItem(16,icon(Material.LIME_CONCRETE,"&a+ $100"));
    inv.setItem(20,icon(Material.OAK_DOOR,"&eBack"));
    inv.setItem(22,icon(Material.GREEN_CONCRETE,"&a&lVERKOOP BEVESTIGEN","&7Verkoopt gehele stack","&aPrice: $"+format(price)));
    p.openInventory(inv);
  }
  private void confirmation(Player p,String kind,String id,int returnPage){
    PearHolder h=new PearHolder(kind,returnPage);h.refs.put(13,id);
    Inventory inv=menu(h,27,"&2&lPearSMP &8| &eConfirm");
    if(kind.equals("buyconfirm")){
      inv.setItem(13,icon(Material.GOLD_INGOT,"&aKoop voor $"+format(market.getDouble("listings."+id+".price"))));
    }else{
      inv.setItem(13,icon(Material.CHEST,"&eDeze order annuleren?"));
    }
    inv.setItem(11,icon(Material.RED_CONCRETE,"&c&lNO","&7Back"));
    inv.setItem(15,icon(Material.GREEN_CONCRETE,"&a&lYES","&7Confirm Action"));
    p.openInventory(inv);
  }
  private void cancelOrder(Player p,String id){
    if(!p.getUniqueId().toString().equals(market.getString("listings."+id+".seller"))){msg(p,"&cNiet jouw order.");return;}
    String k="listings."+id;ItemStack item=market.getItemStack(k+".item");
    if(item==null){msg(p,"&cDit item bestaat niet meer.");return;}
    ConfigurationSection sec=market.getConfigurationSection(k);
    if(sec==null)return;
    Map<String,Object> backup=new LinkedHashMap<>(sec.getValues(false));
    market.set(k,null);
    try{market.save(marketFile);}catch(IOException e){market.createSection(k,backup);msg(p,"&cOpslaan mislukt.");return;}
    give(p,item);msg(p,"&aOrder cancelled. Item returned.");
  }
  @EventHandler public void pearClick(InventoryClickEvent event){
    if(!(event.getView().getTopInventory().getHolder() instanceof PearHolder h))return;
    event.setCancelled(true);
    if(!(event.getWhoClicked() instanceof Player p)||event.getClickedInventory()!=event.getView().getTopInventory())return;
    int slot=event.getRawSlot();String ref=h.refs.get(slot);boolean shiftRight=event.isShiftClick()&&event.isRightClick();
    // Schedule GUI switches after the inventory click; no re-entrant view mutations.
    Bukkit.getScheduler().runTask(this,()->{
      if(!p.isOnline())return;
      switch(h.kind){
        case "main" -> {switch(slot){case 10 -> homeMenu(p,0);case 12 -> browse(p,0);case 14 -> ownMenu(p,0);case 16 -> sellMenu(p);case 28 -> sellInstantMenu(p);case 30 -> extras.startRtp(p);case 32 -> extras.openShop(p);case 34 -> extras.openGuide(p);}} 
        case "homes" -> {
          if(slot==48){p.closeInventory();return;}
          if(slot==45){homeMenu(p,h.page-1);return;}if(slot==53){homeMenu(p,h.page+1);return;}
          if(slot==49){
            if(names(p).size()>=limit(p)){msg(p,"&cYou already have "+limit(p)+" homes.");return;}
            int n=1;while(homes.contains(hp(p)+".home"+n))n++;
            homes.set(hp(p)+".home"+n,p.getLocation());save(homes,homesFile);msg(p,"&aHome home"+n+" saved!");homeMenu(p,h.page);return;
          }
          if(ref!=null){
            if(shiftRight){homes.set(hp(p)+"."+ref,null);save(homes,homesFile);msg(p,"&aHome "+ref+" deleted.");homeMenu(p,h.page);}
            else homeDetail(p,ref,h.page);
          }
        }
        case "orders" -> {
          if(slot==48){p.closeInventory();return;}if(slot==49){return;}
          if(slot==45){ownMenu(p,h.page-1);return;}if(slot==53){ownMenu(p,h.page+1);return;}
          if(ref!=null)confirmation(p,"cancelconfirm",ref,h.page);
        }
        case "sell" -> {
          if(slot==20){p.closeInventory();return;}
          double price=prices.getOrDefault(p.getUniqueId(),1000.0);
          double change=switch(slot){case 10 -> -100.0;case 11 -> -1000.0;case 12 -> -10000.0;case 14 -> 10000.0;case 15 -> 1000.0;case 16 -> 100.0;default -> 0.0;};
          if(change!=0){prices.put(p.getUniqueId(),Math.max(1,Math.min(getConfig().getDouble("market.max-price",1e12),price+change)));sellMenu(p);return;}
          if(slot==22){p.closeInventory();sell(p,new String[]{String.format(Locale.US,"%.2f",price)});}
        }
        case "homeDetail" -> {
          String name=h.refs.get(13);if(name==null)return;
          if(slot==11){p.closeInventory();onCommand(p,Objects.requireNonNull(getCommand("home")),"home",new String[]{name});}
          if(slot==13){renaming.put(p.getUniqueId(),name);p.closeInventory();msg(p,"&aType the new home name in chat, or 'cancel'.");}
          if(slot==15)iconPicker(p,name,0);
          if(slot==22){homes.set(hp(p)+"."+name,null);homes.set(hp(p)+"_icons."+name,null);save(homes,homesFile);homeMenu(p,h.page);}
          if(slot==26)homeMenu(p,h.page);
        }
        case "iconPicker" -> {
          String name=h.refs.get(49);if(name==null)return;
          if(slot==48){homeDetail(p,name,0);return;}
          if(slot==45){iconPicker(p,name,h.page-1);return;}if(slot==53){iconPicker(p,name,h.page+1);return;}
          String mat=h.refs.get(slot);if(mat!=null){homes.set(hp(p)+"_icons."+name,mat);save(homes,homesFile);msg(p,"&aNew Icon: "+mat);homeDetail(p,name,0);}
        }
        case "buyconfirm" -> {if(slot==11){browse(p,h.page);return;}if(slot==15){String id=h.refs.get(13);if(id!=null)buy(p,id);browse(p,h.page);}}
        case "cancelconfirm" -> {if(slot==11){ownMenu(p,h.page);return;}if(slot==15){String id=h.refs.get(13);if(id!=null)cancelOrder(p,id);ownMenu(p,h.page);}}
      }
    });
  }
  @EventHandler public void pearDrag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof PearHolder)e.setCancelled(true);}


  private Material homeMaterial(Player p,String name){
    String iconName=homes.getString(hp(p)+"_icons."+name,"LIME_BED");
    Material mat=Material.matchMaterial(iconName);return mat!=null&&mat.isItem()?mat:Material.LIME_BED;
  }
  private void homeDetail(Player p,String name,int returnPage){
    if(!homes.contains(hp(p)+"."+name)){homeMenu(p,returnPage);return;}
    PearHolder h=new PearHolder("homeDetail",returnPage);h.refs.put(13,name);
    Inventory inv=menu(h,27,"&2&lPearSMP &8| &a"+name);
    inv.setItem(11,icon(Material.ENDER_PEARL,"&aTeleport","&eClick to Teleport Home"));
    inv.setItem(13,icon(Material.NAME_TAG,"&aRename","&7Rename in Chat","&eClick and Type New Name"));
    inv.setItem(15,icon(homeMaterial(p,name),"&aChoose Icon","&7Choose from All Minecraft Items","&eClick to Choose"));
    inv.setItem(22,icon(Material.BARRIER,"&cDelete Home","&cWarning: Permanent"));
    inv.setItem(26,icon(Material.OAK_DOOR,"&eBack"));
    p.openInventory(inv);
  }
  private List<Material> availableIcons(){
    List<Material> all=new ArrayList<>();for(Material m:Material.values())if(m.isItem()&&!m.isAir())all.add(m);
    all.sort(Comparator.comparing(Enum::name));return all;
  }
  private void iconPicker(Player p,String name,int page){
    if(!homes.contains(hp(p)+"."+name)){msg(p,"&cHome ontbreekt.");return;}
    List<Material> all=availableIcons();int max=(all.size()-1)/45;page=Math.max(0,Math.min(page,max));
    PearHolder h=new PearHolder("iconPicker",page);h.refs.put(49,name);
    Inventory inv=menu(h,54,"&2&lPearSMP &8| &aIconen " +(page+1));
    for(int i=page*45;i<Math.min(all.size(),(page+1)*45);i++){
      Material mat=all.get(i);int slot=i-page*45;h.refs.put(slot,mat.name());
      inv.setItem(slot,icon(mat,"&a"+mat.name().replace('_',' '),"&eClick to Set Home Icon"));
    }
    if(page>0)inv.setItem(45,icon(Material.ARROW,"&aPrevious Page"));
    inv.setItem(48,icon(Material.OAK_DOOR,"&eBack"));inv.setItem(49,icon(Material.NAME_TAG,"&fHome: "+name));
    if(page<max)inv.setItem(53,icon(Material.ARROW,"&aNext Page"));
    p.openInventory(inv);
  }
  private void renameCommand(Player p,String[] args){
    if(args.length!=2){msg(p,"&cUsage: /renamehome <oud> <nieuw>");return;}
    rename(p,args[0].toLowerCase(Locale.ROOT),args[1].toLowerCase(Locale.ROOT));
  }
  private void rename(Player p,String oldName,String newName){
    if(!validName(newName)){msg(p,"&cOngeldige naam. Usage: letters, cijfers, - of _.");return;}
    String from=hp(p)+"."+oldName,to=hp(p)+"."+newName;
    if(!homes.contains(from)){msg(p,"&cDe oorspronkelijke home bestaat niet.");return;}
    if(homes.contains(to)&&!oldName.equals(newName)){msg(p,"&cDeze naam bestaat al.");return;}
    Location loc=homes.getLocation(from);if(loc==null){msg(p,"&cHome is ongeldig.");return;}
    String ico=homes.getString(hp(p)+"_icons."+oldName);
    homes.set(to,loc);if(!from.equals(to))homes.set(from,null);
    homes.set(hp(p)+"_icons."+newName,ico);
    if(!oldName.equals(newName))homes.set(hp(p)+"_icons."+oldName,null);
    save(homes,homesFile);msg(p,"&aYour home is now called &f"+newName+"&a.");
  }
  private void iconCommand(Player p,String[] args){
    if(args.length!=2){msg(p,"&cUsage: /homeicon <home> <minecraft_item>");return;}
    String name=args[0].toLowerCase(Locale.ROOT);Material mat=Material.matchMaterial(args[1]);
    if(!homes.contains(hp(p)+"."+name)){msg(p,"&cHome not found.");return;}
    if(mat==null||!mat.isItem()||mat.isAir()){msg(p,"&cGeen geldig Minecraft-item.");return;}
    homes.set(hp(p)+"_icons."+name,mat.name());save(homes,homesFile);msg(p,"&aHome-icoon ingesteld op &f"+mat.name());
  }
  @EventHandler public void renameChat(AsyncPlayerChatEvent e){
    Player p=e.getPlayer();String oldName=renaming.remove(p.getUniqueId());
    if(oldName==null)return;
    e.setCancelled(true);
    String newName=e.getMessage().trim().toLowerCase(Locale.ROOT);
    Bukkit.getScheduler().runTask(this,()->{
      if(newName.equals("cancel")){msg(p,"&eRename cancelled.");return;}
      rename(p,oldName,newName);homeMenu(p,0);
    });
  }
  // Sell menu: slots 0-44 contain goods, and lower inventory remains the player's own.
  private static final class SellHolder implements InventoryHolder{
    Inventory inv;@Override public Inventory getInventory(){return inv;}
  }
  private double basePrice(Material m){
    double custom=getConfig().getDouble("instant-sell.prices."+m.name(),-1);
    if(custom>0&&Double.isFinite(custom))return custom;
    String n=m.name();
    if(n.contains("NETHERITE"))return 200;
    if(n.contains("DIAMOND"))return 80;
    if(n.contains("EMERALD"))return 45;
    if(n.contains("GOLD"))return 12;
    if(n.contains("IRON"))return 7;
    if(n.contains("COPPER"))return 3;
    if(n.contains("ANCIENT_DEBRIS"))return 250;
    if(n.contains("ELYTRA"))return 1000;
    if(n.contains("SHULKER_BOX"))return 100;
    if(n.contains("LOG")||n.contains("ORE")||n.contains("PLANKS"))return 2;
    return Math.max(0.01,getConfig().getDouble("instant-sell.default-unit-price",1));
  }
  private double marketUnit(Material m){
    double base=basePrice(m);List<Double> ah=new ArrayList<>();
    for(String id:listings()){
      String k="listings."+id;ItemStack stack=market.getItemStack(k+".item");
      if(stack==null||stack.getType()!=m||stack.getAmount()<1)continue;
      double unit=market.getDouble(k+".price")/stack.getAmount();
      if(Double.isFinite(unit)&&unit>0)ah.add(unit);
    }
    // Minimum 3 independent listings avoids large price swings from a single listing.
    // Clamp AH influence to control unlimited money injection from staged auctions.
    if(ah.size()<3)return base;
    Collections.sort(ah);double median=ah.get(ah.size()/2);
    double discounted=median*getConfig().getDouble("instant-sell.ah-payout-fraction",0.60);
    return Math.max(base*0.50,Math.min(base*1.25,discounted));
  }
  private double value(Inventory inv){
    double total=0;for(int i=0;i<45;i++){
      ItemStack item=inv.getItem(i);
      if(item!=null&&!item.getType().isAir())total+=Math.floor(marketUnit(item.getType())*item.getAmount()*100.0)/100.0;
    }
    return Math.floor(total*100.0)/100.0;
  }
  private void decorateSell(Inventory inv){
    double total=value(inv);
    for(int i=45;i<54;i++)inv.setItem(i,icon(Material.GRAY_STAINED_GLASS_PANE," "));
    inv.setItem(45,icon(Material.OAK_DOOR,"&eCancel / Return Items"));
    inv.setItem(49,icon(Material.EMERALD,"&a&lPAYOUT $"+format(total),"&7Prices for complete stacks","&7Based on AH market value"));
    inv.setItem(53,icon(Material.LIME_CONCRETE,"&a&lSELL EVERYTHING","&7Ontvang $"+format(total),"&eClick to Sell Everything"));
  }
  private void sellInstantMenu(Player p){
    if(eco==null){msg(p,"&cVault and Economy required for /sell.");return;}
    SellHolder h=new SellHolder();Inventory inv=Bukkit.createInventory(h,54,color("&2&lPearSMP &8| &aSell Items"));h.inv=inv;
    decorateSell(inv);p.openInventory(inv);
    msg(p,"&7Click an item in your inventory, then click an empty slot in the upper GUI.");
  }
  private void returnSell(Player p,Inventory inv){
    for(int i=0;i<45;i++){
      ItemStack it=inv.getItem(i);
      if(it!=null&&!it.getType().isAir()){inv.setItem(i,null);give(p,it);}
    }
  }
  @EventHandler public void sellClose(InventoryCloseEvent e){
    if(!(e.getInventory().getHolder() instanceof SellHolder))return;
    Player p=(Player)e.getPlayer();returnSell(p,e.getInventory());
  }
  @EventHandler public void sellClick(InventoryClickEvent e){
    if(!(e.getView().getTopInventory().getHolder() instanceof SellHolder))return;
    Player p=(Player)e.getWhoClicked();Inventory inv=e.getView().getTopInventory();
    if(e.getClickedInventory()==null){e.setCancelled(true);return;}
    // For safety prevent number-key swaps, shift transfer, double-click collect and offhand moves.
    if(e.isShiftClick()||e.getClick()==ClickType.NUMBER_KEY||e.getClick()==ClickType.SWAP_OFFHAND||e.getClick()==ClickType.DOUBLE_CLICK){e.setCancelled(true);return;}
    if(e.getClickedInventory()!=inv)return;
    e.setCancelled(true);int slot=e.getRawSlot();
    if(slot==45){Bukkit.getScheduler().runTask(this, (Runnable) p::closeInventory);return;}
    if(slot==53){
      double payout=value(inv);
      if(payout<=0){msg(p,"&cLeg eerst items in het menu.");return;}
      if(eco==null){msg(p,"&cEconomie is niet beschikbaar.");return;}
      EconomyResponse response=eco.depositPlayer(p,payout);
      if(!response.transactionSuccess()){msg(p,"&cUitbetaling mislukt. Items blijven van jou.");return;}
      for(int i=0;i<45;i++)inv.setItem(i,null);
      msg(p,"&aVerkocht! Ontvangen: &2$"+format(payout));
    Bukkit.getScheduler().runTask(this, (Runnable) p::closeInventory);return;
    }
    if(slot>=45)return;
    ItemStack current=inv.getItem(slot),cursor=p.getItemOnCursor();
    boolean emptyCurrent=current==null||current.getType().isAir();
    boolean emptyCursor=cursor==null||cursor.getType().isAir();
    if(emptyCurrent&&!emptyCursor){
      inv.setItem(slot,cursor.clone());p.setItemOnCursor(null);
    }else if(!emptyCurrent&&emptyCursor){
      p.setItemOnCursor(current.clone());inv.setItem(slot,null);
    }else if(!emptyCurrent&&!emptyCursor&&current.isSimilar(cursor)&&current.getAmount()<current.getMaxStackSize()){
      int moved=Math.min(cursor.getAmount(),current.getMaxStackSize()-current.getAmount());
      ItemStack a=current.clone();a.setAmount(a.getAmount()+moved);inv.setItem(slot,a);
      if(cursor.getAmount()==moved)p.setItemOnCursor(null);
      else{ItemStack b=cursor.clone();b.setAmount(b.getAmount()-moved);p.setItemOnCursor(b);}
    }
    decorateSell(inv);
  }
  @EventHandler public void sellDrag(InventoryDragEvent e){
    if(e.getView().getTopInventory().getHolder() instanceof SellHolder){
      // Existing cursor unaffected if drag is cancelled.
      for(int raw:e.getRawSlots())if(raw<e.getView().getTopInventory().getSize()){e.setCancelled(true);break;}
    }
  }
}
