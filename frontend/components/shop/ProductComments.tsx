'use client';

import * as React from 'react';
import Link from 'next/link';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Star,
  Send,
  Trash2,
  CornerDownRight,
  MessageSquare,
  X,
} from 'lucide-react';
import { api } from '@/lib/api';
import { getSocket } from '@/lib/socket';
import { Comment, PaginatedResponse } from '@/lib/types';
import { formatTimeAgo } from '@/lib/utils';
import { useAuthStore } from '@/store/useAuthStore';
import { Avatar } from '@/components/ui/avatar';
import { Button } from '@/components/ui/button';
import { Textarea } from '@/components/ui/textarea';
import { toast } from 'sonner';

interface CommentNode extends Comment {
  children: CommentNode[];
  replyToName?: string;
}

function buildCommentTree(items: Comment[]): CommentNode[] {
  const map = new Map<string, CommentNode>();
  // Sort ascending so replies appear chronologically under their parent
  const sorted = [...items].sort(
    (a, b) => new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime(),
  );

  for (const item of sorted) {
    map.set(item.id, { ...item, children: [] });
  }

  const roots: CommentNode[] = [];
  for (const node of map.values()) {
    if (node.parentId && map.has(node.parentId)) {
      const parent = map.get(node.parentId)!;
      node.replyToName = parent.user?.displayName || 'Khách hàng';
      parent.children.push(node);
    } else {
      roots.push(node);
    }
  }

  // Show newest root reviews first
  roots.sort(
    (a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime(),
  );
  return roots;
}

interface CommentBranchProps {
  node: CommentNode;
  depth: number;
  productId: string;
  activeReplyId: string | null;
  setActiveReplyId: (id: string | null) => void;
  onReplySubmit: (parentId: string, content: string) => void;
  onDelete: (commentId: string) => void;
  isSubmittingReply: boolean;
}

const CommentBranch: React.FC<CommentBranchProps> = ({
  node,
  depth,
  productId,
  activeReplyId,
  setActiveReplyId,
  onReplySubmit,
  onDelete,
  isSubmittingReply,
}) => {
  const user = useAuthStore((s) => s.user);
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);
  const [replyText, setReplyText] = React.useState('');

  const isReplyingHere = activeReplyId === node.id;
  const canDelete =
    user?.id === node.userId ||
    user?.role === 'admin' ||
    user?.role === 'staff';
  const isShopStaff =
    node.user?.role === 'admin' || node.user?.role === 'staff';

  // Cap visual indentation at depth 4 so deep threads stay readable on mobile
  const indentClass =
    depth > 0
      ? 'ml-4 sm:ml-8 pl-3 sm:pl-4 border-l-2 border-indigo-200/80 dark:border-indigo-900/70'
      : '';

  return (
    <div className={indentClass}>
      <div className="flex gap-3 py-3">
        <Avatar
          src={node.user?.avatarUrl}
          name={node.user?.displayName}
          size={depth === 0 ? 'sm' : 'xs'}
        />
        <div className="flex-1 min-w-0">
          <div className="flex items-center justify-between gap-2">
            <div className="flex flex-wrap items-center gap-1.5">
              <span className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                {node.user?.displayName || 'Khách hàng'}
              </span>
              {isShopStaff && (
                <span className="rounded-md bg-indigo-100 px-1.5 py-0.5 text-[10px] font-bold text-indigo-700 dark:bg-indigo-950 dark:text-indigo-300">
                  {node.user?.role === 'admin' ? 'Quản trị viên' : 'Nhân viên'}
                </span>
              )}
              {node.isVerifiedPurchase && (
                <span className="rounded-md bg-emerald-100 px-1.5 py-0.5 text-[10px] font-bold text-emerald-700 dark:bg-emerald-950 dark:text-emerald-300">
                  ✓ Đã mua hàng
                </span>
              )}
              {node.replyToName && (
                <span className="inline-flex items-center gap-1 text-xs text-slate-400">
                  <CornerDownRight className="h-3 w-3" />
                  <span className="font-medium text-indigo-600 dark:text-indigo-400">
                    @{node.replyToName}
                  </span>
                </span>
              )}
              <span className="text-xs text-slate-400">
                · {formatTimeAgo(node.createdAt)}
              </span>
            </div>

            {canDelete && (
              <button
                type="button"
                onClick={() => onDelete(node.id)}
                className="text-slate-400 hover:text-rose-500 cursor-pointer"
                title="Xóa bình luận"
              >
                <Trash2 className="h-3.5 w-3.5" />
              </button>
            )}
          </div>

          {node.rating && (
            <div className="mt-1 flex items-center gap-0.5">
              {[1, 2, 3, 4, 5].map((s) => (
                <Star
                  key={s}
                  className={`h-3.5 w-3.5 ${
                    s <= node.rating!
                      ? 'fill-amber-400 text-amber-400'
                      : 'text-slate-300'
                  }`}
                />
              ))}
            </div>
          )}

          <p className="mt-1.5 text-sm text-slate-700 dark:text-slate-300 whitespace-pre-wrap leading-relaxed">
            {node.content}
          </p>

          <div className="mt-1.5 flex items-center gap-3 text-xs">
            {isAuthenticated && (
              <button
                type="button"
                onClick={() =>
                  setActiveReplyId(isReplyingHere ? null : node.id)
                }
                className="inline-flex items-center gap-1 font-semibold text-slate-500 hover:text-indigo-600 dark:hover:text-indigo-400 cursor-pointer"
              >
                <MessageSquare className="h-3 w-3" />
                Trả lời
              </button>
            )}
            {node.children.length > 0 && (
              <span className="text-[11px] text-slate-400">
                {node.children.length} phản hồi
              </span>
            )}
          </div>

          {/* Inline reply box */}
          {isReplyingHere && (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!replyText.trim()) return;
                onReplySubmit(node.id, replyText.trim());
                setReplyText('');
              }}
              className="mt-2.5 flex items-start gap-2 rounded-xl bg-slate-50 p-2.5 dark:bg-slate-800/60"
            >
              <input
                type="text"
                value={replyText}
                onChange={(e) => setReplyText(e.target.value)}
                placeholder={`Trả lời ${node.user?.displayName || 'Khách hàng'}...`}
                autoFocus
                className="flex-1 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs text-slate-900 focus:border-indigo-500 focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
              />
              <Button
                type="submit"
                size="sm"
                className="h-8 px-3 text-xs"
                isLoading={isSubmittingReply}
                disabled={!replyText.trim()}
              >
                <Send className="mr-1 h-3 w-3" />
                Gửi
              </Button>
              <button
                type="button"
                onClick={() => setActiveReplyId(null)}
                className="p-1.5 text-slate-400 hover:text-slate-600 cursor-pointer"
              >
                <X className="h-4 w-4" />
              </button>
            </form>
          )}
        </div>
      </div>

      {/* Recursive nested children */}
      {node.children.length > 0 && (
        <div className="space-y-0.5">
          {node.children.map((child) => (
            <CommentBranch
              key={child.id}
              node={child}
              depth={Math.min(depth + 1, 4)}
              productId={productId}
              activeReplyId={activeReplyId}
              setActiveReplyId={setActiveReplyId}
              onReplySubmit={onReplySubmit}
              onDelete={onDelete}
              isSubmittingReply={isSubmittingReply}
            />
          ))}
        </div>
      )}
    </div>
  );
};

