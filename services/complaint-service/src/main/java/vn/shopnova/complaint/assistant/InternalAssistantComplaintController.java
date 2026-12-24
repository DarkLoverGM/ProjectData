package vn.shopnova.complaint.assistant;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.complaint.Complaint;
import vn.shopnova.complaint.ComplaintRepository;

/**
 * API nội bộ cho assistant-service (CONTRACTS.md §3 — complaint / assistant). Chỉ dữ liệu bảng
 * {@code complaint}: trả {@code orderId}, assistant tự đổi sang mã đơn (order-service).
 */
@RestController
@RequestMapping("/internal/assistant/complaints")
public class InternalAssistantComplaintController {

  public record ComplaintBrief(
      String subject, UUID orderId, String status, Instant createdAt, String staffReply, Instant repliedAt) {}

  private final ComplaintRepository complaints;

  public InternalAssistantComplaintController(ComplaintRepository complaints) {
    this.complaints = complaints;
  }

  /** get_my_complaints: 10 khiếu nại mới nhất của user. */
  @GetMapping
  @Transactional(readOnly = true)
  public Map<String, List<ComplaintBrief>> myComplaints(@RequestParam UUID userId) {
    List<ComplaintBrief> items =
        complaints
            .findByUserId(userId, PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt")))
            .getContent()
            .stream()
            .map(
                c ->
                    new ComplaintBrief(
                        c.getSubject(), c.getOrderId(), c.getStatus(), c.getCreatedAt(), c.getStaffReply(),
                        c.getRepliedAt()))
            .toList();
    return Map.of("items", items);
  }
}
