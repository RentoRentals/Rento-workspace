package com.rento.platform.dealer.notificationmanagement.service;

import tools.jackson.databind.ObjectMapper;
import com.rento.platform.foundation.api.ApiException;
import com.rento.platform.dealer.notificationmanagement.controller.NotificationResponse;
import com.rento.platform.dealer.notificationmanagement.controller.PublishNotificationInput;
import com.rento.platform.dealer.notificationmanagement.repository.NotificationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class NotificationService {
    private final NotificationRepository repository;
    private final ObjectMapper mapper;
    private final Clock clock;
    public NotificationService(NotificationRepository repository,ObjectMapper mapper,Clock notificationClock){
        this.repository=repository;this.mapper=mapper;this.clock=notificationClock;
    }
    @Transactional
    public NotificationResponse publish(String publisher,String key,PublishNotificationInput input){
        validateKey(key);
        return repository.publish(UUID.randomUUID(),input,publisher,key,hash(input),clock.instant());
    }
    @Transactional(readOnly=true)
    public NotificationRepository.PageData list(String recipient,boolean unread,int page,int size){
        return repository.list(recipient,unread,page,size);
    }
    @Transactional
    public void markRead(String recipient,UUID id){
        if(!repository.markRead(recipient,id,clock.instant()))throw new ApiException(HttpStatus.NOT_FOUND,"NOT_FOUND","The notification was not found.");
    }
    private void validateKey(String key){if(key==null||key.length()<8||key.length()>128)throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_IDEMPOTENCY_KEY","Idempotency-Key must be 8 to 128 characters.");}
    private String hash(Object input){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(input)));}
        catch(NoSuchAlgorithmException error){throw new IllegalStateException("Notification event could not be fingerprinted.",error);}}
}
