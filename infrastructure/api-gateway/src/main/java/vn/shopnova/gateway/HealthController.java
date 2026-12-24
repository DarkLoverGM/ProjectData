package vn.shopnova.gateway;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/health — giống AppController bên NestJS. */
@RestController
public class HealthController {
  @GetMapping(value = "/api/health", produces = "text/plain;charset=UTF-8")
  public String health() {
    return "I'm alive :v";
  }
}
