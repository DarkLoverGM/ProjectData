package vn.shopnova.assistant.chat;

/** Thẻ sản phẩm hiển thị trong khung chat (AssistantProductCard bên NestJS). */
public record ProductCard(
    String id,
    String slug,
    String name,
    Number price,
    Number salePrice,
    String thumbnailUrl,
    Number ratingAvg,
    int stock) {}
