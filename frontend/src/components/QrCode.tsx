import { useMemo } from 'react'
import qrcode from 'qrcode-generator'

const MARGIN = 4 // the standard asks for four empty modules around the code

/** Drawn on the device, so the secret inside it goes nowhere else. */
export function QrCode({ text, label }: { text: string; label: string }) {
  const { size, path } = useMemo(() => {
    const qr = qrcode(0, 'M')
    qr.addData(text)
    qr.make()
    const count = qr.getModuleCount()
    let d = ''
    for (let y = 0; y < count; y++) for (let x = 0; x < count; x++) if (qr.isDark(y, x)) d += `M${x + MARGIN} ${y + MARGIN}h1v1h-1z`
    return { size: count + 2 * MARGIN, path: d }
  }, [text])
  return (
    <svg className="qr" role="img" aria-label={label} viewBox={`0 0 ${size} ${size}`} shapeRendering="crispEdges">
      <rect width={size} height={size} fill="#fff" />
      <path d={path} fill="#000" />
    </svg>
  )
}
