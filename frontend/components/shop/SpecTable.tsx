import { formatSpecValue } from '@/lib/specs';
import type { ProductSpecs, SpecField } from '@/lib/types';

interface SpecTableProps {
  fields: SpecField[];
  specs: ProductSpecs;
}

/** Bảng thông số kỹ thuật, theo thứ tự của mẫu danh mục */
export function SpecTable({ fields, specs }: SpecTableProps) {
  const rows = fields.filter((f) => specs[f.key] !== undefined);
  if (!rows.length) return null;

  return (
    <table className="mt-2 w-full overflow-hidden rounded-xl text-sm">
      <tbody>
        {rows.map((f, i) => (
          <tr
            key={f.key}
            className={
              i % 2 === 0 ? 'bg-stone-50 dark:bg-stone-800/50' : undefined
            }
          >
            <th
              scope="row"
              className="w-2/5 px-3 py-2 text-left font-medium text-stone-500 dark:text-stone-400"
            >
              {f.label}
            </th>
            <td className="px-3 py-2 text-stone-800 dark:text-stone-200">
              {formatSpecValue(f, specs[f.key])}
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}
