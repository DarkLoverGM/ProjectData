import React from 'react';

function Background({ videoSrc = "/video/backgroundWeb.mp4", overlayColor = "rgba(50,50,50,0.7)" }) {
  return (
    <>
      <video
        autoPlay
        loop
        muted
        className="fixed top-0 left-0 w-screen h-screen object-cover z-[-1] pointer-events-none"
      >
        <source src={videoSrc} type="video/mp4" />
      </video>
      <div className="fixed top-0 left-0 w-full h-full" style={{ background: overlayColor, zIndex: 1 }}></div>
    </>
  );
}

export default Background;
