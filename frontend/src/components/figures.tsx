import type { ReactNode } from 'react'

export function Stat({ label, value, note }: { label: string; value: ReactNode; note?: string }) {
  return <div className="card"><dt>{label}</dt><dd>{value}</dd>{note && <span className="hint">{note}</span>}</div>
}

/** A table whose bars start at zero and share one scale; every value is also written out. */
export function Bars({ title, unit, rows, extra = [] }: {
  title: string
  unit: string
  rows: { key?: string; name: string; count: number; extra?: (string | number)[] }[]
  extra?: string[]
}) {
  const max = Math.max(...rows.map((row) => row.count), 1)
  return (
    <section className="card">
      <h2>{title}</h2>
      {rows.length === 0 ? <p className="muted">Nothing recorded.</p> : (
        <table className="bars" aria-label={title}>
          <thead><tr><th scope="col">Name</th><th scope="col" className="num">{unit}</th>{extra.map((e) => <th key={e} scope="col" className="num">{e}</th>)}</tr></thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.key ?? row.name}>
                <td>
                  {row.name}
                  {row.count > 0 && <div className="bar" aria-hidden="true" style={{ width: `${(100 * row.count) / max}%` }} />}
                </td>
                <td className="num">{row.count}</td>
                {row.extra?.map((value, i) => <td key={extra[i]} className="num">{value}</td>)}
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}
