'use client';

import * as React from 'react';
import { Upload, X, Loader2 } from 'lucide-react';
import { api } from '@/lib/api';
import { toast } from 'sonner';

interface ImageUploadProps {
  value: string;
  onChange: (url: string) => void;
  label?: string;
  placeholder?: string;
}

export const ImageUpload: React.FC<ImageUploadProps> = ({
  value,
  onChange,
  label,
  placeholder = 'Chọn ảnh từ máy (JPG, PNG, WEBP ≤ 5MB)',
}) => {
  const inputRef = React.useRef<HTMLInputElement>(null);
  const [uploading, setUploading] = React.useState(false);

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;

    if (file.size > 5 * 1024 * 1024) {
      toast.error('Ảnh vượt quá giới hạn 5MB');
      return;
    }

    const formData = new FormData();
    formData.append('file', file);

    setUploading(true);
    try {
      const res = await api.post<{ url: string }>('/uploads', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      onChange(res.data.url);
      toast.success('Đã tải ảnh lên thành công');
    } catch (err: any) {
      toast.error(err.response?.data?.message || 'Không thể tải ảnh lên');
    } finally {
      setUploading(false);
      if (inputRef.current) inputRef.current.value = '';
    }
  };

  return (
    <div className="space-y-2">
      {label && <label className="text-xs font-semibold">{label}</label>}

      <input
        ref={inputRef}
        type="file"
        accept="image/jpeg,image/png,image/webp,image/gif"
        onChange={handleFileChange}
        className="hidden"
      />

      {value ? (
        <div className="relative overflow-hidden rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-800/50">
          <img
            src={value}
            alt="Uploaded preview"
            className="h-36 w-full object-cover"
          />
          <div className="absolute right-2 top-2 flex gap-1.5">
            <button
              type="button"
              onClick={() => inputRef.current?.click()}
              disabled={uploading}
              className="rounded-lg bg-black/70 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-black/90 cursor-pointer"
            >
              Đổi ảnh
            </button>
            <button
              type="button"
              onClick={() => onChange('')}
              className="rounded-lg bg-rose-600/90 p-1 text-white hover:bg-rose-700 cursor-pointer"
              title="Xóa ảnh"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      ) : (
        <button
          type="button"
          disabled={uploading}
          onClick={() => inputRef.current?.click()}
          className="flex w-full flex-col items-center justify-center gap-1.5 rounded-xl border-2 border-dashed border-slate-300 bg-slate-50/70 px-4 py-5 text-center transition-colors hover:border-indigo-400 hover:bg-indigo-50/30 disabled:opacity-60 dark:border-slate-700 dark:bg-slate-900/50 dark:hover:border-indigo-500 cursor-pointer"
        >
          {uploading ? (
            <>
              <Loader2 className="h-5 w-5 animate-spin text-indigo-600" />
              <span className="text-xs font-medium text-indigo-600">
                Đang tải ảnh lên...
              </span>
            </>
          ) : (
            <>
              <Upload className="h-5 w-5 text-slate-400" />
              <span className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                {placeholder}
              </span>
            </>
          )}
        </button>
      )}
    </div>
  );
};