interface ProductCommentsProps {
  productId: string;
  productSlugOrId: string;
}

export const ProductComments: React.FC<ProductCommentsProps> = ({
  productId,
  productSlugOrId,
}) => {
  const queryClient = useQueryClient();
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);

  const [commentContent, setCommentContent] = React.useState('');
  const [rating, setRating] = React.useState<number | null>(null);
  const [activeReplyId, setActiveReplyId] = React.useState<string | null>(null);

  const { data: commentsData } = useQuery<PaginatedResponse<Comment>>({
    queryKey: ['productComments', productId],
    queryFn: async () =>
      (await api.get(`/products/${productId}/comments?limit=100`)).data,
    enabled: !!productId,
  });

  // WebSocket realtime: nhận bình luận mới / xóa bình luận ngay lập tức
  React.useEffect(() => {
    if (!productId) return;
    const socket = getSocket();
    socket.emit('product:subscribe', { productId });

    const onCommentChange = () => {
      queryClient.invalidateQueries({
        queryKey: ['productComments', productId],
      });
      queryClient.invalidateQueries({ queryKey: ['product', productSlugOrId] });
    };

    socket.on('comment:new', onCommentChange);
    socket.on('comment:updated', onCommentChange);
    socket.on('comment:deleted', onCommentChange);

    return () => {
      socket.emit('product:unsubscribe', { productId });
      socket.off('comment:new', onCommentChange);
      socket.off('comment:updated', onCommentChange);
      socket.off('comment:deleted', onCommentChange);
    };
  }, [productId, productSlugOrId, queryClient]);

  const createCommentMutation = useMutation({
    mutationFn: async (payload: {
      content: string;
      rating?: number;
      parentId?: string;
    }) => (await api.post(`/products/${productId}/comments`, payload)).data,
    onSuccess: (_, variables) => {
      if (!variables.parentId) {
        setCommentContent('');
      } else {
        setActiveReplyId(null);
      }
      queryClient.invalidateQueries({
        queryKey: ['productComments', productId],
      });
      queryClient.invalidateQueries({ queryKey: ['product', productSlugOrId] });
      toast.success(
        variables.parentId ? 'Đã gửi phản hồi!' : 'Đã gửi đánh giá sản phẩm!',
      );
    },
    onError: () => toast.error('Không thể gửi bình luận'),
  });

  const deleteCommentMutation = useMutation({
    mutationFn: async (commentId: string) => {
      await api.delete(`/comments/${commentId}`);
    },
    onSuccess: () => {
      queryClient.invalidateQueries({
        queryKey: ['productComments', productId],
      });
      queryClient.invalidateQueries({ queryKey: ['product', productSlugOrId] });
      toast.success('Đã xóa bình luận');
    },
  });

  const comments = commentsData?.items ?? [];
  const tree = React.useMemo(() => buildCommentTree(comments), [comments]);

  return (
    <section className="rounded-3xl border border-slate-200/80 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
      <h2 className="text-lg font-bold text-slate-900 dark:text-slate-100">
        Đánh giá & Hỏi đáp ({comments.length})
      </h2>

      {isAuthenticated ? (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (!commentContent.trim()) return;
            createCommentMutation.mutate({
              content: commentContent.trim(),
              rating: rating ?? undefined,
            });
          }}
          className="mt-4 space-y-3 rounded-2xl bg-slate-50 p-4 dark:bg-slate-800/50"
        >
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-xs font-semibold text-slate-600 dark:text-slate-300">
              Chấm sao (chỉ khách đã nhận hàng):
            </span>
            <div className="flex items-center gap-1">
              {[1, 2, 3, 4, 5].map((star) => (
                <button
                  key={star}
                  type="button"
                  onClick={() => setRating(rating === star ? null : star)}
                  className="cursor-pointer"
                >
                  <Star
                    className={`h-5 w-5 ${
                      rating && star <= rating
                        ? 'fill-amber-400 text-amber-400'
                        : 'text-slate-300'
                    }`}
                  />
                </button>
              ))}
            </div>
            {rating === null && (
              <span className="text-[11px] text-slate-400">
                (Đang ở chế độ Hỏi đáp)
              </span>
            )}
          </div>

          <Textarea
            placeholder="Chia sẻ cảm nhận hoặc đặt câu hỏi về sản phẩm..."
            value={commentContent}
            onChange={(e) => setCommentContent(e.target.value)}
            rows={3}
          />

          <div className="flex justify-end">
            <Button
              type="submit"
              size="sm"
              isLoading={createCommentMutation.isPending}
              disabled={!commentContent.trim()}
            >
              <Send className="mr-1.5 h-3.5 w-3.5" />
              Gửi đánh giá
            </Button>
          </div>
        </form>
      ) : (
        <p className="mt-3 text-xs text-slate-500">
          Vui lòng{' '}
          <Link
            href="/login"
            className="font-semibold text-indigo-600 hover:underline"
          >
            đăng nhập
          </Link>{' '}
          để viết đánh giá hoặc trả lời bình luận.
        </p>
      )}

      <div className="mt-6 divide-y divide-slate-100 dark:divide-slate-800">
        {tree.length === 0 ? (
          <p className="py-6 text-center text-xs text-slate-400">
            Chưa có đánh giá nào. Hãy là người đầu tiên nhận xét sản phẩm này!
          </p>
        ) : (
          tree.map((node) => (
            <CommentBranch
              key={node.id}
              node={node}
              depth={0}
              productId={productId}
              activeReplyId={activeReplyId}
              setActiveReplyId={setActiveReplyId}
              onReplySubmit={(parentId, content) =>
                createCommentMutation.mutate({ parentId, content })
              }
              onDelete={(id) => deleteCommentMutation.mutate(id)}
              isSubmittingReply={createCommentMutation.isPending}
            />
          ))
        )}
      </div>
    </section>
  );
};
