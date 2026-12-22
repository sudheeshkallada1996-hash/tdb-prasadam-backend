package com.tdb.prasadam.repository;

import com.tdb.prasadam.dto.response.StockResponse;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Checks and changes each balance in one conditional statement, under one row lock.
 * Reading the balance first and writing it later would oversell.
 */
@Repository
public class DailyStockRepository {
    private static final String STOCK = """
            select item_id, item_name, item_active, date, daily_limit, booked,
                   case when daily_limit is not null then greatest(daily_limit - booked, 0) end as available
            from (select i.temple_id, i.id as item_id, i.name as item_name, i.active as item_active,
                         cast(:date as date) as date, coalesce(s.daily_limit, i.daily_limit) as daily_limit,
                         coalesce(s.booked, 0) as booked
                  from items i
                  left join daily_stock s on s.item_id = i.id and s.stock_date = :date) stock
            """;

    private static final String FIND_ONE = STOCK + "where item_id = :itemId";
    private static final String FIND_BY_TEMPLE = STOCK + "where temple_id = :templeId order by item_id";
    private static final String ITEM_ID = "itemId";
    private static final String DATE = "date";

    private final JdbcClient jdbc;

    public DailyStockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Returns false and books nothing when the limit would be exceeded.
     * The row is created first so the update can check every order, including the first of the day.
     */
    public boolean book(Long itemId, LocalDate date, int quantity) {
        jdbc.sql("""
                insert into daily_stock (item_id, stock_date) values (:itemId, :date)
                on conflict (item_id, stock_date) do nothing
                """).param(ITEM_ID, itemId).param(DATE, date).update();
        return jdbc.sql("""
                update daily_stock s
                set booked = s.booked + :quantity, updated_at = now()
                from items i
                where i.id = s.item_id and s.item_id = :itemId and s.stock_date = :date
                  and (coalesce(s.daily_limit, i.daily_limit) is null
                       or s.booked + :quantity <= coalesce(s.daily_limit, i.daily_limit))
                """).param(ITEM_ID, itemId).param(DATE, date).param("quantity", quantity).update() == 1;
    }

    /** Gives back units of a cancelled order. Their row already exists because the units were booked on it. */
    public void release(Long itemId, LocalDate date, int quantity) {
        jdbc.sql("""
                update daily_stock set booked = booked - :quantity, updated_at = now()
                where item_id = :itemId and stock_date = :date
                """).param(ITEM_ID, itemId).param(DATE, date).param("quantity", quantity).update();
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
