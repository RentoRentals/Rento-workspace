package com.rento.platform.dealer.paymentssettlement.repository;

import com.rento.platform.foundation.api.ApiException;
import com.rento.platform.dealer.paymentssettlement.controller.CreateObligationInput;
import com.rento.platform.dealer.paymentssettlement.controller.OfflinePaymentInput;
import com.rento.platform.dealer.paymentssettlement.controller.PaymentResponses;
import com.rento.platform.dealer.paymentssettlement.controller.ReconciliationInput;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class PaymentRepository {
    private final NamedParameterJdbcTemplate jdbc;
    public PaymentRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public ObligationView createObligation(UUID id, CreateObligationInput input, BigDecimal amount,
            String actor, String key, String hash, Instant now) {
        jdbc.update("""
                INSERT INTO payment_obligation (id, booking_id, rental_id, dealer_id, component_type, amount,
                    currency, paid_amount, claimed_amount, status, created_by_subject, created_at, updated_at, request_sha256)
                VALUES (:id, :booking, :rental, :dealer, :component, :amount, :currency, 0, 0, 'DUE', :actor, :now, :now, :hash)
                ON CONFLICT DO NOTHING
                """, new MapSqlParameterSource().addValue("id", id).addValue("booking", input.bookingId())
                .addValue("rental", input.rentalId()).addValue("dealer", input.dealerId())
                .addValue("component", input.component()).addValue("amount", amount)
                .addValue("currency", input.currency()).addValue("actor", actor).addValue("now", Timestamp.from(now))
                .addValue("hash", hash));
        Obligation obligation = findObligationByBooking(input.bookingId(), input.component()).orElseThrow();
        if (!obligation.requestHash().equals(hash)) {
            throw conflict("OBLIGATION_ALREADY_EXISTS", "A different obligation already exists for this booking component.");
        }
        int claimed = addIdempotency(actor, "create-obligation", key, hash, obligation.id(), now);
        if (claimed == 0) verifyPriorIdempotency(actor, "create-obligation", key, hash, obligation.id());
        return new ObligationView(obligation.id(), obligation.status());
    }

    public PaymentResponses.Transaction recordOffline(UUID obligationId, UUID dealerId, String actor, String key,
            OfflinePaymentInput input, BigDecimal amount, String hash, Instant now) {
        Obligation obligation = findObligationForUpdate(obligationId, dealerId).orElseThrow(this::notFound);
        Optional<UUID> prior = findIdempotency(actor, "offline-record", key, hash);
        if (prior.isPresent()) return findTransaction(prior.get(), dealerId).orElseThrow(this::notFound);
        if (!obligation.currency().equals(input.currency())) throw conflict("PAYMENT_CURRENCY_MISMATCH", "Payment currency does not match the obligation.");
        if ("PAID".equals(obligation.status()) || obligation.claimedAmount().add(amount).compareTo(obligation.amount()) > 0) {
            throw conflict("OBLIGATION_AMOUNT_EXCEEDED", "Recorded claims cannot exceed the outstanding obligation amount.");
        }
        UUID transactionId = UUID.randomUUID();
        jdbc.update("UPDATE payment_obligation SET claimed_amount = claimed_amount + :amount, updated_at = :now WHERE id = :id",
                Map.of("amount", amount, "now", Timestamp.from(now), "id", obligationId));
        jdbc.update("""
                INSERT INTO payment_transaction (id, obligation_id, amount, currency, mode, offline_method, status,
                    external_reference, recorded_by_subject, recorded_at, version)
                VALUES (:id, :obligation, :amount, :currency, 'OFFLINE', :method, 'RECORDED_UNVERIFIED',
                    :externalReference, :actor, :now, 0)
                """, new MapSqlParameterSource().addValue("id", transactionId).addValue("obligation", obligationId)
                .addValue("amount", amount).addValue("currency", input.currency()).addValue("method", input.mode())
                .addValue("externalReference", input.externalReference()).addValue("actor", actor).addValue("now", Timestamp.from(now)));
        if (addIdempotency(actor, "offline-record", key, hash, transactionId, now) == 0) {
            verifyPriorIdempotency(actor, "offline-record", key, hash, transactionId);
        }
        return findTransaction(transactionId, dealerId).orElseThrow();
    }

    public PaymentResponses.Transaction reconcile(UUID transactionId, String actor, String key, String hash,
            ReconciliationInput input, Instant now) {
        TransactionRef ref = findTransactionRef(transactionId).orElseThrow(this::notFound);
        Obligation obligation = findObligationForUpdate(ref.obligationId(), null).orElseThrow(this::notFound);
        PaymentResponses.Transaction current = findTransaction(transactionId, null).orElseThrow(this::notFound);
        Optional<UUID> prior = findIdempotency(actor, "reconcile", key, hash);
        if (prior.isPresent()) {
            if (!prior.get().equals(transactionId)) throw conflict("IDEMPOTENCY_KEY_REUSED", "The key was used for another transaction.");
            return current;
        }
        if (!"RECORDED_UNVERIFIED".equals(current.status())) throw conflict("PAYMENT_STATE_CONFLICT", "Only an unverified offline claim can be reconciled.");
        boolean verify = "VERIFY".equals(input.decision());
        BigDecimal transactionAmount = new BigDecimal(current.amount().amount());
        if (verify && obligation.paidAmount().add(transactionAmount).compareTo(obligation.amount()) > 0) {
            throw conflict("OBLIGATION_AMOUNT_EXCEEDED", "Verified payments would exceed the obligation amount.");
        }
        if (verify) {
            BigDecimal paid = obligation.paidAmount().add(transactionAmount);
            String status = paid.compareTo(obligation.amount()) == 0 ? "PAID" : "PARTIALLY_PAID";
            jdbc.update("UPDATE payment_obligation SET paid_amount = :paid, status = :status, updated_at = :now WHERE id = :id",
                    Map.of("paid", paid, "status", status, "now", Timestamp.from(now), "id", obligation.id()));
        } else {
            jdbc.update("UPDATE payment_obligation SET claimed_amount = claimed_amount - :amount, updated_at = :now WHERE id = :id",
                    Map.of("amount", transactionAmount, "now", Timestamp.from(now), "id", obligation.id()));
        }
        jdbc.update("""
                UPDATE payment_transaction SET status = :status, confirmed_at = :confirmedAt,
                    reconciled_by_subject = :actor, reconciliation_reason = :reason,
                    evidence_reference = :evidence, version = version + 1
                WHERE id = :id AND status = 'RECORDED_UNVERIFIED'
                """, new MapSqlParameterSource().addValue("status", verify ? "SUCCEEDED" : "FAILED")
                .addValue("confirmedAt", verify ? Timestamp.from(now) : null).addValue("actor", actor)
                .addValue("reason", input.reason()).addValue("evidence", input.evidenceReference()).addValue("id", transactionId));
        if (addIdempotency(actor, "reconcile", key, hash, transactionId, now) == 0) {
            verifyPriorIdempotency(actor, "reconcile", key, hash, transactionId);
        }
        return findTransaction(transactionId, null).orElseThrow();
    }

    public PaymentResponses.Summary summary(UUID dealerId, UUID bookingId) {
        List<PaymentResponses.ObligationSummary> rows = jdbc.query("""
                SELECT o.id, o.component_type, o.amount, o.currency, o.paid_amount, o.status
                FROM payment_obligation o WHERE o.dealer_id = :dealer AND o.booking_id = :booking
                ORDER BY o.component_type
                """, Map.of("dealer", dealerId, "booking", bookingId), (rs, row) ->
                new PaymentResponses.ObligationSummary(rs.getObject("id", UUID.class), rs.getString("component_type"),
                        new PaymentResponses.Money(rs.getBigDecimal("amount").toPlainString(), rs.getString("currency").trim()),
                        new PaymentResponses.Money(rs.getBigDecimal("paid_amount").toPlainString(), rs.getString("currency").trim()),
                        rs.getString("status")));
        return new PaymentResponses.Summary(bookingId, rows, "NOT_CONFIGURED");
    }

    public PageData list(UUID dealerId, UUID bookingId, String status, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE o.dealer_id = :dealer");
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("dealer", dealerId);
        if (bookingId != null) { where.append(" AND o.booking_id = :booking"); params.addValue("booking", bookingId); }
        if (status != null) { where.append(" AND t.status = :status"); params.addValue("status", status); }
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM payment_transaction t JOIN payment_obligation o ON o.id=t.obligation_id" + where, params, Long.class);
        params.addValue("limit", size).addValue("offset", (long) page * size);
        List<PaymentResponses.Transaction> items = jdbc.query("SELECT t.id FROM payment_transaction t JOIN payment_obligation o ON o.id=t.obligation_id"
                        + where + " ORDER BY t.recorded_at DESC, t.id DESC LIMIT :limit OFFSET :offset", params,
                (rs, row) -> findTransaction(rs.getObject(1, UUID.class), dealerId).orElseThrow());
        long total = count == null ? 0 : count;
        return new PageData(items, total, total == 0 ? 0 : (int)Math.ceil((double)total/size));
    }

    public Optional<PaymentResponses.Transaction> findTransaction(UUID id, UUID dealerId) {
        String scope = dealerId == null ? "" : " AND o.dealer_id = :dealer";
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("id", id);
        if (dealerId != null) params.addValue("dealer", dealerId);
        List<PaymentResponses.Transaction> rows = jdbc.query("""
                SELECT t.*, o.booking_id FROM payment_transaction t JOIN payment_obligation o ON o.id=t.obligation_id
                WHERE t.id = :id
                """ + scope, params, this::mapTransaction);
        return rows.stream().findFirst();
    }

    private Optional<Obligation> findObligationForUpdate(UUID id, UUID dealerId) {
        String scope = dealerId == null ? "" : " AND dealer_id = :dealer";
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("id", id);
        if (dealerId != null) params.addValue("dealer", dealerId);
        List<Obligation> rows = jdbc.query("SELECT * FROM payment_obligation WHERE id=:id" + scope + " FOR UPDATE", params, this::mapObligation);
        return rows.stream().findFirst();
    }

    private Optional<Obligation> findObligationByBooking(UUID bookingId, String component) {
        List<Obligation> rows = jdbc.query("SELECT * FROM payment_obligation WHERE booking_id=:booking AND component_type=:component",
                Map.of("booking", bookingId, "component", component), this::mapObligation);
        return rows.stream().findFirst();
    }

    private Optional<TransactionRef> findTransactionRef(UUID id) {
        List<TransactionRef> rows = jdbc.query("SELECT obligation_id FROM payment_transaction WHERE id=:id FOR UPDATE",
                Map.of("id", id), (rs, row) -> new TransactionRef(rs.getObject(1, UUID.class)));
        return rows.stream().findFirst();
    }

    private Optional<UUID> findIdempotency(String actor, String op, String key, String hash) {
        List<Idem> rows = jdbc.query("SELECT request_sha256,resource_id FROM payment_idempotency_record WHERE actor_subject=:actor AND operation=:op AND idempotency_key=:key",
                Map.of("actor", actor, "op", op, "key", key), (rs, row) -> new Idem(rs.getString(1), rs.getObject(2, UUID.class)));
        if (rows.isEmpty()) return Optional.empty();
        if (!rows.getFirst().hash().equals(hash)) throw conflict("IDEMPOTENCY_KEY_REUSED", "The idempotency key was reused with a different request.");
        return Optional.of(rows.getFirst().resourceId());
    }

    private int addIdempotency(String actor, String op, String key, String hash, UUID resourceId, Instant now) {
        return jdbc.update("INSERT INTO payment_idempotency_record(actor_subject,operation,idempotency_key,request_sha256,resource_id,created_at) VALUES(:actor,:op,:key,:hash,:id,:now) ON CONFLICT DO NOTHING",
                Map.of("actor", actor, "op", op, "key", key, "hash", hash, "id", resourceId, "now", Timestamp.from(now)));
    }

    private void verifyPriorIdempotency(String actor, String op, String key, String hash, UUID resource) {
        UUID prior = findIdempotency(actor, op, key, hash).orElseThrow();
        if (!prior.equals(resource)) throw conflict("IDEMPOTENCY_KEY_REUSED", "The idempotency key was already used for another operation.");
    }

    private Obligation mapObligation(ResultSet rs, int row) throws SQLException {
        return new Obligation(rs.getObject("id", UUID.class), rs.getBigDecimal("amount"), rs.getString("currency").trim(),
                rs.getBigDecimal("paid_amount"), rs.getBigDecimal("claimed_amount"), rs.getString("status"), rs.getString("request_sha256"));
    }

    private PaymentResponses.Transaction mapTransaction(ResultSet rs, int row) throws SQLException {
        return new PaymentResponses.Transaction(rs.getObject("id", UUID.class), rs.getObject("obligation_id", UUID.class),
                rs.getObject("booking_id", UUID.class), new PaymentResponses.Money(rs.getBigDecimal("amount").toPlainString(), rs.getString("currency").trim()),
                rs.getString("mode"), rs.getString("status"), rs.getString("external_reference"), rs.getString("recorded_by_subject"),
                rs.getTimestamp("recorded_at").toInstant(), instant(rs, "confirmed_at"), null, rs.getString("offline_method"));
    }

    private Instant instant(ResultSet rs, String column) throws SQLException { Timestamp t=rs.getTimestamp(column); return t==null?null:t.toInstant(); }
    private ApiException notFound() { return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "The payment resource was not found."); }
    private ApiException conflict(String code, String detail) { return new ApiException(HttpStatus.CONFLICT, code, detail); }
    private record Obligation(UUID id, BigDecimal amount, String currency, BigDecimal paidAmount, BigDecimal claimedAmount, String status, String requestHash) { }
    private record Idem(String hash, UUID resourceId) { }
    private record TransactionRef(UUID obligationId) { }
    public record PageData(List<PaymentResponses.Transaction> items,long totalItems,int totalPages) { }
    public record ObligationView(UUID id, String status) { }
}
