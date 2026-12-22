package com.tdb.prasadam.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "items")
public class Item extends VersionedEntity {

    @Column(name = "temple_id", nullable = false, updatable = false)
    private Long templeId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    /** Units per collection date. Null means unlimited. */
    @Column(name = "daily_limit")
    private Integer dailyLimit;

    @Column(nullable = false)
    private boolean active;

    /** The Idempotency-Key the item was created with, if any. */
    @Column(name = "client_key", updatable = false, length = 64)
    private String clientKey;

    /** A hash of what the create request said, to spot a reused key with different details. */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_hash", updatable = false, length = 64)
    private String requestHash;

    protected Item() {}

    public Item(Long templeId, String name, BigDecimal price, Integer dailyLimit, boolean active) {
        this(templeId, name, price, dailyLimit, active, null, null);
    }

    public Item(Long templeId, String name, BigDecimal price, Integer dailyLimit, boolean active,
                String clientKey, String requestHash) {
        this.templeId = templeId;
        this.name = name;
        this.dailyLimit = dailyLimit;
        this.active = active;
        this.clientKey = clientKey;
        this.requestHash = requestHash;
        changePrice(price);
    }

    public void rename(String name) {
        this.name = name;
    }

    /** Rejects fractions of a paisa instead of rounding them. */
    public void changePrice(BigDecimal price) {
        this.price = price.setScale(2);
    }

    public void setDailyLimit(Integer dailyLimit) {
        this.dailyLimit = dailyLimit;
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

    public Integer getDailyLimit() {
        return dailyLimit;
    }

    public boolean isActive() {
        return active;
    }

    public String getClientKey() {
        return clientKey;
    }

    public String getRequestHash() {
        return requestHash;
    }
}
