package net.pearsmp.core;

import org.bukkit.*;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import java.util.*;

final class Shops {
    private final PearCore core;
    private final YamlConfiguration data;
    Shops(PearCore c){core=c;data=c.load("shards-v2.yml");}
    void save(){core.save("shards-v2.yml",data);}
    void playtimeReward(){
        int reward=core.getConfig().getInt("shards-playtime-per-5m",2);
        if(reward<=0)return;
        for(Player p:Bukkit.getOnlinePlayers()){
            long next=(long)balance(p)+reward;
            data.set("balances."+p.getUniqueId(),Math.min(2000000000L,next));
            PearCore.msg(p,"&d+"+reward+" shards &7for 5 minutes of playtime!");
        }
        save();
    }
    int balance(Player p){return data.getInt("balances."+p.getUniqueId(),0);}
    void addShards(Player p,int amt){data.set("balances."+p.getUniqueId(),Math.min(2000000000L,balance(p)+amt));save();}
    void command(Player p,String command,String[] args){
        if(command.equals("shop")){main(p);return;}
        if(args.length>0 && args[0].equalsIgnoreCase("balance")){PearCore.msg(p,"Your shards: &d"+balance(p));return;}
        shardMenu(p,0);
    }
    void admin(Player p,String[] args){
        if(!p.hasPermission("pearcore.admin")){PearCore.msg(p,"No permission.");return;}
        if(args.length!=3||!args[0].equalsIgnoreCase("givenshards")){PearCore.msg(p,"Use /pearadmin givenshards <player> <amount>");return;}
        Player target=Bukkit.getPlayerExact(args[1]);if(target==null){PearCore.msg(p,"Player offline.");return;}
        try{int amt=Integer.parseInt(args[2]);if(amt<=0||amt>1000000)throw new NumberFormatException();
            data.set("balances."+target.getUniqueId(),balance(target)+amt);save();PearCore.msg(p,"&aAdded "+amt+" shards to "+target.getName());
        }catch(NumberFormatException ex){PearCore.msg(p,"Amount must be 1-1000000.");}
    }
    void main(Player p){
        PearCore.Menu m=core.menu("shopmain",3,"&2&lPearSMP &8| &aShop");
        m.button(10,PearCore.icon(Material.ENDER_CHEST,"&a&lEnd","&7Click to browse"),"cat:end");
        m.button(12,PearCore.icon(Material.NETHERRACK,"&a&lNether","&7Click to browse"),"cat:nether");
        m.button(14,PearCore.icon(Material.TOTEM_OF_UNDYING,"&a&lGear","&7Click to browse"),"cat:gear");
        m.button(16,PearCore.icon(Material.COOKED_BEEF,"&a&lFood","&7Click to browse"),"cat:food");
        m.button(22,PearCore.icon(Material.AMETHYST_SHARD,"&d&lShard Shop","&7Your shards: &d"+balance(p)),"shards");
        m.frame();p.openInventory(m.inventory);
    }
    void category(Player p,String cat,int page){
        ConfigurationSection cfg=core.getConfig().getConfigurationSection("shop."+cat);
        if(cfg==null){PearCore.msg(p,"Unknown category.");return;}
        List<String> keys=new ArrayList<>(cfg.getKeys(false));Collections.sort(keys);
        int last=Math.max(0,(keys.size()-1)/45);page=Math.min(Math.max(0,page),last);
        PearCore.Menu m=new PearCore.Menu("shopitems",cat,page,6,"&2&lPearSMP &8| &a"+cat.toUpperCase(Locale.ROOT));
        for(int i=page*45;i<Math.min(keys.size(),(page+1)*45);i++){
            String key=keys.get(i);Material mat=Material.matchMaterial(key);if(mat==null||!mat.isItem())continue;
            double price=Math.max(0.01,cfg.getDouble(key));
            m.button(i-page*45,PearCore.icon(mat,"&a"+key.replace('_',' '),"&7Buy 1: &a"+PearCore.money(price),"&7Left-click: 1","&7Right-click: 16"),"purchase:"+key);
        }
        m.button(49,PearCore.icon(Material.BARRIER,"&cBack"),"back");
        if(page>0)m.button(45,PearCore.icon(Material.ARROW,"&aPrevious"),"prev");
        if((page+1)*45<keys.size())m.button(53,PearCore.icon(Material.ARROW,"&aNext"),"next");
        m.frame();p.openInventory(m.inventory);
    }
    void shardMenu(Player p,int page){
        ConfigurationSection cfg=core.getConfig().getConfigurationSection("shard-shop");
        if(cfg==null)return;
        List<String> keys=new ArrayList<>(cfg.getKeys(false));Collections.sort(keys);
        int last=Math.max(0,(keys.size()-1)/45);page=Math.max(0,Math.min(page,last));
        PearCore.Menu m=new PearCore.Menu("sharditems","",page,6,"&2&lPearSMP &8| &dShard Shop");
        for(int i=page*45;i<Math.min(keys.size(),(page+1)*45);i++){
            String type=keys.get(i);int price=cfg.getInt(type);
            m.button(i-page*45,PearCore.icon(Material.SPAWNER,"&d"+type.replace('_',' ')+" Spawner","&7Cost: &d"+price+" shards","&7Click to buy a working spawner"),"spawner:"+type);
        }
        m.button(49,PearCore.icon(Material.AMETHYST_SHARD,"&d&lBalance: "+balance(p),"&7Back to /shop"),"back");
        if(page>0)m.button(45,PearCore.icon(Material.ARROW,"&aPrevious"),"shardprev");
        if((page+1)*45<keys.size())m.button(53,PearCore.icon(Material.ARROW,"&aNext"),"shardnext");
        m.frame();p.openInventory(m.inventory);
    }
    void click(Player p,PearCore.Menu m,String action,ClickType click){
        if(action.equals("back")){main(p);return;}
        if(action.equals("shards")){shardMenu(p,0);return;}
        if(action.equals("prev")){category(p,m.context,m.page-1);return;}
        if(action.equals("next")){category(p,m.context,m.page+1);return;}
        if(action.equals("shardprev")){shardMenu(p,m.page-1);return;}
        if(action.equals("shardnext")){shardMenu(p,m.page+1);return;}
        if(action.startsWith("cat:")){category(p,action.substring(4),0);return;}
        if(action.startsWith("purchase:")){
            if(core.needsMoney(p))return;
            Material mat=Material.matchMaterial(action.substring(9)); if(mat==null||!mat.isItem())return;
            int amount=click.isRightClick()?16:1;double cost=core.getConfig().getDouble("shop."+m.context+"."+mat.name(),-1)*amount;
            if(cost<=0||p.getInventory().firstEmpty()==-1){PearCore.msg(p,"No inventory space or invalid price.");return;}
            if(!core.withdraw(p,cost)){PearCore.msg(p,"Not enough money: &f"+PearCore.money(cost));return;}
            PearCore.give(p,new ItemStack(mat,amount));PearCore.msg(p,"&aBought "+amount+"x "+mat+" for "+PearCore.money(cost));
        }
        if(action.startsWith("spawner:")){
            String s=action.substring(8);EntityType type;
            try{type=EntityType.valueOf(s);}catch(Exception e){PearCore.msg(p,"This mob type is not supported.");return;}
            int cost=core.getConfig().getInt("shard-shop."+s,0);
            if(cost<=0||balance(p)<cost){PearCore.msg(p,"Not enough shards. Need &d"+cost);return;}
            if(p.getInventory().firstEmpty()==-1){PearCore.msg(p,"Make space first.");return;}
            ItemStack it=new ItemStack(Material.SPAWNER);
            try{
                BlockStateMeta meta=(BlockStateMeta)it.getItemMeta();CreatureSpawner state=(CreatureSpawner)meta.getBlockState();
                state.setSpawnedType(type);meta.setBlockState(state);meta.setDisplayName(PearCore.colors("&d"+s+" Spawner"));it.setItemMeta(meta);
            }catch(Exception ex){PearCore.msg(p,"Could not prepare spawner. No shards charged.");core.getLogger().warning(ex.toString());return;}
            data.set("balances."+p.getUniqueId(),balance(p)-cost);save();PearCore.give(p,it);
            PearCore.msg(p,"&aPurchased "+s+" spawner for &d"+cost+" shards");shardMenu(p,0);
        }
    }
}
