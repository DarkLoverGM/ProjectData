package com.yt.backend.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Danh sach tai khoan dang bi khoa, giu trong RAM de JwtAuthenticationFilter kiem tra moi request
 * ma khong phai query DB. Ho tro ca Database-per-Service:
 * - Service khong so huu bang users (vd. payment-service tren PostgreSQL, live-service tren live_db)
 *   se nap danh sach ban tu auth-user-service (/internal/users/banned) luc khoi dong
 *   va nhan cap nhat tuc thoi qua /internal/ban-sync.
 */
@Component
public class BanList {

    private static final Logger log = LoggerFactory.getLogger(BanList.class);

    public static final Date PERMANENT = Date.from(ZonedDateTime.of(9999, 12, 31, 0, 0, 0, 0, ZoneId.of("UTC")).toInstant());

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VI_DATE_TIME = DateTimeFormatter.ofPattern("HH:mm:ss d/M/yyyy").withZone(VN);

    /** Nguon ban cuc bo: service so huu bang users (auth-user-service, PostgreSQL) tu cung cap. */
    @FunctionalInterface
    public interface BanLoader {
        Map<String, Long> loadActiveBans();
    }

    /**
     * Nguon ban tu xa: service khong so huu bang users nap qua internal API cua auth-user-service.
     * Cai dat nam o module contracts (InternalBanLoader) de common-lib khong phu thuoc vao API cua service khac.
     */
    @FunctionalInterface
    public interface RemoteBanLoader {
        Map<String, Long> fetchBannedUsers();
    }

    /** userId -> thoi diem het khoa (ms) */
    private final Map<String, Long> banned = new ConcurrentHashMap<>();
    private final BanLoader banLoader;
    private final RemoteBanLoader remote;
    private final String source;

    /** Dung cho test / service tu quan ly nguon ban cuc bo. */
    public BanList(BanLoader banLoader) {
        this.banLoader = banLoader;
        this.remote = null;
        this.source = "auto";
    }

    @Autowired
    public BanList(ObjectProvider<BanLoader> banLoaderProvider,
                   ObjectProvider<RemoteBanLoader> remoteProvider,
                   @Value("${app.banlist.source:auto}") String source) {
        this.banLoader = banLoaderProvider.getIfAvailable();
        this.remote = remoteProvider.getIfAvailable();
        this.source = source == null ? "auto" : source.trim().toLowerCase();
    }

    public record Ban(Date until, boolean permanent, String reason) {}

    @EventListener(ApplicationReadyEvent.class)
    @Order(10)
    public void loadOnStartup() {
        try {
            load();
        } catch (RuntimeException err) {
            log.error("Khong nap duoc danh sach tai khoan bi khoa: {}", err.getMessage());
        }
    }

    public int load() {
        Map<String, Long> fresh = new ConcurrentHashMap<>();
        String mode;
        boolean useInternal = "internal".equals(source) || banLoader == null;
        if (useInternal) {
            mode = "internal";
            if (remote != null) {
                Map<String, Long> fetched = remote.fetchBannedUsers();
                if (fetched != null) fresh.putAll(fetched);
            } else {
                log.warn("Khong co nguon danh sach ban (thieu BanLoader va RemoteBanLoader)");
            }
        } else {
            mode = "local";
            Map<String, Long> local = banLoader.loadActiveBans();
            if (local != null) fresh.putAll(local);
        }
        banned.clear();
        banned.putAll(fresh);
        log.info("Da nap {} tai khoan dang bi khoa (source={})", banned.size(), mode);
        return banned.size();
    }

    public void set(String userId, Date until) {
        banned.put(String.valueOf(userId), until.getTime());
    }

    public void clear(String userId) {
        banned.remove(String.valueOf(userId));
    }

    public boolean isBanned(String userId) {
        if (userId == null) return false;
        Long until = banned.get(userId);
        if (until == null) return false;
        if (until > System.currentTimeMillis()) return true;
        banned.remove(userId);
        return false;
    }

    public static String banMessage(Ban ban) {
        String when = ban.permanent() ? "vĩnh viễn" : "đến " + VI_DATE_TIME.format(ban.until().toInstant());
        return "Tài khoản đã bị khoá " + when + (ban.reason().isEmpty() ? "" : ". Lý do: " + ban.reason());
    }
}
