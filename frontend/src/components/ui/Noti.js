import React from 'react';

function Notification({ notifications }) {
  const list = Array.isArray(notifications) ? notifications : [notifications];

  return (
    <div className="mb-6 rounded-lg border border-fg/10 bg-fg/[0.05] shadow-xl shadow-black/20">
      <div className="relative p-4 pl-14">
        <span className="absolute left-4 top-4 h-8 w-8 rounded-full bg-red-500 opacity-50 animate-ping"></span>
        <span className="absolute left-4 top-4 flex h-8 w-8 items-center justify-center rounded-full bg-red-500 text-white shadow-lg shadow-red-500/25">
          <i className={'fa-solid fa-bullhorn -rotate-45'}></i>
        </span>
        <div className='space-y-2'>
          {list.map((noti, idx) => {
            const { item, link, linkText } = noti;

            // Thay thế phần tử có linkText bằng thẻ <a>
            const displayItem = link && linkText 
              ? item.replace(linkText, `<a href="${link}" class="text-red-500 hover:text-fg-4 focus:text-purple-500" target="_blank" rel="noopener noreferrer">${linkText}</a>`)
              : item;

            return (
              <div key={idx} className='w-full rounded-lg border border-fg/10 bg-fg/[0.05] dark-mode:bg-black/25 p-3'>
                <span className="text-sm text-fg" dangerouslySetInnerHTML={{ __html: displayItem }} />
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}

export default Notification;
