package com.rento.platform.dealer.notificationmanagement.repository;

import com.rento.platform.foundation.api.ApiException;
import com.rento.platform.dealer.notificationmanagement.controller.NotificationResponse;
import com.rento.platform.dealer.notificationmanagement.controller.PublishNotificationInput;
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
public class NotificationRepository {
    private final NamedParameterJdbcTemplate jdbc;
    public NotificationRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public NotificationResponse publish(UUID candidate, PublishNotificationInput input, String publisher,
            String key, String hash, Instant now) {
        int created = jdbc.update("""
                INSERT INTO notification_inbox (id,event_id,recipient_subject,title,body,related_entity_type,
                    related_entity_id,created_at,read_at,publisher_subject,payload_sha256)
                VALUES (:id,:event,:recipient,:title,:body,:entityType,:entityId,:now,NULL,:publisher,:hash)
                ON CONFLICT DO NOTHING
                """, new MapSqlParameterSource().addValue("id",candidate).addValue("event",input.eventId())
                .addValue("recipient",input.recipientSubject()).addValue("title",input.title()).addValue("body",input.body())
                .addValue("entityType",input.relatedEntityType()).addValue("entityId",input.relatedEntityId())
                .addValue("now",Timestamp.from(now)).addValue("publisher",publisher).addValue("hash",hash));
        NotificationResponse notification = findByEvent(input.eventId(),input.recipientSubject()).orElseThrow();
        List<String> hashes = jdbc.query("SELECT payload_sha256 FROM notification_inbox WHERE id=:id",Map.of("id",notification.id()),(rs,row)->rs.getString(1));
        if (!hashes.getFirst().equals(hash)) throw conflict("NOTIFICATION_EVENT_CONFLICT","The event was already published with a different payload.");
        if (created == 1) jdbc.update("INSERT INTO notification_delivery_attempt(id,notification_id,channel,status,attempted_at) VALUES(:id,:notification,'IN_APP','DELIVERED',:now)",
                Map.of("id",UUID.randomUUID(),"notification",notification.id(),"now",Timestamp.from(now)));
        int claimed = jdbc.update("""
                INSERT INTO notification_idempotency_record(actor_subject,idempotency_key,request_sha256,notification_id,created_at)
                VALUES(:actor,:key,:hash,:id,:now) ON CONFLICT DO NOTHING
                """,Map.of("actor",publisher,"key",key,"hash",hash,"id",notification.id(),"now",Timestamp.from(now)));
        if (claimed == 0) {
            List<Idem> prior = jdbc.query("SELECT request_sha256,notification_id FROM notification_idempotency_record WHERE actor_subject=:actor AND idempotency_key=:key",
                    Map.of("actor",publisher,"key",key),(rs,row)->new Idem(rs.getString(1),rs.getObject(2,UUID.class)));
            if (!prior.getFirst().hash().equals(hash)||!prior.getFirst().id().equals(notification.id())) throw conflict("IDEMPOTENCY_KEY_REUSED","The idempotency key was reused with a different notification.");
        }
        return notification;
    }

    public PageData list(String recipient, boolean unreadOnly, int page, int size) {
        String unread = unreadOnly ? " AND read_at IS NULL" : "";
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("recipient",recipient);
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM notification_inbox WHERE recipient_subject=:recipient"+unread,params,Long.class);
        params.addValue("limit",size).addValue("offset",(long)page*size);
        List<NotificationResponse> rows = jdbc.query("SELECT * FROM notification_inbox WHERE recipient_subject=:recipient"+unread
                +" ORDER BY created_at DESC,id DESC LIMIT :limit OFFSET :offset",params,this::map);
        long total=count==null?0:count;
        return new PageData(rows,total,total==0?0:(int)Math.ceil((double)total/size));
    }

    public boolean markRead(String recipient, UUID id, Instant now) {
        return jdbc.update("UPDATE notification_inbox SET read_at=COALESCE(read_at,:now) WHERE id=:id AND recipient_subject=:recipient",
                Map.of("id",id,"recipient",recipient,"now",Timestamp.from(now)))==1;
    }

    private Optional<NotificationResponse> findByEvent(UUID event,String recipient) {
        List<NotificationResponse> rows=jdbc.query("SELECT * FROM notification_inbox WHERE event_id=:event AND recipient_subject=:recipient",
                Map.of("event",event,"recipient",recipient),this::map);
        return rows.stream().findFirst();
    }
    private NotificationResponse map(ResultSet rs,int row)throws SQLException {
        Timestamp read=rs.getTimestamp("read_at");
        return new NotificationResponse(rs.getObject("id",UUID.class),rs.getString("title"),rs.getString("body"),
                rs.getString("related_entity_type"),rs.getObject("related_entity_id",UUID.class),
                rs.getTimestamp("created_at").toInstant(),read!=null,List.of(new NotificationResponse.ChannelStatus("IN_APP","DELIVERED")));
    }
    private ApiException conflict(String code,String message){return new ApiException(HttpStatus.CONFLICT,code,message);}
    public record PageData(List<NotificationResponse> items,long totalItems,int totalPages){}
    private record Idem(String hash,UUID id){}
}
