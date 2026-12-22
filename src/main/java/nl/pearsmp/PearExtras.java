package nl.pearsmp;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import java.io.*;
import java.util.*;

/** PearCore 1.3: RTP, teleport requests, shard shop and starter guide. */
public final class PearExtras implements Listener, CommandExecutor {
  private final JavaPlugin plugin;
  private final File dataFile;
  private final YamlConfiguration data;
  private final Map<UUID,BukkitTask> rtpPending=new HashMap<>();
  private final Map<UUID,Long> rtpLast=new HashMap<>();
  private final Map<UUID,Request> requests=new HashMap<>();
  private final Map<UUID,Location> lastPos=new HashMap<>();
  private record Request(UUID from,UUID to,boolean here,long expires){}
  private static final Material[] SHOP_ICONS={Material.ZOMBIE_HEAD,Material.SKELETON_SKULL,Material.CREEPER_HEAD,Material.BLAZE_ROD,Material.IRON_BLOCK,Material.SPAWNER,Material.DIAMOND,Material.NETHERITE_INGOT};
  private static final String[] SHOP_NAMES={"ZOMBIE","SKELETON","CREEPER","BLAZE","IRON_GOLEM",null,null,null};
  private static final int[] SHOP_PRICES={200,250,400,600,1800,250,80,500};

  public PearExtras(JavaPlugin plugin){
    this.plugin=plugin;
    dataFile=new File(plugin.getDataFolder(),"pear-extras.yml");
    data=YamlConfiguration.loadConfiguration(dataFile);
  }
  public void enable(){
    for(String c:new String[]{"rtp","rtpq","rtpcancel","tpa","tpahere","tphere","tpaccept","tpdeny","tpcancel","pback","shardshop","pearshop","pearshards","pearguide"}){
      Objects.requireNonNull(plugin.getCommand(c),"Missing command "+c).setExecutor(this);
    }
    Bukkit.getPluginManager().registerEvents(this,plugin);
  }
  public void shutdown(){for(BukkitTask task:rtpPending.values())task.cancel();rtpPending.clear();save();}
  private void save(){try{data.save(dataFile);}catch(IOException e){plugin.getLogger().severe("PearExtras opslaan mislukt: "+e.getMessage());}}
  private void msg(Player p,String m){p.sendMessage(ChatColor.GREEN+"PearSMP "+ChatColor.DARK_GRAY+"> "+ChatColor.translateAlternateColorCodes('&',m));}
  private int shards(Player p){return data.getInt("shards."+p.getUniqueId(),0);}
  private void setShards(Player p,int value){data.set("shards."+p.getUniqueId(),Math.max(0,value));save();}
  private int price(int i){return Math.max(1,plugin.getConfig().getInt("shard-shop.prices."+i,SHOP_PRICES[i]));}

