import React, { useState } from "react";
import { Swiper, SwiperSlide } from "swiper/react";
import { Autoplay } from "swiper/modules";
import "swiper/css";

const navBtn =
  "absolute top-[calc(50%-12px)] z-10 flex h-10 w-10 -translate-y-1/2 items-center justify-center rounded-full border border-white/10 bg-black/60 text-white shadow-lg shadow-black/40 backdrop-blur transition hover:bg-red-500 md:opacity-0 md:group-hover/carousel:opacity-100";

export default function CarouselWrapper({
  children,
  visibleCount = 1,
  breakpoints,
  autoPlay = true,
  interval = 4000,
}) {
  const [swiper, setSwiper] = useState(null);
  const [snapIndex, setSnapIndex] = useState(0);
  const [snapCount, setSnapCount] = useState(0);

  const sync = (s) => {
    setSnapIndex(s.snapIndex);
    setSnapCount(s.snapGrid.length);
  };

  // Mỗi breakpoint cuộn theo đúng số item đang hiển thị
  const groupedBreakpoints =
    breakpoints &&
    Object.fromEntries(
      Object.entries(breakpoints).map(([w, n]) => [w, { slidesPerView: n, slidesPerGroup: n }])
    );

  return (
    <div className="group/carousel relative mx-auto h-auto w-full">
      <Swiper
        className="rounded-lg"
        modules={[Autoplay]}
        spaceBetween={12}
        slidesPerView={visibleCount}
        slidesPerGroup={visibleCount}
        breakpoints={groupedBreakpoints}
        rewind
        autoplay={autoPlay ? { delay: interval, pauseOnMouseEnter: true, disableOnInteraction: false } : false}
        onSwiper={(s) => { setSwiper(s); sync(s); }}
        onSlideChange={sync}
        onSnapGridLengthChange={sync}
      >
        {React.Children.map(children, (child, idx) => (
          <SwiperSlide key={idx}>{child}</SwiperSlide>
        ))}
      </Swiper>

      {snapCount > 1 && (
        <>
          <button onClick={() => swiper?.slidePrev()} className={`${navBtn} left-2`} aria-label="Previous slide">
            <i className="fa-solid fa-chevron-left"></i>
          </button>
          <button onClick={() => swiper?.slideNext()} className={`${navBtn} right-2`} aria-label="Next slide">
            <i className="fa-solid fa-chevron-right"></i>
          </button>

          <div className="mt-3 flex justify-center gap-2">
            {Array.from({ length: snapCount }).map((_, idx) => (
              <button
                key={idx}
                onClick={() => swiper?.slideTo(idx * swiper.params.slidesPerGroup)}
                className={`h-2 rounded-full transition-all ${
                  idx === snapIndex ? "w-6 bg-white" : "w-2 bg-white/30 hover:bg-white/60"
                }`}
                aria-label={`Go to slide ${idx + 1}`}
              />
            ))}
          </div>
        </>
      )}
    </div>
  );
}
