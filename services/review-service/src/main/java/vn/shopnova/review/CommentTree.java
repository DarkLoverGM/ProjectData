package vn.shopnova.review;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Cây bình luận nhiều cấp (parentId → replies). */
public final class CommentTree {
  private CommentTree() {}

  /** Một nút trong cây: id + id bình luận cha (null = gốc). */
  public interface Node {
    UUID getId();

    UUID getParentId();
  }

  public record SimpleNode(UUID id, UUID parentId) implements Node {
    @Override
    public UUID getId() {
      return id;
    }

    @Override
    public UUID getParentId() {
      return parentId;
    }
  }

  /**
   * Bình luận gốc và toàn bộ reply con cháu (duyệt theo tầng như bản NestJS), gốc đứng đầu.
   * An toàn với dữ liệu lỗi có vòng lặp.
   */
  public static List<UUID> subtreeIds(UUID rootId, List<? extends Node> nodes) {
    Map<UUID, List<UUID>> children = new HashMap<>();
    for (Node n : nodes) {
      if (n.getParentId() != null) {
        children.computeIfAbsent(n.getParentId(), k -> new ArrayList<>()).add(n.getId());
      }
    }
    Set<UUID> out = new LinkedHashSet<>();
    out.add(rootId);
    List<UUID> frontier = List.of(rootId);
    while (!frontier.isEmpty()) {
      List<UUID> next = new ArrayList<>();
      for (UUID id : frontier) {
        for (UUID child : children.getOrDefault(id, List.of())) {
          if (out.add(child)) next.add(child);
        }
      }
      frontier = next;
    }
    return new ArrayList<>(out);
  }
}
