package net.pearsmp.core;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;

final class Travel {
    private final PearCore core;
    private final Map<UUID,Long> last=new HashMap<>();
    private final Map<UUID,BukkitTask> queue=new HashMap<>();
    private record Request(UUID from,boolean here,long expires){}
    private final Map<UUID,Request> requests=new HashMap<>();
    private final Random random=new Random();
    Travel(PearCore c){core=c;}
    void command(Player p,String command,String[] args){
        switch(command){
          case "rtp" -> {if(args.length>0&&args[0].equalsIgnoreCase("cancel"))cancel(p);else rtp(p,false);}
          case "rtpq" -> {if(args.length>0&&(args[0].equalsIgnoreCase("cancel")||args[0].equalsIgnoreCase("leave")))cancel(p); else rtp(p,true);}
          case "rtpcancel" -> cancel(p);
          case "tpa","tpahere" -> {
              if(args.length==0){PearCore.msg(p,"Use &a/"+command+" <player>");return;}
              Player q=Bukkit.getPlayerExact(args[0]);
              if(q==null||q.equals(p)){PearCore.msg(p,"Player not found.");return;}
              Request r=new Request(p.getUniqueId(),command.equals("tpahere"),System.currentTimeMillis()+60000);
              requests.put(q.getUniqueId(),r);
              PearCore.msg(p,"&aRequest sent to "+q.getName());
              PearCore.msg(q,"&a"+p.getName()+" &7wants "+(r.here?"you to teleport to them":"to teleport to you")+".");
              PearCore.msg(q,"Type &a/tpaccept &7or &c/tpdeny");
          }
          case "tpaccept" -> {
              Request r=requests.remove(p.getUniqueId());
              if(r==null||r.expires<System.currentTimeMillis()){PearCore.msg(p,"No pending request.");return;}
              Player sender=Bukkit.getPlayer(r.from);
              if(sender==null){PearCore.msg(p,"Requesting player went offline.");return;}
              if(r.here){p.teleport(sender.getLocation());PearCore.msg(p,"&aTeleported to "+sender.getName());}
              else{sender.teleport(p.getLocation());PearCore.msg(sender,"&aTeleported to "+p.getName());}
          }
          case "tpdeny" -> {
              Request r=requests.remove(p.getUniqueId());if(r==null){PearCore.msg(p,"No pending request.");return;}
              Player origin=Bukkit.getPlayer(r.from);if(origin!=null)PearCore.msg(origin,"Teleport request denied.");PearCore.msg(p,"Request denied.");
          }
          case "tpcancel" -> {
              int n=0;for(UUID id:new ArrayList<>(requests.keySet())) {
                  if(requests.get(id).from.equals(p.getUniqueId())){requests.remove(id);n++;}
              }PearCore.msg(p,"Cancelled "+n+" request(s).");
          }
          case "tphere" -> {
              if(!p.hasPermission("pearcore.staff")){PearCore.msg(p,"Staff only.");return;}
              if(args.length==0){PearCore.msg(p,"Use &a/tphere <player>");return;}
              Player q=Bukkit.getPlayerExact(args[0]);if(q==null){PearCore.msg(p,"Player not online.");return;}
              q.teleport(p.getLocation());PearCore.msg(p,"&aTeleported "+q.getName()+" to you.");
          }
        }
    }
    private void cancel(Player p){
        BukkitTask j=queue.remove(p.getUniqueId());
        if(j==null){PearCore.msg(p,"No RTP queue active.");return;}
        j.cancel();PearCore.msg(p,"&aRTP queue cancelled.");
    }
    private void rtp(Player p,boolean queued){
        if(queue.containsKey(p.getUniqueId())){PearCore.msg(p,"Already queued. Use &a/rtpcancel &7to leave.");return;}
        long now=System.currentTimeMillis();int cooldown=Math.max(0,core.getConfig().getInt("rtp.cooldown-seconds",120));
        if(now-last.getOrDefault(p.getUniqueId(),0L)<cooldown*1000L){
            long sec=(cooldown*1000L-(now-last.getOrDefault(p.getUniqueId(),0L)))/1000;
            PearCore.msg(p,"RTP cooldown: &f"+sec+"s");return;
        }
        if(queued){
            int secs=Math.max(1,core.getConfig().getInt("rtp.queue-seconds",3));
            PearCore.msg(p,"&aJoined RTP queue. &7Use &c/rtpcancel &7to cancel.");
            BukkitTask task=Bukkit.getScheduler().runTaskLater(core,()->{
                if(queue.remove(p.getUniqueId())!=null && p.isOnline())teleport(p);
            },secs*20L);
            queue.put(p.getUniqueId(),task);
        } else teleport(p); // Direct /rtp is instant, no warm-up.
    }
    private void teleport(Player p){
        World w=p.getWorld(); if(w.getEnvironment()!=World.Environment.NORMAL){
            World choice=Bukkit.getWorlds().stream().filter(x->x.getEnvironment()==World.Environment.NORMAL).findFirst().orElse(null);
            if(choice==null){PearCore.msg(p,"No overworld available.");return;}w=choice;
        }
        int min=Math.max(32,core.getConfig().getInt("rtp.minimum-distance",350));
        int max=Math.max(min+16,core.getConfig().getInt("rtp.maximum-distance",4500));
        Location center=w.getSpawnLocation(); int bx=center.getBlockX(),bz=center.getBlockZ();
        WorldBorder border=w.getWorldBorder();
        for(int i=0;i<Math.min(150,Math.max(5,core.getConfig().getInt("rtp.attempts",45)));i++){
            double angle=random.nextDouble()*Math.PI*2;
            double distance=min+random.nextDouble()*(max-min);
            int x=bx+(int)(Math.cos(angle)*distance),z=bz+(int)(Math.sin(angle)*distance);
            if(Math.abs(x-border.getCenter().getX())>border.getSize()/2-8 || Math.abs(z-border.getCenter().getZ())>border.getSize()/2-8)continue;
            Block floor=w.getHighestBlockAt(x,z,HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if(floor.getY()<=w.getMinHeight()+2 || floor.getY()>=w.getMaxHeight()-3)continue;
            Material mat=floor.getType();
            if(!mat.isSolid() || Tag.LEAVES.isTagged(mat) || mat==Material.MAGMA_BLOCK||mat==Material.CACTUS||mat==Material.POWDER_SNOW)continue;
            Location dst=floor.getLocation().add(0.5,1,0.5);
            if(!dst.getBlock().isPassable()||!dst.clone().add(0,1,0).getBlock().isPassable())continue;
            if(p.teleport(dst)){
                last.put(p.getUniqueId(),System.currentTimeMillis());
                PearCore.msg(p,"&aRandomly teleported! &7Welcome to the wilderness.");return;
            }
        }
        PearCore.msg(p,"No safe RTP spot found. Try again.");
    }
}
