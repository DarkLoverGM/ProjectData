package com.yt.backend.repository;

import com.yt.backend.entity.LiveChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface LiveChatMessageRepository extends MongoRepository<LiveChatMessage, String> {

    Optional<LiveChatMessage> findOneById(String id);

    List<LiveChatMessage> findByStreamIdOrderByCreatedAtDesc(String streamId, Pageable pageable);

    void deleteByStreamId(String streamId);

    void deleteOneByIdAndStreamId(String id, String streamId);
}
