import CarouselWrapper from "../ui/Carousel";
import VideoCard from "./VideoCard";
import SkeletonVideoCard from "../ui/SkeletonShort";
import { useMemo } from "react";

export default function VideoCarousel({ videos, randomize = false, maxVideos, loading = false, autoPlay=false }) {
  const processedVideos = useMemo(() => {
    if (!Array.isArray(videos) || videos.length === 0) return [];
    let result = [...videos];
    if (randomize) result.sort(() => 0.5 - Math.random());
    if (maxVideos) result = result.slice(0, maxVideos);
    return result;
  }, [videos, randomize, maxVideos]);

  if (processedVideos.length === 0)
    return <div className="rounded-lg border border-fg/10 bg-fg/[0.04] p-6 text-center text-sm text-fg-2">Không có video nào.</div>;
  if (loading) {
    return (
      <div className="grid gap-4 sm:grid-cols-2 md:grid-cols-4 lg:grid-cols-6">
        {Array.from({ length: 6 }).map((_, i) => (
          <SkeletonVideoCard key={i} />
        ))}
      </div>
    );
  }

  return (
    <div className="relative w-full overflow-hidden">
      <CarouselWrapper visibleCount={2} breakpoints={{ 768: 4, 1024: 6 }} autoPlay={autoPlay}>
        {processedVideos.map((video) => (
          <VideoCard key={video.id || video.uniqueId} video={video} />
        ))}
      </CarouselWrapper>
    </div>
  );
}
