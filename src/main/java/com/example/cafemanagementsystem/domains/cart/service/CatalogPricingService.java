package com.example.cafemanagementsystem.domains.cart.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.*;
import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;
import com.example.cafemanagementsystem.domains.menu.entity.MenuOption;
import com.example.cafemanagementsystem.domains.menu.entity.MenuOptionItem;
import com.example.cafemanagementsystem.domains.menu.entity.MenuStatus;
import com.example.cafemanagementsystem.domains.menu.repository.MenuItemRepository;
import com.example.cafemanagementsystem.domains.menu.repository.MenuOptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.*;
import static com.example.cafemanagementsystem.domains.cart.payload.CartPayload.Availability.AVAILABLE;
import static com.example.cafemanagementsystem.domains.cart.payload.CartPayload.Availability.OPTIONS_CHANGED;
import static com.example.cafemanagementsystem.domains.cart.payload.CartPayload.Availability.UNAVAILABLE;

@Service
@RequiredArgsConstructor
public class CatalogPricingService {
    private static final long MAX_SAFE_INTEGER = 9_007_199_254_740_991L;
    private static final BigInteger MAX_MONEY = BigInteger.valueOf(MAX_SAFE_INTEGER);
    private final MenuItemRepository menus;
    private final MenuOptionRepository options;

    private record Combination(UUID menuId, List<UUID> optionIds) {}

    public static void validateVersion(Long version) {
        if (version == null || version < 0 || version > MAX_SAFE_INTEGER) throw new BaseException(INVALID_CART_REQUEST);
    }

    public List<CartItemInput> normalize(List<CartItemInput> items) {
        if (items == null) throw new BaseException(INVALID_CART_REQUEST);
        Map<Combination, Integer> quantities = new LinkedHashMap<>();
        for (CartItemInput item : items) {
            if (item == null || item.menuId() == null || item.quantity() == null
                    || item.quantity() < 1 || item.quantity() > 99 || item.optionItemIds() == null) {
                throw new BaseException(INVALID_CART_REQUEST);
            }
            Set<UUID> distinct = new HashSet<>(item.optionItemIds());
            if (distinct.contains(null)) throw new BaseException(INVALID_CART_REQUEST);
            if (distinct.size() != item.optionItemIds().size()) throw new BaseException(INVALID_OPTIONS);
            var optionIds = distinct.stream().sorted(Comparator.comparing(UUID::toString)).toList();
            var key = new Combination(item.menuId(), optionIds);
            if (quantities.merge(key, item.quantity(), Integer::sum) > 99) throw new BaseException(INVALID_CART_REQUEST);
        }
        return quantities.entrySet().stream().map(entry -> new CartItemInput(
                entry.getKey().menuId(), entry.getValue(), entry.getKey().optionIds())).toList();
    }

    @Transactional(readOnly = true)
    public List<CartLine> price(List<CartItemInput> selections, Map<CartItemInput, String> lastLabels) {
        if (selections.isEmpty()) return List.of();
        var ids = selections.stream().map(CartItemInput::menuId).distinct().toList();
        var visibleMenus = menus.findVisibleMenusByIds(ids).stream()
                .collect(Collectors.toMap(MenuItem::getId, Function.identity()));
        var groups = options.findCartGroups(ids).stream()
                .collect(Collectors.groupingBy(group -> group.getMenuItem().getId()));

        List<CartLine> result = new ArrayList<>();
        for (CartItemInput selection : selections) {
            MenuItem menu = visibleMenus.get(selection.menuId());
            var lastLabel = lastLabels.get(selection);
            if (menu == null || !validName(menu.getName()) || !validMoney(menu.getBasePrice()) || !validMoney(menu.getSellPrice())) {
                result.add(new CartLine(selection, UNAVAILABLE, null, lastLabel));
            } else if (menu.getStatus() == MenuStatus.SOLD_OUT) {
                result.add(new CartLine(selection, Availability.SOLD_OUT, null, lastLabel));
            } else {
                PricedLine pricing = priceOptions(selection, menu, groups.getOrDefault(menu.getId(), List.of()));
                result.add(pricing == null ? new CartLine(selection, OPTIONS_CHANGED, null, lastLabel)
                        : new CartLine(selection, AVAILABLE, pricing, null));
            }
        }
        return List.copyOf(result);
    }

