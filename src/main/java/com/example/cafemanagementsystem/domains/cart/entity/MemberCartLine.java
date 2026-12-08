package com.example.cafemanagementsystem.domains.cart.entity;

import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartItemInput;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "member_cart_line", uniqueConstraints = @UniqueConstraint(
        name = "uk_member_cart_line_position", columnNames = {"user_id", "line_position"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberCartLine {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(length = 16)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private MemberCart cart;

    @Column(name = "line_position", nullable = false, updatable = false)
    private int position;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "menu_id", nullable = false, length = 16)
    private UUID menuId;

    @Column(nullable = false)
    private int quantity;

    @Getter
    @Column(name = "last_selection_label", columnDefinition = "longtext", nullable = false)
    private String lastSelectionLabel;

    @ElementCollection
    @CollectionTable(name = "member_cart_option", joinColumns = @JoinColumn(name = "line_id"))
    @OrderColumn(name = "option_position")
    @Column(name = "option_item_id", nullable = false, length = 16)
    @JdbcTypeCode(SqlTypes.BINARY)
    @BatchSize(size = 64)
    private List<UUID> optionItemIds = new ArrayList<>();

    MemberCartLine(MemberCart cart, int position) {
        this.cart = cart;
        this.position = position;
    }

    CartItemInput selection() {
        return new CartItemInput(menuId, quantity, List.copyOf(optionItemIds));
    }

    void replace(CartItemInput selection, String label) {
        menuId = selection.menuId();
        quantity = selection.quantity();
        lastSelectionLabel = label;
        optionItemIds.clear();
        optionItemIds.addAll(selection.optionItemIds());
    }
}
