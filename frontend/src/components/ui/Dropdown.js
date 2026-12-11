import React, { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';

function DropdownMenu({ title, items, styleOverride, links, isGrid, triggerType = 'hover' }) {
  const [isOpen, setIsOpen] = useState(false);
  const navigate = useNavigate();
  const itemCount = items.length;
  const menuRef = useRef(null);

  const handleMouseEnter = () => {
    if (triggerType === 'hover') setIsOpen(true);
  };

  const handleMouseLeave = () => {
    if (triggerType === 'hover') setIsOpen(false);
  };

  const handleToggle = () => {
    if (triggerType === 'click') setIsOpen(!isOpen);
  };

  useEffect(() => {
    if (triggerType !== 'click') return;

    const handleClickOutside = (event) => {
      if (menuRef.current && !menuRef.current.contains(event.target)) {
        setIsOpen(false);
      }
    };

    document.addEventListener('mousedown', handleClickOutside);
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
    };
  }, [triggerType]);

  return (
    <div
      className="relative my-[10px] max-md:m-0 max-md:focus:outline-2 max-md:active:border-1"
      ref={menuRef}
      onMouseEnter={handleMouseEnter}
      onMouseLeave={handleMouseLeave}
      style={{ ...styleOverride, '--item-count': itemCount }}
    >
    <button
      onClick={handleToggle}
      className="w-full cursor-pointer rounded-full border-0 bg-transparent px-4 text-left text-sm font-medium text-fg-2 no-underline transition hover:bg-fg/10 hover:text-fg max-md:h-[56px]"
    >
      {isOpen ? 
        <>
        <div className='lg:text-center'>{title}</div>
        </> : (
        <>
          <div className='grid grid-cols-[95%_5%] lg:grid-cols-[70%_30%]'>
          {title} {title === 'List' ? <i className="fa-solid fa-chevron-down lg:mt-[3px]"></i> : ``}
          </div>
        </>
      )}
    </button>
      <ul
        className={`relative left-0 top-0 z-[999] h-auto w-full overflow-hidden rounded-lg border border-fg/10 bg-surface-2 shadow-2xl shadow-black/40 transition-all duration-300 ease-in-out lg:absolute lg:top-13 lg:w-[400px] ${
            isOpen ? 'max-h-[500px] visible p-2 opacity-100' : 'max-h-0 opacity-0 invisible'
          } ${isGrid ? 'grid grid-cols-3 gap-2 max-md:grid-cols-2' : 'flex flex-col'}`}
        >
        {items.map((item, index) => (
          <li key={index}>
              <button
              onClick={(e) => {
                e.preventDefault();
                e.stopPropagation();
                navigate(links[index]);
              }}
              className='h-auto w-full cursor-pointer rounded-md bg-transparent px-3 py-2 text-sm text-fg transition hover:bg-red-500 hover:text-white max-md:border-b-1'
            >
              {item}
            </button>
          </li>
        ))}
      </ul>
    </div>
  );
}

export default DropdownMenu;
