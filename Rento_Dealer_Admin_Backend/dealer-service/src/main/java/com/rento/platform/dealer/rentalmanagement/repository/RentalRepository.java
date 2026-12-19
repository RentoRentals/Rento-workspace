package com.rento.platform.dealer.rentalmanagement.repository;

import com.rento.platform.dealer.rentalmanagement.controller.RentalProvisionInput;
import com.rento.platform.dealer.rentalmanagement.controller.RentalResponse;
import com.rento.platform.foundation.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class RentalRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public RentalRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public RentalResponse provision(RentalResponse candidate, RentalProvisionInput input, String actor,
            String key, String hash, Instant now) {
        int inserted = jdbc.update("""
                INSERT INTO rental (id, booking_id, dealer_id, bike_id, status, fulfilment_mode,
                    scheduled_start_at, scheduled_end_at, provisioned_by_subject, provision_request_sha256,
                    version, created_at, updated_at)
                VALUES (:id, :booking, :dealer, :bike, 'SCHEDULED', :mode, :start, :end, :actor, :hash, 0, :now, :now)
                ON CONFLICT DO NOTHING
                """, new MapSqlParameterSource().addValue("id", candidate.id()).addValue("booking", input.bookingId())
                .addValue("dealer", input.dealerId()).addValue("bike", input.bikeId()).addValue("mode", input.fulfilmentMode())
                .addValue("start", Timestamp.from(input.scheduledStartAt())).addValue("end", Timestamp.from(input.scheduledEndAt()))
                .addValue("actor", actor).addValue("hash", hash).addValue("now", Timestamp.from(now)));
        RentalResponse rental = findByBookingId(input.bookingId()).orElseThrow();
        if (inserted == 0) {
            String existingHash = jdbc.queryForObject("SELECT provision_request_sha256 FROM rental WHERE id = :id",
                    Map.of("id", rental.id()), String.class);
            if (!hash.equals(existingHash)) throw conflict("BOOKING_ALREADY_PROVISIONED", "The booking already has a different rental record.");
        }
        int claimed = jdbc.update("""
                INSERT INTO rental_provision_idempotency (actor_subject, idempotency_key, request_sha256, rental_id, created_at)
                VALUES (:actor, :key, :hash, :rental, :now) ON CONFLICT DO NOTHING
                """, Map.of("actor", actor, "key", key, "hash", hash, "rental", rental.id(), "now", Timestamp.from(now)));
        if (claimed == 0) {
            List<ProvisionKey> keys = jdbc.query("""
                    SELECT request_sha256, rental_id FROM rental_provision_idempotency
                    WHERE actor_subject = :actor AND idempotency_key = :key
                    """, Map.of("actor", actor, "key", key),
                    (rs, row) -> new ProvisionKey(rs.getString(1), rs.getObject(2, UUID.class)));
            ProvisionKey prior = keys.stream().findFirst().orElseThrow();
            if (!prior.requestHash().equals(hash) || !prior.rentalId().equals(rental.id())) {
                throw conflict("IDEMPOTENCY_KEY_REUSED", "The idempotency key was already used with a different request.");
            }
        }
        return rental;
    }

    public Optional<RentalResponse> findById(UUID id, UUID dealerId) {
        List<RentalResponse> rows = jdbc.query("SELECT * FROM rental WHERE id = :id AND dealer_id = :dealer",
                Map.of("id", id, "dealer", dealerId), this::map);
        return rows.stream().findFirst();
    }

    public RentalResponse findForUpdate(UUID id, UUID dealerId) {
        List<RentalResponse> rows = jdbc.query("SELECT * FROM rental WHERE id = :id AND dealer_id = :dealer FOR UPDATE",
                Map.of("id", id, "dealer", dealerId), this::map);
        return rows.stream().findFirst().orElseThrow(this::notFound);
    }

    public RentalResponse transition(RentalResponse current, UUID dealerId, String actor, String operation,
            String key, String hash, Instant now) {
        List<OperationKey> keys = jdbc.query("""
                SELECT request_sha256 FROM rental_operation_idempotency
                WHERE rental_id = :rental AND operation = :operation AND actor_subject = :actor AND idempotency_key = :key
                """, Map.of("rental", current.id(), "operation", operation, "actor", actor, "key", key),
                (rs, row) -> new OperationKey(rs.getString(1)));
        if (!keys.isEmpty()) {
            if (!keys.getFirst().requestHash().equals(hash)) throw conflict("IDEMPOTENCY_KEY_REUSED", "The idempotency key was reused with a different event.");
            return current;
        }
        String expected;
        String set;
        if ("handover".equals(operation)) {
            if (!"SCHEDULED".equals(current.status()) && !"HANDOVER_PENDING".equals(current.status())) {
                throw conflict("RENTAL_STATE_CONFLICT", "Only a scheduled rental can start.");
            }
            expected = "('SCHEDULED','HANDOVER_PENDING')";
            set = "status = 'ACTIVE', actual_start_at = :now, started_by_subject = :actor";
        } else {
            if (!"ACTIVE".equals(current.status()) && !"RETURN_PENDING_CONFIRMATION".equals(current.status())) {
                throw conflict("RENTAL_STATE_CONFLICT", "Only an active rental can have its return confirmed.");
            }
            expected = "('ACTIVE','RETURN_PENDING_CONFIRMATION')";
            set = "status = 'COMPLETED', return_confirmed_at = :now, return_confirmed_by_subject = :actor";
        }
        MapSqlParameterSource update = new MapSqlParameterSource().addValue("now", Timestamp.from(now))
                .addValue("actor", actor).addValue("id", current.id()).addValue("dealer", dealerId);
        jdbc.update("UPDATE rental SET " + set + ", version = version + 1, updated_at = :now "
                + "WHERE id = :id AND dealer_id = :dealer AND status IN " + expected, update);
        jdbc.update("""
                INSERT INTO rental_operation_idempotency (rental_id, operation, actor_subject, idempotency_key, request_sha256, created_at)
                VALUES (:rental, :operation, :actor, :key, :hash, :now)
                """, new MapSqlParameterSource().addValue("rental", current.id()).addValue("operation", operation)
                .addValue("actor", actor).addValue("key", key).addValue("hash", hash).addValue("now", Timestamp.from(now)));
        return findById(current.id(), dealerId).orElseThrow(this::notFound);
    }

    public PageData list(UUID dealerId, String status, int page, int size) {
        String filter = status == null ? "" : " AND status = :status";
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("dealer", dealerId);
        if (status != null) params.addValue("status", status);
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM rental WHERE dealer_id = :dealer" + filter, params, Long.class);
        params.addValue("limit", size).addValue("offset", (long) page * size);
        List<RentalResponse> rows = jdbc.query("SELECT * FROM rental WHERE dealer_id = :dealer" + filter
                + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset", params, this::map);
        long total = count == null ? 0 : count;
        return new PageData(rows, total, total == 0 ? 0 : (int) Math.ceil((double) total / size));
    }

    private Optional<RentalResponse> findByBookingId(UUID bookingId) {
        List<RentalResponse> rows = jdbc.query("SELECT * FROM rental WHERE booking_id = :booking",
                Map.of("booking", bookingId), this::map);
        return rows.stream().findFirst();
    }

    private RentalResponse map(ResultSet rs, int row) throws SQLException {
        return new RentalResponse(rs.getObject("id", UUID.class), rs.getObject("booking_id", UUID.class),
                rs.getObject("dealer_id", UUID.class), rs.getObject("bike_id", UUID.class), rs.getString("status"),
                rs.getString("fulfilment_mode"), rs.getTimestamp("scheduled_start_at").toInstant(),
                rs.getTimestamp("scheduled_end_at").toInstant(), instant(rs, "actual_start_at"),
                rs.getString("started_by_subject"), instant(rs, "return_confirmed_at"),
                rs.getString("return_confirmed_by_subject"), rs.getInt("version"));
    }

    private Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private ApiException notFound() { return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "The rental was not found."); }
    private ApiException conflict(String code, String detail) { return new ApiException(HttpStatus.CONFLICT, code, detail); }
    private record OperationKey(String requestHash) { }
    private record ProvisionKey(String requestHash, UUID rentalId) { }
    public record PageData(List<RentalResponse> items, long totalItems, int totalPages) { }
}
