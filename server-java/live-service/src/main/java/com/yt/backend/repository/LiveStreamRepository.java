package com.yt.backend.repository;

import com.yt.backend.entity.LiveStream;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface LiveStreamRepository extends MongoRepository<LiveStream, String> {

    Optional<LiveStream> findOneById(String id);

    List<LiveStream> findByStatusOrderByViewerCountDescStartedAtDesc(String status);

    List<LiveStream> findAllByOrderByCreatedAtDesc();

    List<LiveStream> findByHostIdOrderByCreatedAtDesc(String hostId);

    List<LiveStream> findByHostIdAndStatus(String hostId, String status);

    long countByStatus(String status);
}
