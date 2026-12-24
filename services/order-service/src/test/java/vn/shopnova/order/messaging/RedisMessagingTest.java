package vn.shopnova.order.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;
import vn.shopnova.order.demo.EmailService;
import vn.shopnova.order.messaging.dto.OrderEmailMessage;
import vn.shopnova.order.messaging.dto.OrderEventMessage;
import vn.shopnova.order.order.OrderEnums.OrderStatus;
import vn.shopnova.order.order.OrderEnums.PaymentStatus;
import vn.shopnova.order.order.OrderView;

/** Lab 04 trên Redis Streams: Producer (XADD), Consumer (xử lý / ACK / dead) — Redis là mock. */
class RedisMessagingTest {

  private final JsonMapper json = JsonMapper.builder().build();
  private StringRedisTemplate redis;
  private StreamOperations<String, Object, Object> streams;
  private EmailService emailService;
  private EmailConsumer consumer;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    redis = mock(StringRedisTemplate.class);
    streams = mock(StreamOperations.class);
    when(redis.opsForStream()).thenReturn(streams);
    when(streams.add(any(MapRecord.class))).thenReturn(RecordId.of("1-0"));
    emailService = mock(EmailService.class);
    consumer = new EmailConsumer(redis, json, emailService, false);
  }

  private static MapRecord<String, Object, Object> record(String stream, String id, Map<Object, Object> fields) {
    return StreamRecords.newRecord().in(stream).withId(RecordId.of(id)).ofMap(fields);
  }

  @Test
  @SuppressWarnings("unchecked")
  void producerGuiStringVaJsonVaoDungStream() {
    EmailProducer producer = new EmailProducer(redis, json);
    assertEquals("1-0", producer.sendMessage("hello"));

    OrderEmailMessage body = new OrderEmailMessage("ORD-1", "An", "an@example.com", new BigDecimal("125000.50"));
    producer.sendJson(body);

    ArgumentCaptor<MapRecord<String, String, String>> sent = ArgumentCaptor.forClass(MapRecord.class);
    verify(streams, times(2)).add(sent.capture());
    MapRecord<String, String, String> s = sent.getAllValues().get(0);
    assertEquals(DemoStreams.EMAIL_STREAM, s.getStream());
    assertEquals("hello", s.getValue().get(DemoStreams.FIELD_MESSAGE));

    MapRecord<String, String, String> j = sent.getAllValues().get(1);
    assertEquals(DemoStreams.EMAIL_JSON_STREAM, j.getStream());
    assertEquals("OrderEmailMessage", j.getValue().get(DemoStreams.FIELD_TYPE));
    String payload = j.getValue().get(DemoStreams.FIELD_PAYLOAD);
    assertTrue(payload.contains("\"orderCode\":\"ORD-1\""), payload);
    // JSON đọc lại được thành record
    assertEquals(body, json.readValue(payload, OrderEmailMessage.class));
    // Giới hạn độ dài stream
    verify(streams).trim(DemoStreams.EMAIL_STREAM, DemoStreams.MAX_LEN, true);
  }

  @Test
  void consumerXuLyStringRoiAck() throws Exception {
    assertTrue(consumer.process(record(DemoStreams.EMAIL_STREAM, "5-0", Map.of("message", "Gửi Email"))));
    verify(emailService).sendEmail("Gửi Email");
    verify(streams).acknowledge(DemoStreams.EMAIL_STREAM, DemoStreams.GROUP, "5-0");
  }

  @Test
  void consumerXuLyJsonHopLe() throws Exception {
    String payload = json.writeValueAsString(new OrderEmailMessage("ORD-9", "Bình", "binh@example.com", BigDecimal.TEN));
    assertTrue(consumer.process(record(DemoStreams.EMAIL_JSON_STREAM, "6-0", Map.of("payload", payload))));
    verify(emailService).sendEmail(org.mockito.ArgumentMatchers.contains("ORD-9"));
    verify(streams).acknowledge(DemoStreams.EMAIL_JSON_STREAM, DemoStreams.GROUP, "6-0");
  }

  @Test
  @SuppressWarnings("unchecked")
  void jsonSaiDuLieuChuyenSangDeadKhongGuiEmail() throws Exception {
    String bad = "{\"orderCode\":\"\",\"customerName\":\"An\",\"email\":\"khong-phai-email\",\"totalAmount\":0}";
    consumer.process(record(DemoStreams.EMAIL_JSON_STREAM, "7-0", Map.of("payload", bad)));
    consumer.process(record(DemoStreams.EMAIL_JSON_STREAM, "8-0", Map.of("payload", "không phải JSON")));

    verify(emailService, never()).sendEmail(anyString());
    ArgumentCaptor<MapRecord<String, String, String>> dead = ArgumentCaptor.forClass(MapRecord.class);
    verify(streams, times(2)).add(dead.capture());
    assertEquals(DemoStreams.EMAIL_JSON_STREAM + ":dead", dead.getValue().getStream());
    assertEquals("8-0", dead.getValue().getValue().get("originalId"));
    assertNotNull(dead.getValue().getValue().get("error"));
    verify(streams).acknowledge(DemoStreams.EMAIL_JSON_STREAM, DemoStreams.GROUP, "7-0");
    verify(streams).acknowledge(DemoStreams.EMAIL_JSON_STREAM, DemoStreams.GROUP, "8-0");
  }

  @Test
  void biNgatKhiDangGuiEmailThiGiuPending() throws Exception {
    doThrow(new InterruptedException()).when(emailService).sendEmail(anyString());
    assertFalse(consumer.process(record(DemoStreams.EMAIL_STREAM, "9-0", Map.of("message", "x"))));
    verify(streams, never()).acknowledge(anyString(), anyString(), any(String[].class));
    Thread.interrupted(); // xóa cờ interrupt của luồng test
  }

  @Test
  @SuppressWarnings("unchecked")
  void loiKhacThuLaiRoiMoiSangDead() throws Exception {
    doThrow(new IllegalStateException("smtp lỗi")).when(emailService).sendEmail(anyString());
    MapRecord<String, Object, Object> r = record(DemoStreams.EMAIL_STREAM, "10-0", Map.of("message", "x"));
    for (int i = 1; i < EmailConsumer.MAX_ATTEMPTS; i++) consumer.process(r);
    verify(streams, never()).add(any(MapRecord.class));
    consumer.process(r);
    verify(streams).add(any(MapRecord.class));
    verify(streams).acknowledge(eq(DemoStreams.EMAIL_STREAM), eq(DemoStreams.GROUP), eq("10-0"));
  }

  @Test
  void kiemTraMessageEmail() {
    assertTrue(new OrderEmailMessage("ORD-1", "An", "an@example.com", BigDecimal.TEN).isValid());
    assertFalse(new OrderEmailMessage("", "An", "an@example.com", BigDecimal.TEN).isValid());
    assertFalse(new OrderEmailMessage("ORD-1", "An", "khong-phai-email", BigDecimal.TEN).isValid());
    assertFalse(new OrderEmailMessage("ORD-1", "An", "an@example.com", BigDecimal.ZERO).isValid());
  }

  @Test
  void suKienDoiTrangThaiDungTuDonHangVaJsonOn() {
    OrderView v = new OrderView();
    v.id = UUID.randomUUID();
    v.orderCode = "ORD-X";
    v.userId = UUID.randomUUID();
    v.status = OrderStatus.confirmed;
    v.paymentStatus = PaymentStatus.paid;
    v.totalAmount = BigDecimal.ONE;
    OrderEventMessage m = OrderEventMessage.of(OrderEventMessage.STATUS_CHANGED, v);
    assertNotNull(m.eventId());
    assertEquals("confirmed", m.status());
    assertEquals("paid", m.paymentStatus());
    assertEquals(v.userId, m.userId());

    OrderEventMessage withTime = new OrderEventMessage(m.eventId(), m.eventType(), m.orderId(), m.orderCode(),
        m.userId(), null, m.status(), m.paymentStatus(), m.totalAmount(), Instant.parse("2026-12-24T10:00:00Z"));
    String s = json.writeValueAsString(withTime);
    assertTrue(s.contains("\"occurredAt\":\"2026-12-24T10:00:00Z\""), s);
    assertEquals(withTime, json.readValue(s, OrderEventMessage.class));
  }
}
