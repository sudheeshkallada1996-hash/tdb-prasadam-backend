package com.tdb.prasadam.repository;

import com.tdb.prasadam.dto.response.CollectionReportResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Sums orders per item. Each line keeps the name and price it was sold at. */
@Repository
public class CollectionReportRepository {
    private final JdbcClient jdbc;

    public CollectionReportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Covers orders placed from {@code from} inclusive to {@code to} exclusive. Items come in ID order. */
    public List<CollectionReportResponse.Line> itemTotals(Long templeId, Instant from, Instant to) {
        return jdbc.sql("""
                select l.item_id, (array_agg(l.item_name order by l.id desc))[1] as item_name,
                       sum(l.quantity) as units, sum(l.line_total) as amount
                from order_lines l
                join orders o on o.id = l.order_id
                where o.temple_id = :templeId
                  and o.status <> 'CANCELLED'
                  and o.created_at >= :from and o.created_at < :to
                group by l.item_id
                order by l.item_id
                """)
                .param("templeId", templeId)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query(CollectionReportResponse.Line.class).list();
    }
}
