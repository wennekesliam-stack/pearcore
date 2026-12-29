package net.pearsmp.core;

import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import java.util.*;

final class Homes {
    private final PearCore core;
    private final YamlConfiguration data;
    private final List<Material> icons=Arrays.stream(Material.values()).filter(Material::isItem).filter(m->m!=Material.AIR).toList();
    Homes(PearCore c){this.core=c;this.data=c.load("homes-v2.yml");}
    void save(){core.save("homes-v2.yml",data);}
    private String base(Player p){return "players."+p.getUniqueId()+".homes";}
    private String path(Player p,String name){return base(p)+"."+name.toLowerCase(Locale.ROOT);}
    private List<String> names(Player p){ ConfigurationSection s=data.getConfigurationSection(base(p)); return s==null?new ArrayList<>():new ArrayList<>(s.getKeys(false)); }
    private String nextName(Player p){int n=1;while(data.contains(path(p,"Home"+n)))n++;return "Home"+n;}
    private boolean valid(String v){return v.matches("[a-zA-Z0-9_-]{1,20}");}
    void command(Player p,String command,String[] args){
        String name=args.length>0?args[0]:"";
        switch(command){
        case "home" -> { if(args.length==0) menu(p,0); else tp(p,name); }
        case "sethome" -> { if(name.isEmpty()) core.ask(p,"&aName your new home:",v->create(p,v)); else create(p,name); }
        case "delhome" -> {if(name.isEmpty()){menu(p,0);return;} delete(p,name);}
        case "renamehome" -> {if(args.length<2){PearCore.msg(p,"Use &a/renamehome <old> <new>");return;} rename(p,args[0],args[1]);}
        case "homeicon" -> {if(name.isEmpty()){menu(p,0);return;} ItemStack hand=p.getInventory().getItemInMainHand();if(hand.getType().isAir()){PearCore.msg(p,"Hold the item icon you want.");return;} setIcon(p,name,hand.getType());}
        }
    }
    void create(Player p,String name){
        if(!valid(name)){PearCore.msg(p,"Names: 1-20 letters, numbers, _ or -.");return;}
        String key=path(p,name); boolean exists=data.contains(key);
        int limit=p.hasPermission("pearcore.staff")?core.getConfig().getInt("homes.staff-limit",90):core.getConfig().getInt("homes.normal-limit",10);
        if(!exists && names(p).size()>=limit){PearCore.msg(p,"Home limit reached (&a"+limit+"&7).");return;}
        if(!exists)data.set(key+".icon","LIME_BED");
        data.set(key+".name",name);
        data.set(key+".location",p.getLocation());save();
        PearCore.msg(p,"&aHome &f"+name+" &asaved!"); menu(p,0);
    }
    void delete(Player p,String name){String k=path(p,name);if(!data.contains(k)){PearCore.msg(p,"Home does not exist.");return;}
        data.set(k,null);save();PearCore.msg(p,"Home deleted: &f"+name);menu(p,0);
    }
    void rename(Player p,String from,String to){
        if(!valid(to)){PearCore.msg(p,"Invalid name (1-20 letters/numbers/-/_).");return;}
        String a=path(p,from),b=path(p,to);
        if(!data.contains(a)){PearCore.msg(p,"Home not found.");return;}
        if(!a.equals(b)&&data.contains(b)){PearCore.msg(p,"You already have a home with that name.");return;}
        Object loc=data.get(a+".location"),icon=data.get(a+".icon");
        data.set(b+".location",loc);data.set(b+".icon",icon);data.set(b+".name",to);
        if(!a.equals(b))data.set(a,null);
        save();PearCore.msg(p,"&aRenamed to &f"+to);menu(p,0);
    }
    void setIcon(Player p,String name,Material item){String k=path(p,name);
        if(!data.contains(k)){PearCore.msg(p,"Home not found.");return;}
        data.set(k+".icon",item.name());save();menu(p,0);
    }
    void tp(Player p,String name){Location loc=data.getLocation(path(p,name)+".location");
        if(loc==null||loc.getWorld()==null){PearCore.msg(p,"Home not found or world unavailable.");return;}
        int delay=Math.max(0,core.getConfig().getInt("homes.teleport-delay-seconds",0));
        if(delay==0){p.teleport(loc);PearCore.msg(p,"&aTeleported home!");}
        else{PearCore.msg(p,"Teleporting in "+delay+"s...");Bukkit.getScheduler().runTaskLater(core,()->{if(p.isOnline()){p.teleport(loc);PearCore.msg(p,"&aTeleported home!");}},20L*delay);}
    }
    void menu(Player p,int page){
        List<String> names=names(p);Collections.sort(names);
        int last=Math.max(0,(names.size()-1)/45);page=Math.min(Math.max(0,page),last);
        PearCore.Menu m=new PearCore.Menu("homes","",page,6,"&2&lPearSMP &8| &aHomes");
        int start=page*45;
        for(int i=start;i<Math.min(start+45,names.size());i++) {
            String key=names.get(i),path=path(p,key),nm=data.getString(path+".name",key);
            Material icon=Material.matchMaterial(data.getString(path+".icon","LIME_BED"));if(icon==null||!icon.isItem())icon=Material.LIME_BED;
            m.button(i-start,PearCore.icon(icon,"&a"+nm,"&7Left: teleport","&7Right: rename","&7Shift + Left: choose icon","&7Shift + Right: delete"),"home:"+key);
        }
        int max=p.hasPermission("pearcore.staff")?90:10;
        m.button(49,PearCore.icon(Material.LIME_DYE,"&a&lNew home","&7"+names.size()+" / "+max+" used","&7Click to choose a name"),"create");
        if(page>0)m.button(45,PearCore.icon(Material.ARROW,"&aPrevious"),"prev");
        if((page+1)*45<names.size())m.button(53,PearCore.icon(Material.ARROW,"&aNext"),"next");
        m.frame();p.openInventory(m.inventory);
    }
    void picker(Player p,String home,int page){
        int last=(icons.size()-1)/45;page=Math.max(0,Math.min(page,last));
        PearCore.Menu m=new PearCore.Menu("homeicons",home,page,6,"&2&lPearSMP &8| &aChoose Icon");
        for(int i=page*45;i<Math.min(icons.size(),(page+1)*45);i++) {
            Material mat=icons.get(i);
            m.button(i-page*45,PearCore.icon(mat,"&a"+mat.name().replace('_',' '),"&7Click to use"),"select:"+mat.name());
        }
        if(page>0)m.button(45,PearCore.icon(Material.ARROW,"&aPrevious"),"iconprev");
        m.button(49,PearCore.icon(Material.BARRIER,"&cBack to Homes"),"back");
        if(page<last)m.button(53,PearCore.icon(Material.ARROW,"&aNext"),"iconnext");
        m.frame();p.openInventory(m.inventory);
    }
    void click(Player p,PearCore.Menu m,String action,ClickType click){
        if(action.equals("create")){create(p,nextName(p));return;}
        if(action.equals("next")){menu(p,m.page+1);return;}
        if(action.equals("prev")){menu(p,m.page-1);return;}
        if(action.equals("iconnext")){picker(p,m.context,m.page+1);return;}
        if(action.equals("iconprev")){picker(p,m.context,m.page-1);return;}
        if(action.equals("back")){menu(p,0);return;}
        if(action.startsWith("select:")){Material mat=Material.matchMaterial(action.substring(7));if(mat!=null)setIcon(p,m.context,mat);return;}
        if(!action.startsWith("home:"))return;
        String name=action.substring(5);
        if(click==ClickType.SHIFT_RIGHT){delete(p,name);return;}
        if(click==ClickType.SHIFT_LEFT){picker(p,name,0);return;}
        if(click.isRightClick()){core.ask(p,"&aType the new name for &f"+name+"&a:",next->rename(p,name,next));return;}
        tp(p,name);
    }
}