    /** Hold each menu's edit lock through the final price check and payment commit. */
    public List<CartLine> priceForCheckout(List<CartItemInput> selections) {
        if (!selections.isEmpty()) menus.lockForCheckout(selections.stream().map(CartItemInput::menuId).distinct().toList());
        return price(selections, Map.of());
    }

    private PricedLine priceOptions(CartItemInput selection, MenuItem menu, List<MenuOption> groups) {
        Set<UUID> remaining = new HashSet<>(selection.optionItemIds());
        List<OptionPriceSnapshot> selected = new ArrayList<>();
        BigInteger unitBase = BigInteger.valueOf(menu.getBasePrice());
        BigInteger unitSell = BigInteger.valueOf(menu.getSellPrice());
        for (MenuOption group : groups) {
            int count = 0;
            for (MenuOptionItem item : group.getOptionItems()) {
                if (!item.getState() || !remaining.remove(item.getId())) continue;
                if (!validAdjustment(item.getBasePrice()) || !validAdjustment(item.getSellPrice())
                        || !validName(group.getOptionName()) || !validName(item.getItemName())) return null;
                count++;
                selected.add(new OptionPriceSnapshot(group.getId(), group.getOptionName(), item.getId(),
                        item.getItemName(), item.getBasePrice(), item.getSellPrice()));
                unitBase = unitBase.add(BigInteger.valueOf(item.getBasePrice()));
                unitSell = unitSell.add(BigInteger.valueOf(item.getSellPrice()));
            }
            if ((group.isRequired() && count == 0) || (!group.isMultiple() && count > 1)) return null;
        }
        BigInteger quantity = BigInteger.valueOf(selection.quantity());
        BigInteger lineBase = unitBase.multiply(quantity);
        BigInteger lineSell = unitSell.multiply(quantity);
        if (!remaining.isEmpty() || lineBase.signum() < 0 || lineSell.signum() < 0
                || lineBase.compareTo(MAX_MONEY) > 0 || lineSell.compareTo(MAX_MONEY) > 0) return null;

        selected.sort(Comparator.comparing((OptionPriceSnapshot option) -> option.groupId().toString())
                .thenComparing(option -> option.optionItemId().toString()));
        return new PricedLine(menu.getId(), menu.getName(), selection.quantity(), menu.getBasePrice(), menu.getSellPrice(),
                List.copyOf(selected), unitBase.longValueExact(), unitSell.longValueExact(),
                lineBase.longValueExact(), lineSell.longValueExact());
    }

    private static boolean validMoney(Long value) {
        return value != null && value >= 0 && value <= MAX_SAFE_INTEGER;
    }

    private static boolean validName(String value) {
        return value != null && !value.isBlank() && value.codePointCount(0, value.length()) <= 100;
    }

    private static boolean validAdjustment(Long value) {
        return value != null && value >= -MAX_SAFE_INTEGER && value <= MAX_SAFE_INTEGER;
    }

    public CartView view(long version, List<CartLine> lines) {
        if (lines.stream().anyMatch(line -> line.availability() != AVAILABLE)) {
            return new CartView(version, lines, null, null);
        }
        long base = 0, sell = 0;
        for (CartLine line : lines) {
            base += line.pricing().lineBaseAmount();
            sell += line.pricing().lineSellAmount();
            if (base > MAX_SAFE_INTEGER || sell > MAX_SAFE_INTEGER) throw new BaseException(INVALID_CART_REQUEST);
        }
        return new CartView(version, lines, base, sell);
    }

    public static void requireAvailable(CartLine line) {
        switch (line.availability()) {
            case AVAILABLE -> { }
            case SOLD_OUT -> throw new BaseException(BaseExceptionStatus.SOLD_OUT);
            case UNAVAILABLE -> throw new BaseException(MENU_UNAVAILABLE);
            case OPTIONS_CHANGED -> throw new BaseException(INVALID_OPTIONS);
        }
    }

    public static String selectionLabel(PricedLine pricing) {
        if (pricing.selectedOptions().isEmpty()) return pricing.menuName();
        return pricing.menuName() + " (" + pricing.selectedOptions().stream()
                .map(OptionPriceSnapshot::optionItemName).collect(Collectors.joining(", ")) + ")";
    }
}
