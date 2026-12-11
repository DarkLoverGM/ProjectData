import React, { useState, useEffect, useMemo } from "react";
import VideoCard from "./VideoCard";
import { motion } from "motion/react";
import { listItem } from "../../utils/motion";

export default function VideoList({ videos, randomize = false, maxVideos, loading }) {
  const [max, setMax] = useState(2);

  useEffect(() => {
    const updateMax = () => {
      const width = window.innerWidth;
      if (width >= 1024) setMax(6);
      else if (width >= 768) setMax(4);
      else setMax(2);
    };

    window.addEventListener("resize", updateMax);
    updateMax();
    return () => window.removeEventListener("resize", updateMax);
  }, []);

  const processedVideos = useMemo(() => {
    if (!Array.isArray(videos) || videos.length === 0) return [];

    let result = randomize
      ? [...videos].sort(() => 0.5 - Math.random())
      : [...videos];

    if (maxVideos) result = result.slice(0, maxVideos);
    else result = result.slice(0, max);

    return result;
  }, [videos, randomize, max, maxVideos]);

  if (processedVideos.length === 0) {
    return;
  }

  return (
    <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
      {processedVideos.map((video, index) => (
        <motion.div key={video.id || video.uniqueId} {...listItem(index)}>
          <VideoCard video={video} loading={loading} />
        </motion.div>
      ))}
    </div>
  );
}
