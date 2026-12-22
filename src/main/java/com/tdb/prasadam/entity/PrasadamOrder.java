package com.tdb.prasadam.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "orders")
public class PrasadamOrder extends VersionedEntity {

    @Column(name = "temple_id", nullable = false, updatable = false)
    private Long templeId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "counter_id", nullable = false, updatable = false)
    private Counter counter;

    @Column(name = "devotee_name", nullable = false, updatable = false, length = 120)
    private String devoteeName;

    @Column(nullable = false, updatable = false, length = 16)
    private String phone;

    @Column(name = "collection_date", nullable = false, updatable = false)
    private LocalDate collectionDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private OrderStatus status = OrderStatus.CONFIRMED;

    @Column(nullable = false, updatable = false, precision = 16, scale = 2)
    private BigDecimal total = BigDecimal.ZERO.setScale(2);

    @Column(name = "client_key", updatable = false, length = 64)
    private String clientKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_hash", updatable = false, length = 64)
    private String requestHash;

    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)
    @OrderBy("id")
    private List<OrderLine> lines = new ArrayList<>();

    protected PrasadamOrder() {}

    public PrasadamOrder(Long templeId, Counter counter, String devoteeName, String phone, LocalDate collectionDate,
                         String clientKey, String requestHash) {
        this.templeId = templeId;
        this.counter = counter;
        this.devoteeName = devoteeName;
        this.phone = phone;
        this.collectionDate = collectionDate;
        this.clientKey = clientKey;
        this.requestHash = requestHash;
    }

    /** Copies the current name and price, and keeps the total in step. */
    public void addLine(Item item, int quantity) {
        var line = new OrderLine(this, item, quantity);
        lines.add(line);
        total = total.add(line.getLineTotal());
    }

    /** Only a confirmed order can be cancelled. The caller gives back its stock first. */
    public void cancel() {
        if (status != OrderStatus.CONFIRMED) {
            throw new IllegalStateException("Only a confirmed order can be cancelled");
        }
        status = OrderStatus.CANCELLED;
    }

    public Long getTempleId() {
        return templeId;
    }

    public Counter getCounter() {
        return counter;
    }

    public String getDevoteeName() {
        return devoteeName;
    }

    public String getPhone() {
        return phone;
    }

    public LocalDate getCollectionDate() {
        return collectionDate;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public String getClientKey() {
        return clientKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public List<OrderLine> getLines() {
        return List.copyOf(lines);
    }
}
