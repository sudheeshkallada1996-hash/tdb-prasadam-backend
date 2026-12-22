package com.tdb.prasadam.inventory;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Uses single conditional statements so PostgreSQL checks and changes a row under one lock.
 * Reading the balance first and writing it later would oversell.
 */
@Repository
class DailyStockRepository {
    private static final String STOCK = """
            select i.id as item_id, i.name as item_name, i.active as item_active, cast(:date as date) as date,
                   s.daily_limit, coalesce(s.booked, 0) as booked, s.daily_limit - s.booked as available
            from items i
            left join daily_stock s on s.item_id = i.id and s.stock_date = :date
            """;

    private final JdbcClient jdbc;

    DailyStockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns false and changes nothing when the limit would be exceeded. */
    boolean book(Long itemId, LocalDate date, int quantity) {
        return jdbc.sql("""
                insert into daily_stock as s (item_id, stock_date, booked)
                values (:itemId, :date, :quantity)
                on conflict (item_id, stock_date) do update
                set booked = s.booked + excluded.booked, updated_at = now()
                where s.daily_limit is null or s.booked + excluded.booked <= s.daily_limit
                """).param("itemId", itemId).param("date", date).param("quantity", quantity).update() == 1;
    }

    /** Returns false and changes nothing when more units are already booked. */
    boolean setLimit(Long itemId, LocalDate date, int limit) {
        return jdbc.sql("""
                insert into daily_stock as s (item_id, stock_date, daily_limit)
                values (:itemId, :date, :limit)
                on conflict (item_id, stock_date) do update
                set daily_limit = excluded.daily_limit, updated_at = now()
                where s.booked <= excluded.daily_limit
                """).param("itemId", itemId).param("date", date).param("limit", limit).update() == 1;
    }

    void removeLimit(Long itemId, LocalDate date) {
        jdbc.sql("""
                update daily_stock set daily_limit = null, updated_at = now()
                where item_id = :itemId and stock_date = :date
                """).param("itemId", itemId).param("date", date).update();
    }

    StockResponse find(Long itemId, LocalDate date) {
        return jdbc.sql(STOCK + "where i.id = :itemId")
                .param("itemId", itemId).param("date", date).query(StockResponse.class).single();
    }

    List<StockResponse> findByTemple(Long templeId, LocalDate date) {
        return jdbc.sql(STOCK + "where i.temple_id = :templeId order by i.id")
                .param("templeId", templeId).param("date", date).query(StockResponse.class).list();
    }
}
