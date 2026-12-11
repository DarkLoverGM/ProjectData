import React from "react";

export default function SkeletonVideoCard() {
  return (
    <div className="animate-pulse p-2">
      <div className="aspect-video w-full rounded-lg bg-fg/[0.06]" />
      <div className="mt-3 flex gap-3">
        <div className="h-9 w-9 shrink-0 rounded-full bg-fg/[0.08]" />
        <div className="flex-1 space-y-2 pt-1">
          <div className="h-4 w-4/5 rounded bg-fg/[0.08]" />
          <div className="h-3 w-1/2 rounded bg-fg/[0.06]" />
        </div>
      </div>
    </div>
  );
}
