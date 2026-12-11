import React from 'react';
import Header from '../../components/layout/Header';
import CarouselWrapper from '../../components/ui/Carousel';
import '../../App.css';

export default function App() {
  return (
    <>
    <Header Logo={"/webbongda/UXUI/logo.png"} LinkS={['/','/','/','/']} title={['Trang chu', 'Gioi thieu', 'Dich vu', 'Lien he']} />
    <div className='max-w-[1200px] mx-auto'> 
    <CarouselWrapper children={[<img src="/webbongda/UXUI/banner_uu_dai1.png" alt="Slide 1" />, <img src="/webbongda/UXUI/banner_uu_dai_2.png" alt="Slide 2" />,<img src="/webbongda/UXUI/banner_uu_dai3.png" alt="Slide 3" /> ]} autoPlay />
    </div>
    <div className='max-w-[1200px] mx-auto mt-10 mb-10 p-5'>
      <div className='grid grid-cols-4 gap-2'>
        {[1,2,3,4,5,6,7,8].map((index) => {
          return (
          <div key={index} className='border p-3 background-black rounded-lg text-center'>
            <img src="/webbongda/UXUI/sp1.png" alt="Product" />
            <h3 className='mt-2 text-lg font-semibold'>Product Name {index}</h3>
            <p className='text-red-500 font-bold mt-1'>₫100,000</p>
          </div>
          );
        })}
      </div>
    </div>
    </>
  );
}