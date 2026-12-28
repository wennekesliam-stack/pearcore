package net.pearsmp.core;

import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import java.util.*;

final class Market {
    private final PearCore core;
    private final YamlConfiguration data;
    private final Map<UUID,Draft> drafts=new HashMap<>();
    private record Draft(Material mat,int quantity,double unit){}
    Market(PearCore c){core=c;data=c.load("market-v2.yml");}
    void save(){core.save("market-v2.yml",data);}
    private List<String> keys(String section){ConfigurationSection s=data.getConfigurationSection(section);return s==null?new ArrayList<>():new ArrayList<>(s.getKeys(false));}
    private String key(String tab,String id){return tab+"."+id;}
    private static double amount(String text){try {double x=Double.parseDouble(text);return Double.isFinite(x)&&x>=0.01&&x<=1_000_000_000?Math.round(x*100.0)/100.0:-1;}catch(Exception e){return -1;}}
    void command(Player p,String command,String[] args){
        switch(command){
          case "ah" -> ah(p,0);
          case "orders" -> orders(p,0);
          case "sell" -> sell(p);
          case "ahsell" -> {
              if(args.length==0){PearCore.msg(p,"Use &a/ahsell <price>&7, or create it in &a/ah");return;}
              list(p,amount(args[0]));
          }
          case "ahcancel" -> {
              if(args.length==0){PearCore.msg(p,"Right-click your own listing in &a/ah"); return;}
              cancelListing(p,args[0]);
          }
        }
    }
    void ah(Player p,int page){
        List<String> ids=keys("auctions");ids.sort(Comparator.reverseOrder());
        int last=Math.max(0,(ids.size()-1)/45);page=Math.max(0,Math.min(page,last));
        PearCore.Menu m=new PearCore.Menu("ah","",page,6,"&2&lPearSMP &8| &aAuction House");
        for(int i=page*45;i<Math.min(ids.size(),(page+1)*45);i++) {
            String id=ids.get(i),path=key("auctions",id);
            ItemStack it=data.getItemStack(path+".item");if(it==null)continue;
            double price=data.getDouble(path+".price");
            ItemStack display=it.clone();ItemMeta meta=display.getItemMeta();
            List<String> lore=new ArrayList<>(); lore.add(PearCore.colors("&7Price: &a"+PearCore.money(price)));
            lore.add(PearCore.colors("&7Seller: &f"+data.getString(path+".sellerName","Player")));
            lore.add(PearCore.colors("&7Click: buy / right-click own: cancel"));
            meta.setLore(lore);display.setItemMeta(meta);
            m.button(i-page*45,display,"buy:"+id);
        }
        m.button(49,PearCore.icon(Material.EMERALD,"&a&lCreate an Auction","&7Hold the item you want to list","&7Click, then type your price"),"ahcreate");
        if(page>0)m.button(45,PearCore.icon(Material.ARROW,"&aPrevious"),"ahprev");
        if((page+1)*45<ids.size())m.button(53,PearCore.icon(Material.ARROW,"&aNext"),"ahnext");
        m.frame();p.openInventory(m.inventory);
    }
    private void list(Player p,double price) {
        if(core.needsMoney(p))return;
        if(price<0){PearCore.msg(p,"Enter a price from $0.01 to $1B.");return;}
        ItemStack held=p.getInventory().getItemInMainHand();
        if(held.getType().isAir()){PearCore.msg(p,"Hold the item you want to list first.");return;}
        if(keys("auctions").size()>=10000){PearCore.msg(p,"Auction House is temporarily full.");return;}
        String id=UUID.randomUUID().toString(),path=key("auctions",id);
        ItemStack transfer=held.clone();p.getInventory().setItemInMainHand(null);
        data.set(path+".seller",p.getUniqueId().toString());data.set(path+".sellerName",p.getName());
        data.set(path+".price",price);data.set(path+".item",transfer);save();
        PearCore.msg(p,"&aListed &f"+transfer.getAmount()+"x "+transfer.getType().name()+" &afor "+PearCore.money(price)); ah(p,0);
    }
    private void cancelListing(Player p,String id){
        String path=key("auctions",id);if(!p.getUniqueId().toString().equals(data.getString(path+".seller"))){PearCore.msg(p,"This is not your listing.");return;}
        ItemStack st=data.getItemStack(path+".item");if(st==null)return;
        data.set(path,null);save();PearCore.give(p,st);PearCore.msg(p,"Listing cancelled.");ah(p,0);
    }
    private void buy(Player p,String id,ClickType click){
        String path=key("auctions",id);ItemStack it=data.getItemStack(path+".item");
        if(it==null){PearCore.msg(p,"Item no longer listed.");ah(p,0);return;}
        UUID seller=UUID.fromString(data.getString(path+".seller"));
        if(seller.equals(p.getUniqueId())){if(click.isRightClick())cancelListing(p,id);else PearCore.msg(p,"Right-click to remove your own listing.");return;}
        if(core.needsMoney(p))return;
        if(p.getInventory().firstEmpty()==-1){PearCore.msg(p,"Clear an inventory slot first.");return;}
        double price=data.getDouble(path+".price");if(!core.withdraw(p,price)){PearCore.msg(p,"Not enough money.");return;}
        data.set(path,null);save();core.pay(seller,price);PearCore.give(p,it);
        PearCore.msg(p,"&aPurchased for "+PearCore.money(price));ah(p,0);
    }
    void orders(Player p,int page){
        List<String> ids=keys("buyorders");ids.sort(Comparator.reverseOrder());
        int last=Math.max(0,(ids.size()-1)/45);page=Math.max(0,Math.min(page,last));
        PearCore.Menu m=new PearCore.Menu("orders","",page,6,"&2&lPearSMP &8| &aBuy Orders");
        for(int i=page*45;i<Math.min(ids.size(),(page+1)*45);i++){
            String id=ids.get(i),path=key("buyorders",id);
            Material mat=Material.matchMaterial(data.getString(path+".material","STONE"));if(mat==null)continue;
            int qty=data.getInt(path+".quantity",1);double total=data.getDouble(path+".total");
            m.button(i-page*45,PearCore.icon(mat,"&a"+mat.name().replace('_',' '),"&7Wanted: &f"+qty+" items","&7Buyer pays: &a"+PearCore.money(total),"&7Click: fulfill from inventory","&7Right-click own: cancel and refund"),"fulfill:"+id);
        }
        m.button(47,PearCore.icon(Material.CHEST,"&a&lClaim purchases","&7Collect items from filled orders"),"claim");
        m.button(49,PearCore.icon(Material.WRITABLE_BOOK,"&a&lCreate Buy Order","&7Click to choose an item","&7Then set quantity and price"),"ordercreate");
        if(page>0)m.button(45,PearCore.icon(Material.ARROW,"&aPrevious"),"ordersprev");
        if((page+1)*45<ids.size())m.button(53,PearCore.icon(Material.ARROW,"&aNext"),"ordersnext");
        m.frame();p.openInventory(m.inventory);
    }
        void catalog(Player p,int page){
        List<String> ids=new ArrayList<>();ConfigurationSection sec=core.getConfig().getConfigurationSection("sell.fallback");
        if(sec!=null)ids.addAll(sec.getKeys(false));Collections.sort(ids);
        int last=Math.max(0,(ids.size()-1)/45);page=Math.max(0,Math.min(page,last));
        PearCore.Menu m=new PearCore.Menu("ordercatalog","",page,6,"&2&lPearSMP &8| &aChoose Item");
        for(int i=page*45;i<Math.min(ids.size(),(page+1)*45);i++){
            Material mat=Material.matchMaterial(ids.get(i));if(mat==null)continue;
            m.button(i-page*45,PearCore.icon(mat,"&a"+mat.name().replace('_',' '),"&7Click to start an order"),"catalogpick:"+mat.name());
        }
        if(page>0)m.button(45,PearCore.icon(Material.ARROW,"&aPrevious"),"catalogprev");
        m.button(49,PearCore.icon(Material.BARRIER,"&cBack to Orders"),"catalogback");
        if(page<last)m.button(53,PearCore.icon(Material.ARROW,"&aNext"),"catalognext");
        m.frame();p.openInventory(m.inventory);
    }
    void draftFromCatalog(Player p,Material mat){
        double basis=core.getConfig().getDouble("sell.fallback."+mat.name(),10);
        drafts.put(p.getUniqueId(),new Draft(mat,1,Math.max(0.01,Math.round(basis*100.0)/100.0)));
        draftMenu(p);
    }
    void draft(Player p){
        ItemStack hand=p.getInventory().getItemInMainHand();
        if(hand.getType().isAir()||!hand.getType().isItem()){PearCore.msg(p,"Hold a sample of the item you want to order.");return;}
        double basis=core.getConfig().getDouble("sell.fallback."+hand.getType().name(),10);
        drafts.put(p.getUniqueId(),new Draft(hand.getType(),Math.max(1,hand.getAmount()),Math.max(0.01,Math.round(basis*100.0)/100.0)));
        draftMenu(p);
    }
    private void draftMenu(Player p){
        Draft d=drafts.get(p.getUniqueId());if(d==null)return;
        PearCore.Menu m=core.menu("ordersdraft",3,"&2&lPearSMP &8| &aCreate Order");
        m.button(10,PearCore.icon(Material.RED_DYE,"&c-1 item"),"qtminus");
        m.button(11,PearCore.icon(Material.GREEN_DYE,"&a+1 item"),"qtplus");
        m.button(13,PearCore.icon(d.mat,"&a"+d.quantity+"x "+d.mat.name(),"&7Price each: &f"+PearCore.money(d.unit),"&7Total escrow: &a"+PearCore.money(d.unit*d.quantity)),"noop");
        m.button(15,PearCore.icon(Material.REDSTONE,"&c-10% price"),"prminus");
        m.button(16,PearCore.icon(Material.EMERALD,"&a+10% price"),"prplus");
        m.button(22,PearCore.icon(Material.LIME_CONCRETE,"&a&lConfirm & Pay","&7Money reserved until filled or cancelled"),"orderconfirm");
        m.frame();p.openInventory(m.inventory);
    }
    private void updateDraft(Player p,String action){
        Draft d=drafts.get(p.getUniqueId());if(d==null)return;
        int q=d.quantity; double v=d.unit;
        switch(action){case "qtminus" -> q=Math.max(1,q-1);case "qtplus" -> q=Math.min(2304,q+1);
            case "prminus" -> v=Math.max(0.01,Math.round(v*90)/100.0);
            case "prplus" -> v=Math.min(1_000_000.0,Math.round(v*110)/100.0);
        }
        drafts.put(p.getUniqueId(),new Draft(d.mat,q,v));draftMenu(p);
    }
    void createOrder(Player p){
        Draft d=drafts.get(p.getUniqueId());if(d==null)return;
        if(core.needsMoney(p))return;
        double total=Math.round(d.quantity*d.unit*100.0)/100.0;
        if(total<=0||total>=1_000_000_000){PearCore.msg(p,"Invalid order total.");return;}
        if(!core.withdraw(p,total)){PearCore.msg(p,"Not enough money, need "+PearCore.money(total));return;}
        String id=UUID.randomUUID().toString(),path=key("buyorders",id);
        data.set(path+".buyer",p.getUniqueId().toString());data.set(path+".material",d.mat.name());
        data.set(path+".quantity",d.quantity);data.set(path+".total",total);save();
        drafts.remove(p.getUniqueId());PearCore.msg(p,"&aOrder created. " +PearCore.money(total)+" reserved.");orders(p,0);
    }
    private int count(Player p,Material mat){int count=0;for(ItemStack i:p.getInventory().getStorageContents())if(i!=null&&i.getType()==mat)count+=i.getAmount();return count;}
    private void take(Player p,Material mat,int amount){
        for(int i=0;i<p.getInventory().getStorageContents().length&&amount>0;i++){
            ItemStack st=p.getInventory().getItem(i);if(st==null||st.getType()!=mat)continue;
            int n=Math.min(amount,st.getAmount());amount-=n;if(n==st.getAmount())p.getInventory().setItem(i,null);else st.setAmount(st.getAmount()-n);
        }
    }
    private void fulfill(Player p,String id,ClickType click){
        String path=key("buyorders",id);String who=data.getString(path+".buyer");if(who==null){orders(p,0);return;}
        UUID buyer=UUID.fromString(who);double total=data.getDouble(path+".total");
        if(buyer.equals(p.getUniqueId())){
            if(click.isRightClick()){data.set(path,null);save();core.pay(buyer,total);PearCore.msg(p,"Order cancelled and money refunded."); orders(p,0);}
            else PearCore.msg(p,"Right-click your own order to cancel it.");return;
        }
        Material mat=Material.matchMaterial(data.getString(path+".material"));int qty=data.getInt(path+".quantity");
        if(mat==null||qty<=0||count(p,mat)<qty){PearCore.msg(p,"You need &f"+qty+" &7of this item to fulfill the order.");return;}
        if(core.needsMoney(p))return;
        take(p,mat,qty);
        // Store deliveries persistently so offline buyers do not lose items.
        String inbox="mail."+buyer+"."+id;
        data.set(inbox+".item",new ItemStack(mat,1));data.set(inbox+".amount",qty);
        data.set(path,null);save();core.pay(p.getUniqueId(),total);
        PearCore.msg(p,"&aOrder fulfilled! You earned "+PearCore.money(total));
        Player receiver=Bukkit.getPlayer(buyer);if(receiver!=null)deliver(receiver);
        orders(p,0);
    }
    void deliver(Player p){
        String sec="mail."+p.getUniqueId();List<String> ids=keys(sec);if(ids.isEmpty())return;
        int claimed=0;
        for(String id:ids){
            String path=sec+"."+id;Material mat=null;
            ItemStack template=data.getItemStack(path+".item");
            if(template==null)continue;
            mat=template.getType();int amount=Math.max(0,data.getInt(path+".amount"));
            if(p.getInventory().firstEmpty()==-1){PearCore.msg(p,"You have unclaimed orders. Clear inventory and use &a/orders &7to collect.");break;}
            // Deliver stacks and retain remaining if inventory becomes full.
            while(amount>0 && p.getInventory().firstEmpty()!=-1){int take=Math.min(amount,mat.getMaxStackSize());PearCore.give(p,new ItemStack(mat,take));amount-=take;claimed+=take;}
            if(amount==0)data.set(path,null);else data.set(path+".amount",amount);
        }
        save();if(claimed>0)PearCore.msg(p,"&aClaimed "+claimed+" items from completed orders.");
    }
    void sell(Player p){
        PearCore.Menu m=core.menu("sell",6,"&2&lPearSMP &8| &aQuick Sell");
        for(int i=45;i<54;i++)m.button(i,PearCore.icon(Material.GREEN_STAINED_GLASS_PANE,"&8 "),"block");
        m.button(49,PearCore.icon(Material.EMERALD_BLOCK,"&a&lSELL ITEMS","&7Put items in the top 5 rows","&7Server payout uses recent AH asks","&7Click to sell supported items"),"sellconfirm");
        m.button(53,PearCore.icon(Material.BARRIER,"&cReturn Items"),"sellclose");
        p.openInventory(m.inventory);
    }
    private double unit(Material mat){
        List<Double> asks=new ArrayList<>();
        for(String id:keys("auctions")){
            String key=key("auctions",id);ItemStack st=data.getItemStack(key+".item");
            if(st!=null&&st.getType()==mat&&st.getAmount()>0)asks.add(data.getDouble(key+".price")/st.getAmount());
        }
        double fallback=core.getConfig().getDouble("sell.fallback."+mat.name(),0.0);
        if(asks.size()>=core.getConfig().getInt("sell.minimum-ask-count",1)){
            asks.sort(Double::compareTo);
            double observed=asks.get(Math.min(asks.size()-1, (int)Math.floor((asks.size()-1)*0.25)));
            double share=Math.max(0,Math.min(1,core.getConfig().getDouble("sell.auction-share",0.65)));
            // Where fallback exists, limit self-listed price manipulation.
            if(fallback>0)return Math.max(0.01,Math.min(observed*share,fallback*4));
            // No established floor: do not mint money using a self-created AH listing.
            return 0;
        }
        return Math.max(0,fallback);
    }
    void sellContents(Player p,PearCore.Menu m){
        if(core.needsMoney(p))return;
        double total=0;int sold=0;
        List<Integer> indices=new ArrayList<>();
        for(int i=0;i<45;i++){
            ItemStack st=m.inventory.getItem(i);if(st==null||st.getType().isAir())continue;
            double price=unit(st.getType());if(price<=0)continue;
            total+=price*st.getAmount();sold+=st.getAmount();indices.add(i);
        }
        total=Math.round(total*100)/100.0;
        if(sold==0||total<0.01){PearCore.msg(p,"No supported sellable items. Non-sellable items are returned when closed.");return;}
        if(!core.economy.depositPlayer(p,total).transactionSuccess()){PearCore.msg(p,"Money transfer failed; items were not sold.");return;}
        for(int i:indices)m.inventory.setItem(i,null);
        PearCore.msg(p,"&aSold "+sold+" items for &f"+PearCore.money(total));p.closeInventory();
    }
    void click(Player p,PearCore.Menu m,String action,ClickType click){
        if(action.equals("ahnext")){ah(p,m.page+1);return;}
        if(action.equals("ahprev")){ah(p,m.page-1);return;}
        if(action.equals("ordersnext")){orders(p,m.page+1);return;}
        if(action.equals("ordersprev")){orders(p,m.page-1);return;}
        if(action.equals("ahcreate")){
            ItemStack held=p.getInventory().getItemInMainHand();
            if(held.getType().isAir()){PearCore.msg(p,"Hold the item to list first.");return;}
            core.ask(p,"&aEnter the TOTAL auction price:",text->list(p,amount(text)));return;
        }
        if(action.equals("claim")){deliver(p);orders(p,0);return;}
        if(action.equals("ordercreate")){catalog(p,0);return;}
if(action.equals("catalognext")){catalog(p,m.page+1);return;}
if(action.equals("catalogprev")){catalog(p,m.page-1);return;}
if(action.equals("catalogback")){orders(p,0);return;}
if(action.startsWith("catalogpick:")){Material mat=Material.matchMaterial(action.substring(12));if(mat!=null)draftFromCatalog(p,mat);return;}
        if(action.equals("orderconfirm")){createOrder(p);return;}
        if(action.equals("qtminus")||action.equals("qtplus")||action.equals("prminus")||action.equals("prplus")){updateDraft(p,action);return;}
        if(action.startsWith("buy:")){buy(p,action.substring(4),click);return;}
        if(action.startsWith("fulfill:")){fulfill(p,action.substring(8),click);}
    }
}
