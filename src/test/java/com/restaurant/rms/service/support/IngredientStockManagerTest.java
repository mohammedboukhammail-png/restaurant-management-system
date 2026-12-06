package com.restaurant.rms.service.support;

import com.restaurant.rms.entity.InventoryItem;
import com.restaurant.rms.entity.MenuItem;
import com.restaurant.rms.entity.MenuItemIngredient;
import com.restaurant.rms.exception.InsufficientStockException;
import com.restaurant.rms.repository.InventoryItemRepository;
import com.restaurant.rms.repository.MenuItemIngredientRepository;
import com.restaurant.rms.util.TestDataFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("IngredientStockManager")
class IngredientStockManagerTest {

    @Mock MenuItemIngredientRepository ingredientRepository;
    @Mock InventoryItemRepository inventoryRepository;

    private IngredientStockManager stockManager;
    private MenuItem burger;
    private InventoryItem beef;
    private InventoryItem buns;

    @BeforeEach
    void setUp() {
        stockManager = new IngredientStockManager(ingredientRepository, inventoryRepository);
        burger = TestDataFactory.menuItem(20L, "Burger");
        beef = TestDataFactory.inventoryItem(30L, "Beef Patty", new BigDecimal("1.000"), BigDecimal.ONE);
        buns = TestDataFactory.inventoryItem(31L, "Bun", new BigDecimal("10.000"), BigDecimal.ONE);
        when(ingredientRepository.findByMenuItemId(20L)).thenReturn(List.of(
                ingredient(burger, beef, "0.200"),
                ingredient(burger, buns, "1.000")));
    }

    @Test
    void consumeRemovesIngredientsForEveryPortion() {
        stockManager.consume(burger, 3);

        assertThat(beef.getCurrentStock()).isEqualByComparingTo("0.400");
        assertThat(buns.getCurrentStock()).isEqualByComparingTo("7.000");
        verify(inventoryRepository, times(2)).save(any());
    }

    @Test
    void consumeChangesNothingWhenOneIngredientIsShort() {
        assertThatThrownBy(() -> stockManager.consume(burger, 6))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("Beef Patty");

        assertThat(beef.getCurrentStock()).isEqualByComparingTo("1.000");
        assertThat(buns.getCurrentStock()).isEqualByComparingTo("10.000");
        verify(inventoryRepository, never()).save(any());
    }

    @Test
    void releaseGivesIngredientsBack() {
        stockManager.release(burger, 2);

        assertThat(beef.getCurrentStock()).isEqualByComparingTo("1.400");
        assertThat(buns.getCurrentStock()).isEqualByComparingTo("12.000");
    }

    private static MenuItemIngredient ingredient(MenuItem item, InventoryItem stock, String quantity) {
        MenuItemIngredient ingredient = new MenuItemIngredient();
        ingredient.setMenuItem(item);
        ingredient.setInventoryItem(stock);
        ingredient.setQuantity(new BigDecimal(quantity));
        return ingredient;
    }
}
