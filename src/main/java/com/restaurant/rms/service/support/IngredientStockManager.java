package com.restaurant.rms.service.support;

import com.restaurant.rms.entity.InventoryItem;
import com.restaurant.rms.entity.MenuItem;
import com.restaurant.rms.entity.MenuItemIngredient;
import com.restaurant.rms.exception.InsufficientStockException;
import com.restaurant.rms.repository.InventoryItemRepository;
import com.restaurant.rms.repository.MenuItemIngredientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Keeps the inventory in sync with what the kitchen has to cook.
 *
 * <p>Extracted from {@code OrderServiceImpl}, which previously contained two
 * almost identical loops (deduct / restore). The order service now only says
 * <em>what</em> happened ("these dishes were ordered / given back") and this
 * class decides <em>how</em> the stock changes (Single Responsibility).</p>
 */
@Component
@RequiredArgsConstructor
public class IngredientStockManager {

    private final MenuItemIngredientRepository ingredientRepository;
    private final InventoryItemRepository inventoryRepository;

    /**
     * Removes the ingredients needed for {@code quantity} portions of {@code menuItem}.
     * All ingredients are checked before any stock is changed, so a shortage never
     * leaves the inventory half-updated.
     *
     * @throws InsufficientStockException if any ingredient is short
     */
    public void consume(MenuItem menuItem, int quantity) {
        List<MenuItemIngredient> ingredients = ingredientRepository.findByMenuItemId(menuItem.getId());
        for (MenuItemIngredient ingredient : ingredients) {
            InventoryItem stock = ingredient.getInventoryItem();
            BigDecimal required = requiredAmount(ingredient, quantity);
            if (stock.getCurrentStock().compareTo(required) < 0) {
                throw new InsufficientStockException(stock.getName(), required, stock.getCurrentStock());
            }
        }
        for (MenuItemIngredient ingredient : ingredients) {
            adjust(ingredient.getInventoryItem(), requiredAmount(ingredient, quantity).negate());
        }
    }

    /** Gives back the ingredients of {@code quantity} portions of {@code menuItem}. */
    public void release(MenuItem menuItem, int quantity) {
        for (MenuItemIngredient ingredient : ingredientRepository.findByMenuItemId(menuItem.getId())) {
            adjust(ingredient.getInventoryItem(), requiredAmount(ingredient, quantity));
        }
    }

    private static BigDecimal requiredAmount(MenuItemIngredient ingredient, int quantity) {
        return ingredient.getQuantity().multiply(BigDecimal.valueOf(quantity));
    }

    private void adjust(InventoryItem stock, BigDecimal delta) {
        stock.setCurrentStock(stock.getCurrentStock().add(delta));
        inventoryRepository.save(stock);
    }
}
