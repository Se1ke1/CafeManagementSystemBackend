package com.example.cafemanagementsystem.domains.cart.entity;

import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartItemInput;
import com.example.cafemanagementsystem.domains.users.entity.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "member_cart")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberCart {
    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "user_id", length = 16)
    private UUID userId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User owner;

    @Getter
    @Column(name = "cart_version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<MemberCartLine> lines = new ArrayList<>();

    public MemberCart(User owner) {
        this.owner = owner;
    }

    public Map<CartItemInput, String> savedSelections() {
        Map<CartItemInput, String> selections = new LinkedHashMap<>();
        for (MemberCartLine line : lines) {
            selections.put(line.selection(), line.getLastSelectionLabel());
        }
        return selections;
    }

    public void replace(Map<CartItemInput, String> selections) {
        int position = 0;
        for (var entry : selections.entrySet()) {
            if (position == lines.size()) {
                lines.add(new MemberCartLine(this, position));
            }
            lines.get(position++).replace(entry.getKey(), entry.getValue());
        }
        lines.subList(position, lines.size()).clear();
        version++;
    }
}
