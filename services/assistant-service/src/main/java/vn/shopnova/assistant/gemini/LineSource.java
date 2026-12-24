package vn.shopnova.assistant.gemini;

import java.io.IOException;

/** Nguồn đọc từng dòng của body response (null = hết). Bị hủy thì ném IOException. */
public interface LineSource {
  String readLine() throws IOException;
}
