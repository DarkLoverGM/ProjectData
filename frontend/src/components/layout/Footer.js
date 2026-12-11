import { useNavigate } from 'react-router-dom';

function Footer({ Section }) {
  return (
    <div className="w-full bg-black text-white py-6">
      <div className="grid grid-cols-2">
        {Section.map((item, index) => (
          <a
            key={index}
            href={item.url || "#"}
            className="w-full p-4 active:bg-black focus:border focus:border-white transition"
          >
            <div className="grid grid-cols-[95%_5%]">
              {item.name}
            </div>
          </a>
        ))}
      </div>
    </div>
  );
}

export default Footer;
