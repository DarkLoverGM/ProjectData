package vn.shopnova.complaint;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.RealtimePublisher;
import vn.shopnova.common.web.PageQuery;
import vn.shopnova.common.web.Paginated;
import vn.shopnova.complaint.client.AuthClient;
import vn.shopnova.complaint.client.Lookups;
import vn.shopnova.complaint.client.OrderClient;
import vn.shopnova.complaint.common.UserViews;
import vn.shopnova.complaint.ComplaintDtos.CreateComplaintRequest;
import vn.shopnova.complaint.ComplaintDtos.ReplyComplaintRequest;

@Service
public class ComplaintService {

  private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt");

  private final ComplaintRepository complaints;
  private final AuthClient auth;
  private final OrderClient orders;
  private final RealtimePublisher realtime;

  public ComplaintService(
      ComplaintRepository complaints,
      AuthClient auth,
      OrderClient orders,
      RealtimePublisher realtime) {
    this.complaints = complaints;
    this.auth = auth;
    this.orders = orders;
    this.realtime = realtime;
  }

  public ComplaintView create(UUID userId, CreateComplaintRequest dto) {
    JsonNode order = null;
    if (dto.orderId() != null) {
      order =
          orders.order(dto.orderId()).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn hàng"));
    }

    Complaint c = new Complaint();
    c.setUserId(userId);
    c.setOrderId(dto.orderId());
    c.setSubject(dto.subject().trim());
    c.setContent(dto.content().trim());
    c.setEvidenceUrls(dto.evidenceUrls() == null ? new ArrayList<>() : new ArrayList<>(dto.evidenceUrls()));
    c.setStatus(ComplaintStatus.OPEN);
    Complaint saved = complaints.saveAndFlush(c);

    ComplaintView full = enrich(List.of(saved), order == null ? Map.of() : Map.of(dto.orderId(), order)).getFirst();
    realtime.toAdmins("complaint:new", full);
    return full;
  }

  public Paginated<ComplaintView> findMine(UUID userId, String status, PageQuery q) {
    Page<Complaint> page =
        status == null
            ? complaints.findByUserId(userId, q.pageable(NEWEST_FIRST))
            : complaints.findByUserIdAndStatus(userId, status, q.pageable(NEWEST_FIRST));
    return Paginated.of(enrich(page.getContent(), Map.of()), page.getTotalElements(), q);
  }

  public Paginated<ComplaintView> findAll(String status, PageQuery q) {
    Page<Complaint> page =
        status == null
            ? complaints.findAll(q.pageable(NEWEST_FIRST))
            : complaints.findByStatus(status, q.pageable(NEWEST_FIRST));
    return Paginated.of(enrich(page.getContent(), Map.of()), page.getTotalElements(), q);
  }

  public ComplaintView reply(UUID staffId, UUID complaintId, ReplyComplaintRequest dto) {
    Complaint existing =
        complaints
            .findById(complaintId)
            .orElseThrow(() -> ApiException.notFound("Không tìm thấy khiếu nại"));

    existing.setHandledById(staffId);
    existing.setStaffReply(dto.staffReply().trim());
    existing.setStatus(dto.status() != null ? dto.status() : ComplaintStatus.RESOLVED);
    existing.setRepliedAt(Instant.now());
    Complaint saved = complaints.saveAndFlush(existing);

    ComplaintView full = enrich(List.of(saved), Map.of()).getFirst();
    realtime.toAdmins("complaint:replied", full);
    realtime.toUser(saved.getUserId().toString(), "complaint:replied", full);
    return full;
  }

  /**
   * Gắn user / handledBy (1 lần gọi lô auth) và order (song song theo id khác nhau — order-service chưa có
   * API lô). Chỉ là dữ liệu hiển thị: service nào lỗi thì field tương ứng để null, response vẫn trả về
   * (kể cả sau khi tạo/trả lời khiếu nại — thao tác ghi đã thành công).
   */
  List<ComplaintView> enrich(List<Complaint> list, Map<UUID, JsonNode> knownOrders) {
    if (list.isEmpty()) return List.of();
    List<UUID> userIds = new ArrayList<>();
    List<UUID> orderIds = new ArrayList<>();
    for (Complaint c : list) {
      userIds.add(c.getUserId());
      if (c.getHandledById() != null) userIds.add(c.getHandledById());
      if (c.getOrderId() != null && !knownOrders.containsKey(c.getOrderId())) orderIds.add(c.getOrderId());
    }
    Map<UUID, JsonNode> users = Lookups.soft("user của khiếu nại", () -> auth.usersByIds(userIds));
    Map<UUID, JsonNode> orderMap = new java.util.HashMap<>(knownOrders);
    orderMap.putAll(orders.ordersByIdsSoft(orderIds));

    List<ComplaintView> out = new ArrayList<>(list.size());
    for (Complaint c : list) {
      JsonNode order = c.getOrderId() == null ? null : UserViews.orderColumns(orderMap.get(c.getOrderId()));
      JsonNode user = UserViews.publicUser(users.get(c.getUserId()), true);
      JsonNode handledBy =
          c.getHandledById() == null ? null : UserViews.publicUser(users.get(c.getHandledById()), false);
      out.add(ComplaintView.of(c, order, user, handledBy));
    }
    return out;
  }
}
