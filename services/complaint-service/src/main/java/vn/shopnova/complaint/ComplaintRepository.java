package vn.shopnova.complaint;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComplaintRepository extends JpaRepository<Complaint, UUID> {
  Page<Complaint> findByUserId(UUID userId, Pageable pageable);

  Page<Complaint> findByUserIdAndStatus(UUID userId, String status, Pageable pageable);

  Page<Complaint> findByStatus(String status, Pageable pageable);
}
