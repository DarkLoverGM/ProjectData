import React, { useState, useEffect } from 'react';
import SkeletonVideoCard from '../ui/SkeletonLong';
import VideoCardLong from './VideoCardLong';

const Videomain = ({ videos = [], loading = false }) => {
  const [isLoading, setIsLoading] = useState(loading);

  useEffect(() => {
    setIsLoading(loading);
  }, [loading, videos]);

  if (isLoading) {
    return (
      <div className="grid gap-5 md:grid-cols-2 lg:grid-cols-3">
        {Array.from({ length: 6 }).map((_, i) => (
          <SkeletonVideoCard key={i} />
        ))}
      </div>
    );
  }
  if (!isLoading && videos.length === 0) {
    return;
  }
  return (
    <div className="grid gap-5 md:grid-cols-2 lg:grid-cols-3">
      {videos.map((video, index) => (
        <VideoCardLong key={`${video.info?.slug}-${video.id}-${index}`} video={video} index={index} />
      ))}
    </div>
  );
};

export default Videomain;
