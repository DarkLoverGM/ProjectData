package vn.shopnova.common;

import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.web.client.RestClient;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import vn.shopnova.common.auth.AuthInterceptor;
import vn.shopnova.common.auth.CurrentUserArgumentResolver;
import vn.shopnova.common.auth.JwtProperties;
import vn.shopnova.common.auth.JwtTokenService;
import vn.shopnova.common.error.GlobalExceptionHandler;
import vn.shopnova.common.internal.InternalApiInterceptor;
import vn.shopnova.common.internal.InternalClient;
import vn.shopnova.common.web.RateLimitInterceptor;
import vn.shopnova.common.web.SecurityHeadersFilter;

/** Tự cấu hình cho mọi service servlet: thêm dependency common-web là đủ. */
@AutoConfiguration
@EnableConfigurationProperties({JwtProperties.class, CommonWebProperties.class})
@Import(GlobalExceptionHandler.class)
public class CommonWebAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  public JwtTokenService jwtTokenService(JwtProperties props) {
    return new JwtTokenService(props);
  }

  @Bean
  public FilterRegistrationBean<SecurityHeadersFilter> securityHeadersFilter() {
    FilterRegistrationBean<SecurityHeadersFilter> reg =
        new FilterRegistrationBean<>(new SecurityHeadersFilter());
    reg.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
    return reg;
  }

  @Bean
  @LoadBalanced
  public RestClient.Builder loadBalancedRestClientBuilder(CommonWebProperties props) {
    // Timeout bắt buộc: một service treo không được làm treo luồng gọi (vd. worker checkout duy nhất)
    java.net.http.HttpClient http =
        java.net.http.HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(3))
            .build();
    org.springframework.http.client.JdkClientHttpRequestFactory factory =
        new org.springframework.http.client.JdkClientHttpRequestFactory(http);
    factory.setReadTimeout(java.time.Duration.ofSeconds(15));
    return RestClient.builder()
        .requestFactory(factory)
        .defaultHeader(InternalApiInterceptor.HEADER, props.internalSecret());
  }

  @Bean
  public InternalClient internalClient(
      @LoadBalanced RestClient.Builder loadBalancedRestClientBuilder) {
    return new InternalClient(loadBalancedRestClientBuilder);
  }

  @Bean
  public WebMvcConfigurer shopnovaWebMvcConfigurer(JwtTokenService jwt, CommonWebProperties props) {
    return new WebMvcConfigurer() {
      @Override
      public void addInterceptors(InterceptorRegistry registry) {
        registry
            .addInterceptor(new InternalApiInterceptor(props.internalSecret()))
            .addPathPatterns("/internal/**")
            .order(0);
        registry.addInterceptor(new AuthInterceptor(jwt)).addPathPatterns("/api/**").order(1);
        registry.addInterceptor(new RateLimitInterceptor()).addPathPatterns("/api/**").order(2);
      }

      @Override
      public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new CurrentUserArgumentResolver());
      }
    };
  }
}
