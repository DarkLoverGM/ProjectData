import React, { useState, useEffect } from 'react';
import SkeletonVideoCard from '../ui/SkeletonLong';
import VideoCardLong from './VideoCardLong';

const Videomain = ({ videos = [], loading = false, res }) => {
  const [isLoading, setIsLoading] = useState(loading);
  useEffect(() => {
    if (videos && videos.length > 0) {
      setIsLoading(false);
    }
  }, [videos]);

  if (isLoading || !Array.isArray(videos) || videos.length === 0) {
    return (
      <div className="grid gap-5 md:grid-cols-2 lg:grid-cols-3">
        {Array.from({ length: res }).map((_, i) => (
          <SkeletonVideoCard key={i} />
        ))}
      </div>
    );
  }
  return (
    <div className="grid gap-5 md:grid-cols-2 lg:grid-cols-3">
      {videos.map((video, index) => (
        <VideoCardLong key={`${video.info?.title}-${video.id}-${index}`} video={video} index={index} />
      ))}
    </div>
  );
};

export default Videomain;