  @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] a){
    String cmd=command.getName().toLowerCase(Locale.ROOT);
    if(cmd.equals("pearshards")&&a.length==3&&a[0].equalsIgnoreCase("give")){
      if(!sender.hasPermission("pearsmp.admin")){sender.sendMessage("No permission.");return true;}
      Player target=Bukkit.getPlayerExact(a[1]);if(target==null){sender.sendMessage("Player must be online.");return true;}
      int amount;try{amount=Integer.parseInt(a[2]);}catch(NumberFormatException e){sender.sendMessage("Invalid amount.");return true;}
      if(amount<=0||amount>1000000||shards(target)>Integer.MAX_VALUE-amount){sender.sendMessage("Invalid amount.");return true;}
      setShards(target,shards(target)+amount);sender.sendMessage("+"+amount+" shards given to "+target.getName());return true;
    }
    if(!(sender instanceof Player p)){sender.sendMessage("Players only.");return true;}
    switch(cmd){
      case "rtp","rtpq" -> {if(a.length>0&&a[0].equalsIgnoreCase("cancel")){cancelRtp(p);break;}startRtp(p);}
      case "rtpcancel" -> cancelRtp(p);
      case "tpa","tpahere" -> request(p,a,cmd.equals("tpahere"));
      case "tphere" -> { // Forced teleport is staff-only; /tpahere is the player-consent form.
        if(!p.hasPermission("pearsmp.staff")){msg(p,"&cStaff only. Use /tpahere.");break;}
        Player target=a.length==0?null:Bukkit.getPlayerExact(a[0]);
        if(target==null||target.equals(p)){msg(p,"&cUse /tphere <speler>");break;}
        recordAndTeleport(target,p.getLocation());msg(p,"&a"+target.getName()+" teleported to you.");
      }
      case "tpaccept" -> respond(p,true);
      case "tpdeny" -> respond(p,false);
      case "tpcancel" -> {int removed=0;Iterator<Map.Entry<UUID,Request>> it=requests.entrySet().iterator();while(it.hasNext()){Map.Entry<UUID,Request> e=it.next();if(e.getValue().from().equals(p.getUniqueId())){it.remove();removed++;}}msg(p,removed>0?"&eTP requests cancelled.":"&7No active TP request.");}
      case "pback" -> {Location l=lastPos.get(p.getUniqueId());if(l==null){msg(p,"&cNo previous location saved.");break;}recordAndTeleport(p,l);}
      case "shardshop","pearshop" -> openShop(p);
      case "pearshards" -> msg(p,"&dYou have &f"+shards(p)+" &dPear Shards. &7Use /shardshop");
      case "pearguide" -> p.openBook(guide());
    }
    return true;
  }
  public void startRtp(Player p){
    if(rtpPending.containsKey(p.getUniqueId())){msg(p,"&eYou already have an RTP queued. /rtpcancel");return;}
    if(p.getWorld().getEnvironment()!=World.Environment.NORMAL){msg(p,"&cRTP is only available in the overworld.");return;}
    long now=System.currentTimeMillis(),cooldown=Math.max(0,plugin.getConfig().getInt("rtp.cooldown-seconds",60))*1000L;
    if(now-rtpLast.getOrDefault(p.getUniqueId(),0L)<cooldown){msg(p,"&cRTP cooldown is active.");return;}
    int seconds=Math.max(1,Math.min(30,plugin.getConfig().getInt("rtp.warmup-seconds",5)));
    Location start=p.getLocation().clone();
    msg(p,"&aRandom teleport in "+seconds+" seconds. &e/rtpcancel &7to cancel.");
    BukkitTask task=Bukkit.getScheduler().runTaskLater(plugin,()->{
      rtpPending.remove(p.getUniqueId());if(!p.isOnline())return;
      if(!p.getWorld().equals(start.getWorld())||p.getLocation().distanceSquared(start)>1){msg(p,"&cRTP cancelled because you moved.");return;}
      Location found=findSafe(p.getWorld());if(found==null){msg(p,"&cNo safe location found. Please try again.");return;}
      rtpLast.put(p.getUniqueId(),System.currentTimeMillis());recordAndTeleport(p,found);msg(p,"&aTeleported safely! &7/pback to go back.");
    },seconds*20L);
    rtpPending.put(p.getUniqueId(),task);
  }
  private void cancelRtp(Player p){BukkitTask task=rtpPending.remove(p.getUniqueId());if(task!=null){task.cancel();msg(p,"&eRTP cancelled.");}else msg(p,"&7No RTP pending.");}
  private Location findSafe(World w){
    int min=Math.max(32,plugin.getConfig().getInt("rtp.min-radius",350));
    int max=Math.max(min+1,Math.min(10000,plugin.getConfig().getInt("rtp.max-radius",2500)));
    Location center=w.getSpawnLocation();WorldBorder border=w.getWorldBorder();
    for(int attempt=0;attempt<12;attempt++){
      double theta=Math.random()*Math.PI*2;
      int dist=min+(int)(Math.random()*(max-min));
      int x=center.getBlockX()+(int)(Math.cos(theta)*dist),z=center.getBlockZ()+(int)(Math.sin(theta)*dist);
      // Keep RTP inside the world border and within safe open terrain.
      if(!border.isInside(new Location(w,x,Math.max(w.getMinHeight(),64),z)))continue;
      Block ground=w.getHighestBlockAt(x,z);Material type=ground.getType();
      if(!type.isSolid()||type==Material.CACTUS||type==Material.MAGMA_BLOCK||type==Material.CAMPFIRE||type==Material.SOUL_CAMPFIRE)continue;
      Location feet=ground.getLocation().add(.5,1,.5);
      if(feet.getBlockY()+2>=w.getMaxHeight())continue;
      if(!feet.getBlock().isPassable()||!feet.clone().add(0,1,0).getBlock().isPassable())continue;
      feet.setYaw(0);feet.setPitch(0);return feet;
    }
    return null;
  }
  private void recordAndTeleport(Player p,Location dest){lastPos.put(p.getUniqueId(),p.getLocation().clone());p.teleport(dest);}
  private void request(Player from,String[] args,boolean here){
    if(args.length==0){msg(from,"&cUse /"+(here?"tpahere":"tpa")+" <speler>");return;}
    Player to=Bukkit.getPlayerExact(args[0]);if(to==null||to.equals(from)){msg(from,"&cPlayer offline or invalid.");return;}
    if(from.getWorld()==null||to.getWorld()==null){msg(from,"&cWorld unavailable.");return;}
    long expires=System.currentTimeMillis()+60000L;
    requests.put(to.getUniqueId(),new Request(from.getUniqueId(),to.getUniqueId(),here,expires));
    msg(from,"&aRequest sent to "+to.getName()+" (60 sec).");
    msg(to,"&e"+from.getName()+(here?" requests you teleport to them.":" requests to teleport to you."));
    msg(to,"&a/tpaccept &7of &c/tpdeny");
  }
  private void respond(Player to,boolean accept){
    Request r=requests.remove(to.getUniqueId());
    if(r==null||r.expires()<System.currentTimeMillis()){msg(to,"&cNo active teleport request.");return;}
    Player from=Bukkit.getPlayer(r.from());if(from==null){msg(to,"&cRequest sender is offline.");return;}
    if(!accept){msg(to,"&eRequest denied.");msg(from,"&c"+to.getName()+" denied your TP request.");return;}
    if(r.here())recordAndTeleport(to,from.getLocation());else recordAndTeleport(from,to.getLocation());
    msg(to,"&aRequest accepted.");msg(from,"&aTeleport request accepted.");
  }
  private static final class ShopHolder implements InventoryHolder{Inventory inventory;public Inventory getInventory(){return inventory;}}
  public void openShop(Player p){
    ShopHolder holder=new ShopHolder();Inventory inv=Bukkit.createInventory(holder,27,ChatColor.DARK_GREEN+"PearSMP "+ChatColor.DARK_GRAY+"| "+ChatColor.LIGHT_PURPLE+"Shard Shop");holder.inventory=inv;
    for(int i=0;i<SHOP_ICONS.length;i++){
      ItemStack item=new ItemStack(SHOP_ICONS[i]);ItemMeta meta=item.getItemMeta();
      String label=i<5?SHOP_NAMES[i].replace('_',' ')+" SPAWNER":i==5?"SPAWNER (PIG)":i==6?"DIAMOND":"NETHERITE INGOT";
      meta.setDisplayName(ChatColor.GREEN+label);
      meta.setLore(Arrays.asList(ChatColor.LIGHT_PURPLE+"Price: "+price(i)+" shards",ChatColor.YELLOW+"Click to Buy"));
      item.setItemMeta(meta);inv.setItem(10+i,item);
    }
    ItemStack balance=new ItemStack(Material.AMETHYST_SHARD);ItemMeta m=balance.getItemMeta();
    m.setDisplayName(ChatColor.LIGHT_PURPLE+"Your Shards: "+shards(p));balance.setItemMeta(m);inv.setItem(22,balance);
    p.openInventory(inv);
  }
  @EventHandler public void clickShop(InventoryClickEvent event){
    if(!(event.getView().getTopInventory().getHolder() instanceof ShopHolder))return;
    event.setCancelled(true);
    if(!(event.getWhoClicked() instanceof Player p)||event.getClickedInventory()!=event.getView().getTopInventory())return;
    int idx=event.getRawSlot()-10;if(idx<0||idx>=SHOP_ICONS.length)return;
    if(shards(p)<price(idx)){msg(p,"&cNot enough Shards.");return;}
    ItemStack reward;
    if(idx<6){
      EntityType type=EntityType.valueOf(idx==5?"PIG":SHOP_NAMES[idx]);
      reward=new ItemStack(Material.SPAWNER);
      BlockStateMeta meta=(BlockStateMeta)reward.getItemMeta();
      CreatureSpawner block=(CreatureSpawner)meta.getBlockState();block.setSpawnedType(type);meta.setBlockState(block);
      meta.setDisplayName(ChatColor.GREEN+(idx==5?"PIG":SHOP_NAMES[idx])+" SPAWNER");reward.setItemMeta(meta);
    }else reward=new ItemStack(idx==6?Material.DIAMOND:Material.NETHERITE_INGOT);
    setShards(p,shards(p)-price(idx));
    Map<Integer,ItemStack> overflow=p.getInventory().addItem(reward);
    for(ItemStack left:overflow.values())p.getWorld().dropItemNaturally(p.getLocation(),left);
    msg(p,"&aPurchase successful! &7-"+price(idx)+" shards.");
    Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline()&&p.getOpenInventory().getTopInventory().getHolder() instanceof ShopHolder)openShop(p);});
  }
  @EventHandler public void dragShop(org.bukkit.event.inventory.InventoryDragEvent event){
    if(event.getView().getTopInventory().getHolder() instanceof ShopHolder)event.setCancelled(true);
  }
  public void openGuide(Player p){p.openBook(guide());}
  private ItemStack guide(){
    ItemStack item=new ItemStack(Material.WRITTEN_BOOK);BookMeta meta=(BookMeta)item.getItemMeta();
    meta.setAuthor("Pearfall");meta.setTitle("PearSMP Guide");
    meta.addPage("\u00a72\u00a7lPearSMP\n\n\u00a70Welcome to PearSMP!\n\u00a70Server: PearSMP\n\n\u00a70/pearsmp - Hoofdmenu\n\u00a70/pearguide - Lees de gids");
    meta.addPage("\u00a72\u00a7lHomes + RTP\n\n\u00a70/homes - Manage Homes\n\u00a70/sethome [naam]\n\u00a70Players 10 / staff 90\n\n\u00a70/rtpq - Safe RTP\n\u00a70/rtpcancel - Cancel\n\u00a70/pback - Back");
    meta.addPage("\u00a72\u00a7lTeleportation\n\n\u00a70/tpa speler\n\u00a70/tpahere speler\n\u00a70/tpaccept\n\u00a70/tpdeny\n\u00a70/tpcancel\n\n\u00a70/tphere is staff-only.");
    meta.addPage("\u00a72\u00a7lEconomy\n\n\u00a70/sell - Quick Sell\n\u00a70/ah - Auction House\n\u00a70/orders - Listings\n\u00a70/shardshop - Shard Shop\n\u00a70/pearshards - Balance\n\n\u00a70Shards are separate from money.");
    item.setItemMeta(meta);return item;
  }
  @EventHandler public void join(PlayerJoinEvent event){
    Player p=event.getPlayer();String key="guide."+p.getUniqueId();
    if(data.getBoolean(key,false))return;
    ItemStack book=guide();data.set(key,true);save();
    Bukkit.getScheduler().runTaskLater(plugin,()->{
      if(!p.isOnline())return;
      for(ItemStack leftover:p.getInventory().addItem(book).values())p.getWorld().dropItemNaturally(p.getLocation(),leftover);
      msg(p,"&aWelcome! You received the PearSMP guidebook. &7/pearguide to open the guide.");
    },40L);
  }
  @EventHandler public void quit(PlayerQuitEvent e){cancelRtpSilently(e.getPlayer());requests.remove(e.getPlayer().getUniqueId());}
  private void cancelRtpSilently(Player p){BukkitTask task=rtpPending.remove(p.getUniqueId());if(task!=null)task.cancel();}
}
