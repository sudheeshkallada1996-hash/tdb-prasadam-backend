package com.tdb.prasadam.repository;

import com.tdb.prasadam.dto.response.StockResponse;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Uses single conditional statements so PostgreSQL checks and changes a row under one lock.
 * Reading the balance first and writing it later would oversell.
 */
@Repository
public class DailyStockRepository {
    private static final String STOCK = """
            select i.id as item_id, i.name as item_name, i.active as item_active, cast(:date as date) as date,
                   s.daily_limit, coalesce(s.booked, 0) as booked, s.daily_limit - s.booked as available
            from items i
            left join daily_stock s on s.item_id = i.id and s.stock_date = :date
            """;

    private static final String FIND_ONE = STOCK + "where i.id = :itemId";
    private static final String FIND_BY_TEMPLE = STOCK + "where i.temple_id = :templeId order by i.id";
    private static final String ITEM_ID = "itemId";
    private static final String DATE = "date";

    private final JdbcClient jdbc;

    public DailyStockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns false and changes nothing when the limit would be exceeded. */
    public boolean book(Long itemId, LocalDate date, int quantity) {
        return jdbc.sql("""
                insert into daily_stock as s (item_id, stock_date, booked)
                values (:itemId, :date, :quantity)
                on conflict (item_id, stock_date) do update
                set booked = s.booked + excluded.booked, updated_at = now()
                where s.daily_limit is null or s.booked + excluded.booked <= s.daily_limit
                """).param(ITEM_ID, itemId).param(DATE, date).param("quantity", quantity).update() == 1;
    }

    /** Returns false and changes nothing when more units are already booked. */
    public boolean setLimit(Long itemId, LocalDate date, int limit) {
        return jdbc.sql("""
                insert into daily_stock as s (item_id, stock_date, daily_limit)
                values (:itemId, :date, :limit)
                on conflict (item_id, stock_date) do update
                set daily_limit = excluded.daily_limit, updated_at = now()
                where s.booked <= excluded.daily_limit
                """).param(ITEM_ID, itemId).param(DATE, date).param("limit", limit).update() == 1;
    }

    public void removeLimit(Long itemId, LocalDate date) {
        jdbc.sql("""
                update daily_stock set daily_limit = null, updated_at = now()
                where item_id = :itemId and stock_date = :date
                """).param(ITEM_ID, itemId).param(DATE, date).update();
    }

    public StockResponse find(Long itemId, LocalDate date) {
        return jdbc.sql(FIND_ONE)
                .param(ITEM_ID, itemId).param(DATE, date).query(StockResponse.class).single();
    }

    public List<StockResponse> findByTemple(Long templeId, LocalDate date) {
        return jdbc.sql(FIND_BY_TEMPLE)
                .param("templeId", templeId).param(DATE, date).query(StockResponse.class).list();
    }
}
