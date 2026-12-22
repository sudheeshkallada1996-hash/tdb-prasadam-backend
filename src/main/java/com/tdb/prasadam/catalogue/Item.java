package com.tdb.prasadam.catalogue;

import com.tdb.prasadam.entity.VersionedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "items")
public class Item extends VersionedEntity {

    @Column(name = "temple_id", nullable = false, updatable = false)
    private Long templeId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(nullable = false)
    private boolean active;

    protected Item() {}

    public Item(Long templeId, String name, BigDecimal price, boolean active) {
        this.templeId = templeId;
        this.name = name;
        this.active = active;
        changePrice(price);
    }

    public void rename(String name) {
        this.name = name;
    }

    /** Rejects fractions of a paisa instead of rounding them. */
    public void changePrice(BigDecimal price) {
        this.price = price.setScale(2);
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public boolean isActive() {
        return active;
    }
}
