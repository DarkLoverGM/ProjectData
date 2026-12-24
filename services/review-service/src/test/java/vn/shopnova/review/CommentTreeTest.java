package vn.shopnova.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.shopnova.review.CommentTree.SimpleNode;

class CommentTreeTest {

  private final UUID root = UUID.randomUUID();
  private final UUID a = UUID.randomUUID();
  private final UUID b = UUID.randomUUID();
  private final UUID a1 = UUID.randomUUID();
  private final UUID a1x = UUID.randomUUID();
  private final UUID other = UUID.randomUUID();

  @Test
  void collectsAllDescendantsLevelByLevel() {
    List<SimpleNode> nodes =
        List.of(
            new SimpleNode(root, null),
            new SimpleNode(a1x, a1),
            new SimpleNode(a, root),
            new SimpleNode(b, root),
            new SimpleNode(a1, a),
            new SimpleNode(other, null));
    assertThat(CommentTree.subtreeIds(root, nodes)).containsExactly(root, a, b, a1, a1x);
    assertThat(CommentTree.subtreeIds(a, nodes)).containsExactly(a, a1, a1x);
    assertThat(CommentTree.subtreeIds(other, nodes)).containsExactly(other);
  }

  @Test
  void survivesCycles() {
    List<SimpleNode> nodes = List.of(new SimpleNode(a, b), new SimpleNode(b, a));
    assertThat(CommentTree.subtreeIds(a, nodes)).containsExactly(a, b);
  }

  @Test
  void bannedWordsUseUnicodeBoundaries() {
    assertThat(CommentModeration.containsBannedWords("sản phẩm đéo ổn")).isTrue();
    assertThat(CommentModeration.containsBannedWords("What the FUCK")).isTrue();
    assertThat(CommentModeration.containsBannedWords("shitake mushrooms")).isFalse();
    assertThat(CommentModeration.containsBannedWords("Sản phẩm rất tốt")).isFalse();
  }
}
