package com.tdb.prasadam.repository;

import com.tdb.prasadam.dto.request.OrderSearchRequest;
import com.tdb.prasadam.dto.response.OrderSummaryResponse;
import com.tdb.prasadam.util.PhoneNumbers;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adds only the filters in use. A fixed "phone is null or phone = ..." query can make PostgreSQL
 * settle on a plan that ignores the index.
 */
class OrderSearchRepositoryImpl implements OrderSearchRepository {
    private final JdbcClient jdbc;

    OrderSearchRepositoryImpl(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<OrderSummaryResponse> search(Long templeId, OrderSearchRequest request) {
        var sql = new StringBuilder("""
                select o.id, o.devotee_name, o.phone, o.collection_date, c.code as counter_code,
                       o.status, o.total, o.created_at as placed_at
                from orders o
                join counters c on c.id = o.counter_id
                where o.temple_id = :templeId
                """);
        Map<String, Object> params = new HashMap<>();
        params.put("templeId", templeId);
        if (request.phone() != null) {
            sql.append(" and o.phone = :phone");
            params.put("phone", PhoneNumbers.normalise(request.phone()));
        }
        if (request.collectionDate() != null) {
            sql.append(" and o.collection_date = :collectionDate");
            params.put("collectionDate", request.collectionDate());
        }
        if (request.status() != null) {
            sql.append(" and o.status = :status");
            params.put("status", request.status().name());
        }
        if (request.beforeId() != null) {
            sql.append(" and o.id < :beforeId");
            params.put("beforeId", request.beforeId());
        }
        sql.append(" order by o.id desc limit :limit offset :offset");
        params.put("limit", request.size() + 1);
        params.put("offset", request.page() == null ? 0L : (request.page() - 1L) * request.size());
        return jdbc.sql(sql.toString()).params(params).query(OrderSummaryResponse.class).list();
    }
}
