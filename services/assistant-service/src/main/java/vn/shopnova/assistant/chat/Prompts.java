package vn.shopnova.assistant.chat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;

/**
 * System prompt và khai báo hàm cho Gemini, giữ nguyên văn bản NestJS trong
 * {@code resources/assistant/system-prompt.md} và {@code function-declarations.json}.
 */
public final class Prompts {

  private final String systemPrompt;
  private final ArrayNode functionDeclarations;

  public Prompts(ObjectMapper mapper) {
    this.systemPrompt = read("assistant/system-prompt.md");
    this.functionDeclarations = (ArrayNode) mapper.readTree(read("assistant/function-declarations.json"));
  }

  private static String read(String path) {
    try (InputStream in = Prompts.class.getClassLoader().getResourceAsStream(path)) {
      if (in == null) throw new IllegalStateException("Thiếu resource " + path);
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  public String systemPrompt() {
    return systemPrompt;
  }

  public ArrayNode functionDeclarations() {
    return functionDeclarations;
  }
}
