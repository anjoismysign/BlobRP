package io.github.anjoismysign.blobrp.merchant;

import io.github.anjoismysign.anjo.entities.Result;
import io.github.anjoismysign.bloblib.api.BlobLibEconomyAPI;
import io.github.anjoismysign.bloblib.api.BlobLibTranslatableAPI;
import io.github.anjoismysign.bloblib.inventory.MetaBlobInventory;
import io.github.anjoismysign.bloblib.inventory.MetaInventoryButton;
import io.github.anjoismysign.bloblib.listener.SimpleEventListener;
import io.github.anjoismysign.bloblib.translatable.TranslatableBlock;
import io.github.anjoismysign.bloblib.translatable.TranslatableSnippet;
import io.github.anjoismysign.blobrp.BlobRP;
import io.github.anjoismysign.blobrp.director.RPManagerDirector;
import io.github.anjoismysign.blobrp.entity.ShopArticle;
import io.github.anjoismysign.blobrp.inventory.MerchantInventory;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.floodgate.api.FloodgateApi;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Shows a merchant to Bedrock Edition players as a Floodgate {@link SimpleForm}
 * instead of a chest inventory.
 * <p>
 * Only touch this class after checking that the "floodgate" plugin is enabled.
 * Loading it at all needs Floodgate's classes, so the check must live in another class
 * (see {@link MerchantInventory#open(Player)}); otherwise it throws
 * {@link NoClassDefFoundError} on servers without Floodgate.
 */
public final class BedrockMerchantForm {

    private BedrockMerchantForm() {
    }

    /**
     * @param player the player to check
     * @return true if the player joined through Geyser/Floodgate
     */
    public static boolean isBedrockPlayer(@NotNull Player player) {
        return FloodgateApi.getInstance().isFloodgatePlayer(player.getUniqueId());
    }

    /**
     * Sends the merchant as a form. Each shop article button of the
     * {@link MetaBlobInventory} becomes a form button, in slot order.
     *
     * @return true if Floodgate accepted the form
     */
    public static boolean send(@NotNull RPManagerDirector director,
                               @NotNull MerchantInventory merchantInventory,
                               @NotNull Player player) {
        String locale = player.getLocale();
        MetaBlobInventory metaBlobInventory = MetaBlobInventory.ofKeyOrThrow(merchantInventory.getIdentifier(), locale);

        List<MetaInventoryButton> buttons = new ArrayList<>(metaBlobInventory.getButtonManager().getAllButtons());
        buttons.sort(Comparator.comparingInt(button -> {
            int minimum = Integer.MAX_VALUE;
            for (int slot : button.getSlots()) {
                if (slot < minimum) {
                    minimum = slot;
                }
            }
            return minimum;
        }));

        List<String> articleKeys = new ArrayList<>();
        String information;
        @Nullable String content = metaBlobInventory.getForm().content();
        if (content != null){
            information = content;
        } else {
            @Nullable TranslatableBlock informationBlock = BlobLibTranslatableAPI.getInstance().getTranslatableBlock("BlobRP.Bedrock-Merchants-View-Information", locale);
            if (informationBlock == null) {
                BlobRP.getInstance().getLogger().severe("'BlobRP.Bedrock-Merchants-View-Information' is not a TranslatableBlock!");
                information = "";
            } else {
                information = String.join("\n", informationBlock.get());
            }
        }
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(metaBlobInventory.getTitle())
                .content(information);
        buttons.forEach(button->{
            if (!button.hasMeta() || !button.getMeta().equals(MerchantInventory.META())) {
                return;
            }
            Result<ShopArticle> result = merchantInventory.isLinked(button);
            if (!result.isValid()) {
                return;
            }
            ShopArticle article = result.value();
            builder.button(buttonText(director, article, locale));
            articleKeys.add(article.getKey());
        });

        UUID uuid = player.getUniqueId();
        builder.validResultHandler(response -> {
            int index = response.clickedButtonId();
            if (index >= articleKeys.size()) {
                return;
            }
            String articleKey = articleKeys.get(index);
            Bukkit.getScheduler().runTask(director.getPlugin(), () -> {
                Player online = Bukkit.getPlayer(uuid);
                if (online == null) {
                    return;
                }
                ShopArticle article = director.getShopArticleDirector()
                        .getObjectManager()
                        .getObject(articleKey);
                if (article == null) {
                    return;
                }
                director.getMerchantManager().purchase(online, article);
            });
        });
        return FloodgateApi.getInstance().sendForm(uuid, builder);
    }

    @NotNull
    private static String buttonText(@NotNull RPManagerDirector director,
                                     @NotNull ShopArticle article,
                                     @NotNull String locale) {
        ItemStack display = article.cloneDisplay(locale, 1);
        String name = LegacyComponentSerializer.legacySection().serialize(display.effectiveName());
        SimpleEventListener<String> merchantsView = director.getConfigManager().merchantsView();
        if (!merchantsView.register()) {
            return name;
        }
        @Nullable TranslatableSnippet detailSnippet = BlobLibTranslatableAPI.getInstance().getTranslatableSnippet("BlobRP.Bedrock-Merchants-View", locale);
        if (detailSnippet == null){
            BlobRP.getInstance().getLogger().severe("'BlobRP.Bedrock-Merchants-View' is not a TranslatableSnippet!");
            return name;
        }
        String price = BlobLibEconomyAPI.getInstance().getElasticEconomy()
                .map(article.getBuyingCurrency())
                .format(article.getBuyPrice());
        String detail = detailSnippet.modder().replace("%format%", price).get().get();
        if (detail.isEmpty()) {
            return name;
        }
        return (name + "\n" + detail).replaceAll("§.", "");
    }
}
