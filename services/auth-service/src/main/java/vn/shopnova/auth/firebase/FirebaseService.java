package vn.shopnova.auth.firebase;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseToken;
import jakarta.annotation.PostConstruct;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.auth.config.FirebaseProperties;

/**
 * Bọc Firebase Admin SDK để xác thực ID token (đăng nhập OAuth2 Google/Facebook...).
 * Chưa cấu hình credentials thì service vẫn chạy, đăng nhập Firebase trả 503.
 * (FCM push của bản NestJS không được service nào dùng nên không chuyển.)
 */
@Service
public class FirebaseService {

  private static final Logger log = LoggerFactory.getLogger(FirebaseService.class);
  private static final String APP_NAME = "auth-service";

  private final FirebaseProperties props;
  private volatile FirebaseApp app;

  public FirebaseService(FirebaseProperties props) {
    this.props = props;
  }

  @PostConstruct
  void init() {
    try {
      GoogleCredentials credentials;
      String projectId = null;
      if (props.hasPath()) {
        try (InputStream in = new FileInputStream(props.serviceAccountPath())) {
          credentials = GoogleCredentials.fromStream(in);
        }
      } else if (props.hasInlineCredentials()) {
        projectId = props.projectId();
        credentials =
            ServiceAccountCredentials.fromPkcs8(
                null, props.clientEmail(), props.privateKey().replace("\\n", "\n"), null, List.of());
      } else {
        log.warn("Chưa cấu hình Firebase — đăng nhập Firebase/OAuth2 bị tắt.");
        return;
      }
      FirebaseOptions.Builder options = FirebaseOptions.builder().setCredentials(credentials);
      if (projectId != null) options.setProjectId(projectId);
      app =
          FirebaseApp.getApps().stream()
              .filter(a -> a.getName().equals(APP_NAME))
              .findFirst()
              .orElseGet(() -> FirebaseApp.initializeApp(options.build(), APP_NAME));
      log.info("Firebase Admin đã khởi tạo");
    } catch (Exception e) {
      log.error("Khởi tạo Firebase thất bại: {}", e.getMessage());
    }
  }

  public boolean enabled() {
    return app != null;
  }

  /**
   * Xác thực ID token (kiểm tra cả token đã bị thu hồi).
   *
   * @throws ApiException 503 nếu Firebase chưa cấu hình
   * @throws Exception lỗi xác thực khác
   */
  public FirebaseIdentity verifyIdToken(String idToken) throws Exception {
    FirebaseApp current = app;
    if (current == null) throw ApiException.serviceUnavailable("Firebase chưa được cấu hình");
    FirebaseToken t = FirebaseAuth.getInstance(current).verifyIdToken(idToken, true);
    String provider = "";
    Object fb = t.getClaims().get("firebase");
    if (fb instanceof Map<?, ?> m && m.get("sign_in_provider") != null) {
      provider = m.get("sign_in_provider").toString();
    }
    return new FirebaseIdentity(
        t.getUid(), t.getEmail(), t.isEmailVerified(), t.getName(), t.getPicture(), provider);
  }
}
