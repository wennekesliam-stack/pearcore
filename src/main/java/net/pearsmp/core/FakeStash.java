package net.pearsmp.core;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import java.util.*;

final class FakeStash {
    private final PearCore core;
    private final YamlConfiguration data;
    FakeStash(PearCore c){core=c;data=c.load("fakestash-v1.yml");}
    void save(){core.save("fakestash-v1.yml",data);}
    void command(Player p,String command,String[] args){
        if(args.length==0){PearCore.msg(p,"Use /fakestash <set|remove|list>");return;}
        switch(args[0].toLowerCase(Locale.ROOT)){
          case "set" -> set(p);
          case "remove" -> remove(p);
          case "list" -> list(p);
          default -> PearCore.msg(p,"Use /fakestash <set|remove|list>");
        }
    }
    private void set(Player p){
        Block target=p.getTargetBlockExact(6);
        if(target==null){PearCore.msg(p,"Look at a block within 6 blocks.");return;}
        String id=UUID.randomUUID().toString(),path="stashes."+id;
        data.set(path+".world",target.getWorld().getName());
        data.set(path+".x",target.getX());data.set(path+".y",target.getY());data.set(path+".z",target.getZ());
        data.set(path+".original",target.getType().name());
        data.set(path+".owner",p.getUniqueId().toString());
        target.setType(Material.CHEST);
        BlockState state=target.getState();
        if(state instanceof Chest chest)chest.update();
        save();
        PearCore.msg(p,"&aFake stash placed. Any non-staff player who opens it will alert staff.");
    }
    private void remove(Player p){
        String match=null;
        for(String id:ids()){
            String path="stashes."+id;
            if(!p.getUniqueId().toString().equals(data.getString(path+".owner")))continue;
            Location loc=loc(path);
            if(loc!=null&&loc.getWorld().equals(p.getWorld())&&loc.distance(p.getLocation())<=10){match=id;break;}
        }
        if(match==null){PearCore.msg(p,"No nearby fake stash found. Stand close to it.");return;}
        restore(match);
        PearCore.msg(p,"&aFake stash removed.");
    }
    private void restore(String id){
        String path="stashes."+id;Location loc=loc(path);
        if(loc!=null){Material original=Material.matchMaterial(data.getString(path+".original","AIR"));loc.getBlock().setType(original==null?Material.AIR:original);}
        data.set(path,null);save();
    }
    private Location loc(String path){
        String world=data.getString(path+".world");
        if(world==null||Bukkit.getWorld(world)==null)return null;
        return new Location(Bukkit.getWorld(world),data.getInt(path+".x"),data.getInt(path+".y"),data.getInt(path+".z"));
    }
    private List<String> ids(){
        var sec=data.getConfigurationSection("stashes");
        return sec==null?new ArrayList<>():new ArrayList<>(sec.getKeys(false));
    }
    void list(Player p){
        List<String> ids=ids();
        if(ids.isEmpty()){PearCore.msg(p,"No active fake stashes.");return;}
        PearCore.msg(p,"&aActive fake stashes: &f"+ids.size());
        for(String id:ids){Location l=loc("stashes."+id);if(l!=null)PearCore.msg(p,"&7- &f"+l.getWorld().getName()+" "+l.getBlockX()+","+l.getBlockY()+","+l.getBlockZ());}
    }
    void alertIfTriggered(Player p,Block block){
        if(p.hasPermission("pearcore.staff"))return;
        String id=matchingId(block.getLocation());if(id==null)return;
        String msg=PearCore.colors("&c&lALERT &7"+p.getName()+" opened a fake stash at &f"+block.getX()+","+block.getY()+","+block.getZ()+" &7- possible X-ray/ESP!");
        for(Player staff:Bukkit.getOnlinePlayers())if(staff.hasPermission("pearcore.staff"))staff.sendMessage(msg);
    }
    private String matchingId(Location loc){
        for(String id:ids()){Location l=loc("stashes."+id);if(l!=null&&l.getWorld().equals(loc.getWorld())&&l.getBlockX()==loc.getBlockX()&&l.getBlockY()==loc.getBlockY()&&l.getBlockZ()==loc.getBlockZ())return id;}
        return null;
    }
}
