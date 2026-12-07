package io.github.anjoismysign.blobrp.inventory;

import io.github.anjoismysign.anjo.entities.Result;
import io.github.anjoismysign.bloblib.api.BlobLibEconomyAPI;
import io.github.anjoismysign.bloblib.api.BlobLibInventoryAPI;
import io.github.anjoismysign.bloblib.api.BlobLibTranslatableAPI;
import io.github.anjoismysign.bloblib.inventory.MetaBlobInventory;
import io.github.anjoismysign.bloblib.inventory.MetaBlobInventoryTracker;
import io.github.anjoismysign.bloblib.inventory.MetaInventoryButton;
import io.github.anjoismysign.bloblib.listener.SimpleEventListener;
import io.github.anjoismysign.bloblib.translatable.TranslatableBlock;
import io.github.anjoismysign.blobrp.director.RPManagerDirector;
import io.github.anjoismysign.blobrp.entity.ShopArticle;
import io.github.anjoismysign.blobrp.merchant.BedrockMerchantForm;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class MerchantInventory {
    private final static String META = "BLOBRP_SHOPARTICLE";
    @NotNull
    private final RPManagerDirector director;
    @NotNull
    private final String identifier;

    public static String META() {
        return META;
    }

    public MerchantInventory(@NotNull RPManagerDirector director,
                             @NotNull String identifier) {
        this.director = Objects.requireNonNull(director);
        this.identifier = Objects.requireNonNull(identifier);
    }

    @NotNull
    public String getIdentifier() {
        return identifier;
    }

    /**
     * Opens this merchant. Bedrock Edition players (through Floodgate)
     * receive a form instead of the chest inventory.
     *
     * @param player the player to open it for
     */
    public void open(@NotNull Player player) {
        Objects.requireNonNull(player);
        // Checked here, not in BedrockMerchantForm: loading that class needs Floodgate
        if (Bukkit.getPluginManager().isPluginEnabled("floodgate")
                && BedrockMerchantForm.isBedrockPlayer(player)
                && BedrockMerchantForm.send(director, this, player)) {
            return;
        }

        @Nullable MetaBlobInventoryTracker tracker = BlobLibInventoryAPI.getInstance().trackMetaInventory(player, identifier);
        if (tracker == null) {
            return;
        }
        MetaBlobInventory liveInventory = tracker.getInventory();
        String liveLocale = tracker.getLocale();
        liveInventory.getButtonManager().getAllButtons().forEach(button -> {
            if (!button.hasMeta() || !button.getMeta().equals(META)) {
                return;
            }
            Result<ShopArticle> result = isLinked(button);
            if (!result.isValid()) {
                return;
            }
            button.setDisplay(buildDisplay(result.value(), liveLocale), liveInventory);
        });
    }

    /**
     * Builds the chest-inventory display of an article: its item plus the
     * merchants-view price lore, when enabled.
     */
    @NotNull
    private ItemStack buildDisplay(@NotNull ShopArticle article, @NotNull String locale) {
        ItemStack itemStack = article.cloneDisplay(locale, 1);
        SimpleEventListener<String> merchantsView = director.getConfigManager().merchantsView();
        if (!merchantsView.register()) {
            return itemStack;
        }
        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null) {
            return itemStack;
        }
        Optional<String> buyingCurrency = article.getBuyingCurrency();
        String price = BlobLibEconomyAPI.getInstance().getElasticEconomy()
                .map(buyingCurrency)
                .format(article.getBuyPrice());
        TranslatableBlock block = BlobLibTranslatableAPI.getInstance().getTranslatableBlock(merchantsView.value(), locale);
        List<String> parseLore = block.get()
                .stream()
                .map(s -> s.replace("%format%", price))
                .toList();
        List<String> lore = itemMeta.hasLore() ? new ArrayList<>(itemMeta.getLore()) : new ArrayList<>();
        lore.addAll(parseLore);
        itemMeta.setLore(lore);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    public Result<ShopArticle> isLinked(MetaInventoryButton button) {
        if (button.getSubMeta() == null) {
            return Result.invalidBecauseNull();
        }
        String subMeta = button.getSubMeta();
        ShopArticle article = director.getShopArticleDirector().getObjectManager().getObject(subMeta);
        if (article == null) {
            return Result.invalidBecauseNull();
        }
        return Result.valid(article);
    }
}
