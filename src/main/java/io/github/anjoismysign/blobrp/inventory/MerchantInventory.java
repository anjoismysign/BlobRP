package io.github.anjoismysign.blobrp.inventory;

import io.github.anjoismysign.anjo.entities.Result;
import io.github.anjoismysign.bloblib.api.BlobLibEconomyAPI;
import io.github.anjoismysign.bloblib.api.BlobLibInventoryAPI;
import io.github.anjoismysign.bloblib.api.BlobLibTranslatableAPI;
import io.github.anjoismysign.bloblib.inventory.InventoryBuilderCarrier;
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

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class MerchantInventory {
    private final static String META = "BLOBRP_SHOPARTICLE";
    @NotNull
    private final RPManagerDirector director;
    @NotNull
    private final String identifier;
    @NotNull
    private final MetaBlobInventory parsedInventory;

    public static String META() {
        return META;
    }

    public MerchantInventory(@NotNull RPManagerDirector director,
                             @NotNull String identifier,
                             @NotNull InventoryBuilderCarrier<MetaInventoryButton> carrier) {
        this.director = director;
        this.identifier = identifier;
        String locale = carrier.locale();
        parsedInventory = MetaBlobInventory.fromInventoryBuilderCarrier(carrier);
        parsedInventory.getButtonManager().getAllButtons().forEach(button -> {
            if (!button.hasMeta()) {
                return;
            }
            if (!button.getMeta().equals(META)) {
                return;
            }
            Result<ShopArticle> result = isLinked(button);
            if (!result.isValid()) {
                return;
            }
            ShopArticle article = result.value();
            ItemStack itemStack = article.cloneDisplay(locale, 1);
            Optional<String> buyingCurrency = article.getBuyingCurrency();
            double price = article.getBuyPrice();
            SimpleEventListener<String> merchantsView = director.getConfigManager().merchantsView();
            if (merchantsView.register()) {
                TranslatableBlock block = BlobLibTranslatableAPI.getInstance().getTranslatableBlock(merchantsView.value(), locale);
                List<String> parseLore = block.get()
                        .stream()
                        .map(s -> s.replace("%format%",
                                BlobLibEconomyAPI.getInstance().getElasticEconomy()
                                        .map(buyingCurrency)
                                        .format(price)))
                        .toList();
                ItemMeta itemMeta = itemStack.getItemMeta();
                if (itemMeta == null) {
                    button.setDisplay(itemStack, parsedInventory);
                    return;
                }
                if (itemMeta.hasLore()) {
                    List<String> lore = itemMeta.getLore();
                    lore.addAll(parseLore);
                    itemMeta.setLore(lore);
                } else {
                    itemMeta.setLore(parseLore);
                }
                itemStack.setItemMeta(itemMeta);
            }
            button.setDisplay(itemStack, parsedInventory);
        });
    }

    public MetaBlobInventory getParsedInventory(){
        return parsedInventory;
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
        if (tracker == null){
            return;
        }
        MetaBlobInventory liveInventory = tracker.getInventory();
        parsedInventory.getButtonManager().getAllButtons().forEach(parsedButton -> {
            String key = parsedButton.getKey();
            MetaInventoryButton liveButton = Objects.requireNonNull(liveInventory.getButton(key), "liveButton should exist since liveInventory and parsed buttonManager are based on the same InventoryBuilderCarrier");
            liveButton.setDisplay(liveInventory.getDefaultButton(key), liveInventory);
        });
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
