package vn.shopnova.assistant.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.assistant.catalog.CatalogApis;
import vn.shopnova.assistant.catalog.CatalogComposer;
import vn.shopnova.assistant.catalog.RefData;
import vn.shopnova.assistant.chat.AssistantService;
import vn.shopnova.assistant.chat.AssistantToolExecutor;
import vn.shopnova.assistant.chat.Prompts;
import vn.shopnova.assistant.gemini.GeminiStreamer;
import vn.shopnova.assistant.gemini.GeminiTransport;
import vn.shopnova.assistant.gemini.JdkGeminiTransport;
import vn.shopnova.assistant.tools.AssistantTools;
import vn.shopnova.assistant.tools.Backends;
import vn.shopnova.common.internal.InternalClient;

@Configuration
@EnableConfigurationProperties(AssistantProperties.class)
public class AssistantConfig {

  /** HttpClient riêng cho Gemini — không dùng RestClient.Builder load-balanced (có secret nội bộ). */
  @Bean
  public GeminiTransport geminiTransport() {
    return new JdkGeminiTransport();
  }

  @Bean
  public GeminiStreamer geminiStreamer(GeminiTransport transport, ObjectMapper mapper, AssistantProperties props) {
    AssistantService.Timings t = AssistantService.Timings.DEFAULT;
    return new GeminiStreamer(transport, mapper, props.baseUrl(), t.firstChunkMs(), t.totalMs());
  }

  @Bean
  public Prompts prompts(ObjectMapper mapper) {
    return new Prompts(mapper);
  }

  @Bean
  public CatalogApis catalogApis(InternalClient internal) {
    return new CatalogApis(internal);
  }

  @Bean
  public RefData refData(CatalogApis apis) {
    return new RefData(apis);
  }

  @Bean
  public CatalogComposer catalogComposer(CatalogApis apis, RefData refData) {
    return new CatalogComposer(apis, refData);
  }

  @Bean
  public Backends backends(InternalClient internal, CatalogComposer catalog, RefData refData, ObjectMapper mapper) {
    return new Backends(internal, catalog, refData, mapper);
  }

  @Bean
  public AssistantTools assistantTools(Backends backends, ObjectMapper mapper) {
    return new AssistantTools(backends, mapper);
  }

  @Bean
  public AssistantService assistantService(
      AssistantProperties props,
      AssistantToolExecutor tools,
      GeminiStreamer streamer,
      ObjectMapper mapper,
      Prompts prompts) {
    return new AssistantService(props, tools, streamer, mapper, prompts, AssistantService.Timings.DEFAULT);
  }
}
