package sk.liska.luk;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class LiskaLuk extends JavaPlugin implements Listener {

    private static final long TRVANIE = 2 * 60 * 20L; // 2 minuty v tickoch

    private NamespacedKey kluc;
    private BukkitTask casovac;

    @Override
    public void onEnable() {
        kluc = new NamespacedKey(this, "luk");
        getServer().getPluginManager().registerEvents(this, this);
        // po pade servera mohli hracom luky ostat
        getServer().getOnlinePlayers().forEach(this::odober);
    }

    @Override
    public void onDisable() {
        getServer().getOnlinePlayers().forEach(this::odober);
        casovac = null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // opakovany prikaz: stare luky prec a cas odznova
        if (casovac != null) casovac.cancel();

        for (Player hrac : getServer().getOnlinePlayers()) {
            odober(hrac);
            if (hrac.getInventory().addItem(vytvorLuk(), vytvorSip()).isEmpty()) {
                hrac.sendMessage(Component.text("Dostal si Liska luk na 2 minuty!", NamedTextColor.GOLD));
            } else {
                hrac.sendMessage(Component.text("Mas plny inventar, luk alebo sip sa nezmestil.", NamedTextColor.RED));
            }
        }

        casovac = getServer().getScheduler().runTaskLater(this, () -> {
            casovac = null;
            getServer().getOnlinePlayers().forEach(this::odober);
            getServer().broadcast(Component.text("Liska luk skoncil.", NamedTextColor.GOLD));
        }, TRVANIE);
        return true;
    }

    private ItemStack vytvorLuk() {
        ItemStack luk = ItemStack.of(org.bukkit.Material.BOW);
        luk.editMeta(meta -> {
            meta.displayName(Component.text("Liska luk", NamedTextColor.GOLD));
            meta.addEnchant(Enchantment.POWER, 4, true);
            meta.addEnchant(Enchantment.FLAME, 1, true);
            meta.addEnchant(Enchantment.INFINITY, 1, true);
            meta.getPersistentDataContainer().set(kluc, PersistentDataType.BOOLEAN, true);
        });
        return luk;
    }

    // Infinity potrebuje aspon jeden sip; ma rovnaku znacku, takze sa tiez odoberie
    private ItemStack vytvorSip() {
        ItemStack sip = ItemStack.of(org.bukkit.Material.ARROW);
        sip.editMeta(meta -> {
            meta.displayName(Component.text("Liska sip", NamedTextColor.GOLD));
            meta.getPersistentDataContainer().set(kluc, PersistentDataType.BOOLEAN, true);
        });
        return sip;
    }

    private boolean jeLuk(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(kluc);
    }

    private void odober(Player hrac) {
        PlayerInventory inv = hrac.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (jeLuk(inv.getItem(i))) inv.setItem(i, null);
        }
        if (jeLuk(hrac.getItemOnCursor())) hrac.setItemOnCursor(null);
        // napr. crafting policka v otvorenom inventari
        var horny = hrac.getOpenInventory().getTopInventory();
        for (int i = 0; i < horny.getSize(); i++) {
            if (jeLuk(horny.getItem(i))) horny.setItem(i, null);
        }
    }

    // hrac, ktory bol pri konci offline
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (casovac == null) odober(e.getPlayer());
    }

    // --- aby sa luk nedal schovat alebo niekomu posunut ---

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (jeLuk(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(this::jeLuk);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        PlayerInventory inv = e.getWhoClicked().getInventory();
        boolean luk = jeLuk(e.getCurrentItem()) || jeLuk(e.getCursor())
                || (e.getHotbarButton() >= 0 && jeLuk(inv.getItem(e.getHotbarButton())))
                || (e.getClick() == ClickType.SWAP_OFFHAND && jeLuk(inv.getItemInOffHand()));
        if (!luk) return;
        // cudzi inventar (truhla...) alebo vkladanie do bundle
        if (e.getView().getTopInventory().getType() != InventoryType.CRAFTING
                || (e.isRightClick() && (jeBundle(e.getCurrentItem()) || jeBundle(e.getCursor())))) {
            e.setCancelled(true);
        }
    }

    private boolean jeBundle(ItemStack item) {
        return item != null && item.getType().name().endsWith("BUNDLE");
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (jeLuk(e.getOldCursor())
                && e.getView().getTopInventory().getType() != InventoryType.CRAFTING) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntity(PlayerInteractEntityEvent e) {
        if (jeLuk(e.getPlayer().getInventory().getItem(e.getHand()))) e.setCancelled(true);
    }

    @EventHandler
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (jeLuk(e.getPlayerItem())) e.setCancelled(true);
    }

    @EventHandler
    public void onBlock(PlayerInteractEvent e) {
        // police, ozdobne hrnce a pod.; strielat sa da dalej
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && jeLuk(e.getItem())) {
            e.setUseInteractedBlock(Event.Result.DENY);
        }
    }
}
