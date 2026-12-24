package vn.shopnova.customer.customer.dto;

/** Regex dùng chung cho validation (xấp xỉ class-validator). */
public final class Validators {
  private Validators() {}

  /** Giống IsUrl() mặc định: protocol http/https/ftp tùy chọn, host phải có TLD hoặc là IPv4. */
  public static final String URL =
      "^((https?|ftp)://)?([^\\s/:@]+(:[^\\s/@]*)?@)?"
          + "((\\d{1,3}\\.){3}\\d{1,3}|([a-zA-Z0-9\\u00a1-\\uffff]([a-zA-Z0-9\\u00a1-\\uffff-]*[a-zA-Z0-9\\u00a1-\\uffff])?\\.)+[a-zA-Z\\u00a1-\\uffff]{2,})"
          + "(:\\d{1,5})?([/?#]\\S*)?$";

  public static final String UUID =
      "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";

  /** Email có TLD như IsEmail(). */
  public static final String EMAIL = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$";
}
